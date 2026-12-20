import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * Phase 2 concurrency checks for the shopping database procedures.
 *
 * Run against a freshly reset database (baseline + V2..V9). The checks use an
 * external row lock to make both operations contend for the same lock before
 * they are allowed to proceed. The database must be reset again afterwards.
 *
 * Usage:
 *   java -cp mysql-connector-j-8.4.0.jar ConcurrencyChecks.java JDBC_URL USER PASSWORD
 */
public class ConcurrencyChecks {
    private static String url;
    private static String username;
    private static String password;
    private static int failures;
    private static int checks;

    private record CallResult(String value, String message) {
        boolean placed() {
            return value != null;
        }

        boolean paid() {
            return message != null && message.startsWith("支付成功");
        }

        boolean canceledOrRefunded() {
            return message != null
                    && (message.startsWith("订单已取消") || message.startsWith("退款成功"));
        }

        boolean claimed() {
            return "领取成功".equals(message);
        }
    }

    @FunctionalInterface
    private interface SqlCall {
        CallResult call(Connection connection) throws Exception;
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 3) {
            System.err.println("Usage: ConcurrencyChecks <jdbcUrl> <user> <password>");
            System.exit(2);
        }
        url = args[0];
        username = args[1];
        password = args[2];

        try (Connection setup = open()) {
            check(queryInt(setup, "SELECT stock FROM sku WHERE sku_id = 11") == 2,
                    "precondition: SKU 11 has stock 2");
            check(queryInt(setup, "SELECT status FROM user_coupon WHERE uc_id = 1") == 0,
                    "precondition: user_coupon 1 is unused");

            testCouponDoubleSpend(setup);
            testOversell(setup);
            testDoublePay(setup);
            testDoubleRefund(setup);
            testPayCancelRace(setup);
            testShipRefundRace(setup);
            testConcurrentClaim(setup);
        }

        System.out.println();
        if (failures > 0) {
            System.out.println("RESULT: " + failures + " of " + checks + " checks failed");
            System.exit(1);
        }
        System.out.println("RESULT: all " + checks + " concurrency checks passed");
    }

    private static void testCouponDoubleSpend(Connection setup) throws Exception {
        section("1. one coupon used by two concurrent orders");
        int stockBefore = queryInt(setup, "SELECT stock FROM sku WHERE sku_id = 3");
        int remainBefore = queryInt(setup, "SELECT remain_count FROM coupon WHERE coupon_id = 1");
        int usedOrdersBefore = queryInt(setup, "SELECT COUNT(*) FROM orders WHERE uc_id = 1");
        String items = items(3, 1);

        CallResult[] results;
        try (Connection lock = holdRow("SELECT stock FROM sku WHERE sku_id = ? FOR UPDATE", 3)) {
            results = concurrently(
                    c -> place(c, 1, 1, items, 1),
                    c -> place(c, 1, 1, items, 1),
                    lock);
        }
        int successes = (results[0].placed() ? 1 : 0) + (results[1].placed() ? 1 : 0);
        CallResult loser = results[0].placed() ? results[1] : results[0];
        check(successes == 1, "exactly one of two orders using uc_id 1 succeeds");
        check(loser.message() != null && loser.message().contains("优惠券不可用"),
                "the losing order reports an unavailable coupon");
        check(queryInt(setup, "SELECT stock FROM sku WHERE sku_id = 3") == stockBefore - 1,
                "SKU 3 stock is deducted exactly once");
        check(queryInt(setup, "SELECT remain_count FROM coupon WHERE coupon_id = 1") == remainBefore,
                "coupon remain_count is not changed by redemption");
        check(queryInt(setup, "SELECT COUNT(*) FROM orders WHERE uc_id = 1") == usedOrdersBefore + 1,
                "exactly one new order references the coupon");
        check(queryInt(setup, "SELECT status FROM user_coupon WHERE uc_id = 1") == 1,
                "uc_id 1 is marked used");
    }

    private static void testOversell(Connection setup) throws Exception {
        section("2. last two units bought concurrently");
        int ordersBefore = queryInt(setup, "SELECT COUNT(*) FROM orders");
        CallResult[] results;
        try (Connection lock = holdRow("SELECT stock FROM sku WHERE sku_id = ? FOR UPDATE", 11)) {
            results = concurrently(
                    c -> place(c, 1, 1, items(11, 2), 0),
                    c -> place(c, 2, 3, items(11, 2), 0),
                    lock);
        }
        int successes = (results[0].placed() ? 1 : 0) + (results[1].placed() ? 1 : 0);
        CallResult loser = results[0].placed() ? results[1] : results[0];
        check(successes == 1, "exactly one of two orders for the final two units succeeds");
        check(loser.message() != null && loser.message().contains("库存不足"),
                "the losing order reports insufficient stock");
        check(queryInt(setup, "SELECT stock FROM sku WHERE sku_id = 11") == 0,
                "SKU 11 stock is exactly zero, not negative");
        check(queryInt(setup, "SELECT COUNT(*) FROM orders") == ordersBefore + 1,
                "only one order is created");
    }

    private static void testDoublePay(Connection setup) throws Exception {
        section("3. two concurrent payments for one order");
        int orderId = placePaidCandidate(setup, 1, 1, 10);
        CallResult[] results;
        try (Connection lock = holdRow("SELECT status FROM orders WHERE order_id = ? FOR UPDATE", orderId)) {
            results = concurrently(
                    c -> pay(c, orderId, 1, 1),
                    c -> pay(c, orderId, 1, 1),
                    lock);
        }
        int successes = (results[0].paid() ? 1 : 0) + (results[1].paid() ? 1 : 0);
        CallResult loser = results[0].paid() ? results[1] : results[0];
        check(successes == 1, "exactly one payment succeeds");
        check(loser.message() != null && loser.message().contains("支付失败"),
                "the other payment returns a failure");
        check(queryInt(setup, "SELECT COUNT(*) FROM payment WHERE order_id = ?", orderId) == 1,
                "only one payment row exists");
        check(queryInt(setup, "SELECT status FROM orders WHERE order_id = ?", orderId) == 2,
                "the order is paid");
    }

    private static void testDoubleRefund(Connection setup) throws Exception {
        section("4. two concurrent refunds for one paid order");
        int orderId = placePaidCandidate(setup, 1, 1, 10);
        check(pay(setup, orderId, 1, 1).paid(), "setup: payment succeeds");
        int stockAfterPay = queryInt(setup, "SELECT stock FROM sku WHERE sku_id = 10");

        CallResult[] results;
        try (Connection lock = holdRow("SELECT status FROM orders WHERE order_id = ? FOR UPDATE", orderId)) {
            results = concurrently(
                    c -> cancel(c, orderId, 1),
                    c -> cancel(c, orderId, 1),
                    lock);
        }
        int successes = (results[0].canceledOrRefunded() ? 1 : 0)
                + (results[1].canceledOrRefunded() ? 1 : 0);
        CallResult loser = results[0].canceledOrRefunded() ? results[1] : results[0];
        check(successes == 1, "exactly one refund succeeds");
        check(loser.message() != null && loser.message().contains("不允许"),
                "the losing request reports an invalid state");
        check(queryInt(setup, "SELECT status FROM orders WHERE order_id = ?", orderId) == 6,
                "the order ends in status 6");
        check(queryInt(setup, "SELECT status FROM payment WHERE order_id = ?", orderId) == 2,
                "the payment row is marked refunded");
        check(queryInt(setup, "SELECT stock FROM sku WHERE sku_id = 10") == stockAfterPay + 1,
                "stock is restored exactly once");
    }

    private static void testPayCancelRace(Connection setup) throws Exception {
        section("5. payment racing with buyer cancellation");
        int orderId = placePaidCandidate(setup, 1, 1, 10);
        int stockAfterOrder = queryInt(setup, "SELECT stock FROM sku WHERE sku_id = 10");

        CallResult[] results;
        try (Connection lock = holdRow("SELECT status FROM orders WHERE order_id = ? FOR UPDATE", orderId)) {
            results = concurrently(
                    c -> pay(c, orderId, 1, 1),
                    c -> cancel(c, orderId, 1),
                    lock);
        }
        CallResult payResult = results[0];
        CallResult cancelResult = results[1];
        int status = queryInt(setup, "SELECT status FROM orders WHERE order_id = ?", orderId);
        int payments = queryInt(setup, "SELECT COUNT(*) FROM payment WHERE order_id = ?", orderId);
        int stock = queryInt(setup, "SELECT stock FROM sku WHERE sku_id = 10");

        if (status == 2) {
            check(payResult.paid() && !cancelResult.canceledOrRefunded(),
                    "status 2: payment wins and cancellation loses");
            check(payments == 1 && stock == stockAfterOrder,
                    "status 2: payment exists and stock stays deducted");
        } else if (status == 5) {
            check(!payResult.paid() && cancelResult.canceledOrRefunded(),
                    "status 5: cancellation wins and payment loses");
            check(payments == 0 && stock == stockAfterOrder + 1,
                    "status 5: no payment exists and stock is restored");
        } else if (status == 6) {
            check(payResult.paid() && cancelResult.canceledOrRefunded(),
                    "status 6: payment followed by an immediate refund");
            check(payments == 1
                            && queryInt(setup, "SELECT status FROM payment WHERE order_id = ?", orderId) == 2
                            && stock == stockAfterOrder + 1,
                    "status 6: payment is refunded and stock is restored once");
        } else {
            check(false, "unexpected final order status " + status);
        }
    }

    private static void testShipRefundRace(Connection setup) throws Exception {
        section("6. shipping racing with buyer refund");
        int orderId = placePaidCandidate(setup, 1, 1, 10);
        check(pay(setup, orderId, 1, 1).paid(), "setup: payment succeeds");
        int stockAfterPay = queryInt(setup, "SELECT stock FROM sku WHERE sku_id = 10");

        CallResult[] results;
        try (Connection lock = holdRow("SELECT status FROM orders WHERE order_id = ? FOR UPDATE", orderId)) {
            results = concurrently(
                    c -> ship(c, orderId),
                    c -> cancel(c, orderId, 1),
                    lock);
        }
        CallResult shipResult = results[0];
        CallResult refundResult = results[1];
        boolean shipSucceeded = shipResult.message() != null && shipResult.message().equals("发货成功");
        boolean refundSucceeded = refundResult.canceledOrRefunded();
        int status = queryInt(setup, "SELECT status FROM orders WHERE order_id = ?", orderId);

        check(shipSucceeded ^ refundSucceeded, "exactly one of shipping/refund succeeds");
        if (status == 3) {
            check(shipSucceeded && !refundSucceeded
                            && queryInt(setup, "SELECT status FROM payment WHERE order_id = ?", orderId) == 1
                            && queryInt(setup, "SELECT stock FROM sku WHERE sku_id = 10") == stockAfterPay,
                    "status 3: shipped, paid, stock remains deducted");
        } else if (status == 6) {
            check(!shipSucceeded && refundSucceeded
                            && queryInt(setup, "SELECT status FROM payment WHERE order_id = ?", orderId) == 2
                            && queryInt(setup, "SELECT stock FROM sku WHERE sku_id = 10") == stockAfterPay + 1,
                    "status 6: refunded, payment refunded, stock restored");
        } else {
            check(false, "unexpected final order status " + status);
        }
    }

    private static void testConcurrentClaim(Connection setup) throws Exception {
        section("7. two users claiming the last coupon");
        int couponId;
        try (PreparedStatement ps = setup.prepareStatement(
                "INSERT INTO coupon (coupon_name, threshold, amount, total_count, remain_count, "
                        + "status, start_time, end_time) "
                        + "VALUES (?, 10.00, 1.00, 1, 1, 1, DATE_SUB(NOW(), INTERVAL 1 DAY), "
                        + "DATE_ADD(NOW(), INTERVAL 1 DAY))",
                Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, "并发领券测试券");
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("No generated coupon_id");
                }
                couponId = keys.getInt(1);
            }
        }
        check(queryInt(setup, "SELECT remain_count FROM coupon WHERE coupon_id = ?", couponId) == 1,
                "setup: test coupon has one remaining");

        CallResult[] results;
        try (Connection lock = holdRow("SELECT remain_count FROM coupon WHERE coupon_id = ? FOR UPDATE", couponId)) {
            results = concurrently(
                    c -> claim(c, 1, couponId),
                    c -> claim(c, 2, couponId),
                    lock);
        }
        int successes = (results[0].claimed() ? 1 : 0) + (results[1].claimed() ? 1 : 0);
        CallResult loser = results[0].claimed() ? results[1] : results[0];
        check(successes == 1, "exactly one claim succeeds");
        check(loser.message() != null && loser.message().contains("领完"),
                "the other claim reports no remaining quantity");
        check(queryInt(setup, "SELECT remain_count FROM coupon WHERE coupon_id = ?", couponId) == 0,
                "remain_count is zero");
        check(queryInt(setup, "SELECT COUNT(*) FROM user_coupon WHERE coupon_id = ?", couponId) == 1,
                "only one user_coupon row is created");
    }

    private static Connection open() throws SQLException {
        Connection connection = DriverManager.getConnection(url, username, password);
        connection.setAutoCommit(true);
        return connection;
    }

    private static Connection holdRow(String sql, Object... args) throws SQLException {
        Connection connection = open();
        connection.setAutoCommit(false);
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            bind(ps, args);
            try (ResultSet ignored = ps.executeQuery()) {
                if (!ignored.next()) {
                    throw new SQLException("Row to lock was not found");
                }
            }
        }
        return connection;
    }

    private static CallResult[] concurrently(
            SqlCall first, SqlCall second, Connection externalLock) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try (Connection connectionOne = open(); Connection connectionTwo = open()) {
            Future<CallResult> firstFuture = executor.submit(() -> first.call(connectionOne));
            Future<CallResult> secondFuture = executor.submit(() -> second.call(connectionTwo));
            Thread.sleep(1000);
            externalLock.commit();
            return new CallResult[] {
                    firstFuture.get(30, TimeUnit.SECONDS),
                    secondFuture.get(30, TimeUnit.SECONDS)
            };
        } finally {
            executor.shutdownNow();
        }
    }

    private static CallResult place(Connection connection, int userId, int addressId,
                                    String items, int ucId) throws SQLException {
        try (var statement = connection.prepareCall("{call sp_place_order(?, ?, ?, ?, ?, ?)}")) {
            statement.setInt(1, userId);
            statement.setInt(2, addressId);
            statement.setString(3, items);
            statement.setInt(4, ucId);
            statement.registerOutParameter(5, Types.VARCHAR);
            statement.registerOutParameter(6, Types.VARCHAR);
            statement.execute();
            return new CallResult(statement.getString(5), statement.getString(6));
        }
    }

    private static CallResult pay(Connection connection, int orderId, int userId, int method)
            throws SQLException {
        try (var statement = connection.prepareCall("{call sp_pay_order(?, ?, ?, ?)}")) {
            statement.setInt(1, orderId);
            statement.setInt(2, userId);
            statement.setInt(3, method);
            statement.registerOutParameter(4, Types.VARCHAR);
            statement.execute();
            return new CallResult(null, statement.getString(4));
        }
    }

    private static CallResult cancel(Connection connection, int orderId, int userId)
            throws SQLException {
        try (var statement = connection.prepareCall("{call sp_cancel_order(?, ?, ?)}")) {
            statement.setInt(1, orderId);
            statement.setInt(2, userId);
            statement.registerOutParameter(3, Types.VARCHAR);
            statement.execute();
            return new CallResult(null, statement.getString(3));
        }
    }

    private static CallResult ship(Connection connection, int orderId) throws SQLException {
        try (var statement = connection.prepareCall("{call sp_ship_order(?, ?)}")) {
            statement.setInt(1, orderId);
            statement.registerOutParameter(2, Types.VARCHAR);
            statement.execute();
            return new CallResult(null, statement.getString(2));
        }
    }

    private static CallResult claim(Connection connection, int userId, int couponId)
            throws SQLException {
        try (var statement = connection.prepareCall("{call sp_claim_coupon(?, ?, ?, ?)}")) {
            statement.setInt(1, userId);
            statement.setInt(2, couponId);
            statement.registerOutParameter(3, Types.INTEGER);
            statement.registerOutParameter(4, Types.VARCHAR);
            statement.execute();
            int ucId = statement.getInt(3);
            return new CallResult(statement.wasNull() ? null : String.valueOf(ucId),
                    statement.getString(4));
        }
    }

    private static int placePaidCandidate(Connection setup, int userId, int addressId, int skuId)
            throws Exception {
        CallResult result = place(setup, userId, addressId, items(skuId, 1), 0);
        if (result.value() == null) {
            throw new SQLException("Could not create a pending order: " + result.message());
        }
        return queryInt(setup, "SELECT order_id FROM orders WHERE order_no = ?", result.value());
    }

    private static int queryInt(Connection connection, String sql, Object... args) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, args);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    throw new SQLException("Query returned no rows");
                }
                return result.getInt(1);
            }
        }
    }

    private static void bind(PreparedStatement statement, Object... args) throws SQLException {
        for (int i = 0; i < args.length; i++) {
            statement.setObject(i + 1, args[i]);
        }
    }

    private static String items(int skuId, int quantity) {
        return String.format("[{\"sku_id\":%d,\"quantity\":%d}]", skuId, quantity);
    }

    private static void section(String title) {
        System.out.println();
        System.out.println("== " + title + " ==");
    }

    private static void check(boolean condition, String description) {
        checks++;
        if (condition) {
            System.out.println("PASS: " + description);
        } else {
            failures++;
            System.out.println("FAIL: " + description);
        }
    }
}
