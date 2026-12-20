# Database migrations

Flyway 11.8.2 is now wired into the local database workflow for this project.

## Rules

- Never edit `db/baseline/shop_db.sql`; it is the immutable original baseline.
- The original baseline is treated as schema version **1**.
- Every change after the baseline is a new, immutable file named
  `V<number>__<description>.sql`.
- Never edit or rename a migration after it has been applied successfully.
  Add a new migration for any follow-up change.
- SQL migrations are applied by `scripts/mysql/migrate.ps1` as the `root`
  migration account. The application account does not run migrations.
- `flyway_schema_history` is managed by Flyway and must not be edited by hand
  except through Flyway's own `repair` command during development recovery.

## Current chain

| Version | Script |
|---|---|
| 1 | Original `shop_db.sql` baseline |
| 2 | `V2__extend_schema.sql` |
| 3 | `V3__order_view_and_review_trigger.sql` |
| 4 | `V4__coupon_procedures.sql` |
| 5 | `V5__order_procedures.sql` |
| 6 | `V6__repair_seed_data.sql` |
| 7 | `V7__query_indexes.sql` |
| 8 | `V8__expand_demo_seed.sql` |

## Commands

Apply pending migrations:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\mysql\migrate.ps1
```

Show migration status:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\mysql\migrate.ps1 -InfoOnly
```

Rebuild a fresh development database from the baseline and all migrations
(destructive):

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\mysql\reset-database.ps1 -Force
```

`scripts/mysql/init.ps1` also applies all migrations after initializing the
engine, loading the baseline and creating the application account.

`scripts/mysql/load-baseline.ps1` intentionally only restores the original
baseline. Run `migrate.ps1` afterwards, or use `reset-database.ps1` for the
combined operation.

