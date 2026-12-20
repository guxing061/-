package com.shopping.order;

import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.CallableStatement;
import java.sql.Types;

@Repository
public class OrderProcedureGateway {

    private final JdbcTemplate jdbcTemplate;

    public OrderProcedureGateway(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public PlaceResult placeOrder(int userId, int addressId, String itemsJson, int ucId) {
        PlaceResult result = jdbcTemplate.execute((ConnectionCallback<PlaceResult>) connection -> {
            try (CallableStatement statement = connection.prepareCall("{call sp_place_order(?, ?, ?, ?, ?, ?)}")) {
                statement.setInt(1, userId);
                statement.setInt(2, addressId);
                statement.setString(3, itemsJson);
                statement.setInt(4, ucId);
                statement.registerOutParameter(5, Types.VARCHAR);
                statement.registerOutParameter(6, Types.VARCHAR);
                statement.execute();
                return new PlaceResult(statement.getString(5), statement.getString(6));
            }
        });
        if (result == null) {
            throw new IllegalStateException("sp_place_order returned no result");
        }
        return result;
    }

    public String payOrder(int orderId, int userId, int payMethod) {
        return singleMessageCall("{call sp_pay_order(?, ?, ?, ?)}", statement -> {
            statement.setInt(1, orderId);
            statement.setInt(2, userId);
            statement.setInt(3, payMethod);
            statement.registerOutParameter(4, Types.VARCHAR);
        }, 4);
    }

    public String cancelOrder(int orderId, int userId) {
        return singleMessageCall("{call sp_cancel_order(?, ?, ?)}", statement -> {
            statement.setInt(1, orderId);
            statement.setInt(2, userId);
            statement.registerOutParameter(3, Types.VARCHAR);
        }, 3);
    }

    public String confirmOrder(int orderId, int userId) {
        return singleMessageCall("{call sp_confirm_order(?, ?, ?)}", statement -> {
            statement.setInt(1, orderId);
            statement.setInt(2, userId);
            statement.registerOutParameter(3, Types.VARCHAR);
        }, 3);
    }

    public String shipOrder(int orderId) {
        return singleMessageCall("{call sp_ship_order(?, ?)}", statement -> {
            statement.setInt(1, orderId);
            statement.registerOutParameter(2, Types.VARCHAR);
        }, 2);
    }

    public String expireUnpaidOrder(int orderId) {
        return singleMessageCall("{call sp_expire_unpaid_order(?, ?)}", statement -> {
            statement.setInt(1, orderId);
            statement.registerOutParameter(2, Types.VARCHAR);
        }, 2);
    }

    private String singleMessageCall(String sql, StatementBinder binder, int messageIndex) {
        String message = jdbcTemplate.execute((ConnectionCallback<String>) connection -> {
            try (CallableStatement statement = connection.prepareCall(sql)) {
                binder.bind(statement);
                statement.execute();
                return statement.getString(messageIndex);
            }
        });
        if (message == null) {
            throw new IllegalStateException("Stored procedure returned no message");
        }
        return message;
    }

    @FunctionalInterface
    private interface StatementBinder {
        void bind(CallableStatement statement) throws java.sql.SQLException;
    }

    public record PlaceResult(String orderNo, String message) {
    }
}
