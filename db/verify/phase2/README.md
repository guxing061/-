# Phase 2 verification

Both verification sets must be run against a freshly rebuilt database:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\mysql\reset-database.ps1 -Force
```

They modify data. Run the reset command again after reviewing the results.

## Functional checks

`functional_checks.sql` covers the single-session business rules:

- duplicate SKU aggregation and coupon use
- payment, shipping, confirmation, review and ownership checks
- coupon claim, duplicate claim, cancellation, refund and coupon return
- unpaid timeout
- off-shelf product rejection
- stock-log order association after a manual restock
- invalid input, expired coupon, stopped coupon and expiry procedure
- order-item snapshots after a product name/spec change

Run it with the MySQL client using the `root` account from `.env`:

```powershell
mysql --protocol=TCP -h127.0.0.1 -P3307 -uroot --default-character-set=utf8mb4 shopping_system --execute="source db/verify/phase2/functional_checks.sql"
```

The expected outputs are recorded in `docs/phase-2-database-fixes.md`.

## Concurrency checks

`ConcurrencyChecks.java` starts two real database connections and holds an
external row lock so that both operations contend for the same lock. It checks:

1. the same coupon used by two simultaneous orders
2. the last two stock units bought simultaneously
3. two payments for one order
4. two refunds for one order
5. payment racing with cancellation
6. shipping racing with refund
7. two users claiming the last coupon

Requirements: Java 17 (or newer) and the MySQL Connector/J driver in the
Flyway `drivers` directory.

```powershell
java -cp ".tools\flyway-11.8.2\drivers\mysql-connector-j-8.4.0.jar" `
  "db\verify\phase2\ConcurrencyChecks.java" `
  "jdbc:mysql://127.0.0.1:3307/shopping_system?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai" `
  shop_app "<application-password>"
```

Use the application account password from `.env`. The test prints individual
PASS/FAIL lines and exits with a non-zero code if any check fails.

