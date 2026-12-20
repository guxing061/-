-- Run as the application user against a clean baseline.
-- The insufficient-stock call exercises EXECUTE without changing data.
USE shopping_system;

CALL sp_place_order(1, 1, '[{"sku_id":11,"quantity":10}]', 0, @no, @msg);
SELECT @no AS order_no, @msg AS message;
SELECT stock AS sku11_stock_after_call FROM sku WHERE sku_id = 11;

SELECT COUNT(*) AS products FROM product;
SELECT COUNT(*) AS on_sale_rows FROM v_product_on_sale;

