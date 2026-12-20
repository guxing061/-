-- Read-only inventory of the original baseline.
USE shopping_system;

SELECT VERSION() AS mysql_version,
       @@port AS server_port,
       @@character_set_server AS server_charset,
       @@collation_server AS server_collation,
       @@time_zone AS session_time_zone,
       @@system_time_zone AS system_time_zone;

SELECT schema_name,
       default_character_set_name,
       default_collation_name
FROM information_schema.schemata
WHERE schema_name = 'shopping_system';

SELECT 'base_tables' AS object_type, COUNT(*) AS object_count
FROM information_schema.tables
WHERE table_schema = 'shopping_system' AND table_type = 'BASE TABLE'
UNION ALL
SELECT 'views', COUNT(*)
FROM information_schema.views
WHERE table_schema = 'shopping_system'
UNION ALL
SELECT 'triggers', COUNT(*)
FROM information_schema.triggers
WHERE trigger_schema = 'shopping_system'
UNION ALL
SELECT 'procedures', COUNT(*)
FROM information_schema.routines
WHERE routine_schema = 'shopping_system' AND routine_type = 'PROCEDURE';

SELECT trigger_name, event_manipulation, event_object_table, action_timing
FROM information_schema.triggers
WHERE trigger_schema = 'shopping_system'
ORDER BY trigger_name;

SELECT routine_name, routine_type, sql_data_access
FROM information_schema.routines
WHERE routine_schema = 'shopping_system'
ORDER BY routine_type, routine_name;

SELECT table_name
FROM information_schema.views
WHERE table_schema = 'shopping_system'
ORDER BY table_name;

SELECT 'user' AS table_name, COUNT(*) AS row_count FROM `user`
UNION ALL SELECT 'address', COUNT(*) FROM address
UNION ALL SELECT 'category', COUNT(*) FROM category
UNION ALL SELECT 'product', COUNT(*) FROM product
UNION ALL SELECT 'sku', COUNT(*) FROM sku
UNION ALL SELECT 'cart_item', COUNT(*) FROM cart_item
UNION ALL SELECT 'coupon', COUNT(*) FROM coupon
UNION ALL SELECT 'user_coupon', COUNT(*) FROM user_coupon
UNION ALL SELECT 'orders', COUNT(*) FROM orders
UNION ALL SELECT 'order_item', COUNT(*) FROM order_item
UNION ALL SELECT 'payment', COUNT(*) FROM payment
UNION ALL SELECT 'review', COUNT(*) FROM review
UNION ALL SELECT 'stock_log', COUNT(*) FROM stock_log
ORDER BY table_name;

