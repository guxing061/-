-- Run only after reloading db/baseline/shop_db.sql.
-- This script mutates data and intentionally leaves the database dirty.
-- Reload the baseline afterwards.
USE shopping_system;

SELECT 'S0: seeded orders using coupons whose user_coupon.status is still unused' AS check_name;
SELECT o.order_id, o.order_no, o.uc_id, uc.status AS uc_status
FROM orders o
JOIN user_coupon uc ON uc.uc_id = o.uc_id
ORDER BY o.order_id;

SELECT 'S1: normal order using coupon 1' AS check_name;
SELECT sku_id, stock FROM sku WHERE sku_id IN (1, 4) ORDER BY sku_id;
CALL sp_place_order(1, 1, '[{"sku_id":1,"quantity":1},{"sku_id":4,"quantity":1}]', 1, @no1, @msg1);
SELECT @no1 AS order_no, @msg1 AS message;
SELECT sku_id, stock FROM sku WHERE sku_id IN (1, 4) ORDER BY sku_id;
SELECT uc_id, status FROM user_coupon WHERE uc_id = 1;

SELECT 'S2: duplicate SKU in the JSON array' AS check_name;
SELECT stock AS sku10_stock_before FROM sku WHERE sku_id = 10;
CALL sp_place_order(1, 1, '[{"sku_id":10,"quantity":1},{"sku_id":10,"quantity":1}]', 0, @no2, @msg2);
SELECT @no2 AS order_no, @msg2 AS message;
SELECT stock AS sku10_stock_after FROM sku WHERE sku_id = 10;

SELECT 'S3: an unrelated restock log is claimed by a later order' AS check_name;
SELECT log_id, sku_id, change_count, change_type, order_id
FROM stock_log WHERE sku_id = 7 ORDER BY log_id;
UPDATE sku SET stock = stock + 5 WHERE sku_id = 7;
CALL sp_place_order(1, 1, '[{"sku_id":7,"quantity":1}]', 0, @no3, @msg3);
SELECT @no3 AS order_no, @msg3 AS message;
SELECT log_id, sku_id, change_count, change_type, order_id
FROM stock_log WHERE sku_id = 7 ORDER BY log_id;

SELECT 'S4: an off-shelf product can still be ordered' AS check_name;
UPDATE product SET status = 0 WHERE product_id = 2;
SELECT product_id, product_name, status FROM product WHERE product_id = 2;
CALL sp_place_order(1, 1, '[{"sku_id":3,"quantity":1}]', 0, @no4, @msg4);
SELECT @no4 AS order_no, @msg4 AS message;

SELECT 'S5: insufficient stock rolls the order back' AS check_name;
SELECT stock AS sku11_stock_before FROM sku WHERE sku_id = 11;
SET @order_count_before = (SELECT COUNT(*) FROM orders);
CALL sp_place_order(1, 1, '[{"sku_id":11,"quantity":10}]', 0, @no5, @msg5);
SELECT @no5 AS order_no, @msg5 AS message;
SELECT stock AS sku11_stock_after FROM sku WHERE sku_id = 11;
SELECT @order_count_before AS orders_before, (SELECT COUNT(*) FROM orders) AS orders_after;

SELECT 'S6: expired coupon 3 is rejected' AS check_name;
SELECT stock AS sku10_stock_before_expired_coupon FROM sku WHERE sku_id = 10;
CALL sp_place_order(1, 1, '[{"sku_id":10,"quantity":10}]', 3, @no6, @msg6);
SELECT @no6 AS order_no, @msg6 AS message;
SELECT stock AS sku10_stock_after_expired_coupon FROM sku WHERE sku_id = 10;

SELECT 'S7: cancelling an order restores stock but not the coupon or log link' AS check_name;
SET @oid1 = (SELECT order_id FROM orders WHERE order_no = @no1);
CALL sp_cancel_order(@oid1, @cancel_msg);
SELECT @cancel_msg AS message;
SELECT uc_id, status FROM user_coupon WHERE uc_id = 1;
SELECT sku_id, stock FROM sku WHERE sku_id IN (1, 4) ORDER BY sku_id;
SELECT log_id, sku_id, change_count, change_type, order_id
FROM stock_log WHERE sku_id IN (1, 4) ORDER BY log_id;

SELECT 'S8: duplicate review for the same completed order and SKU is accepted' AS check_name;
INSERT INTO review (order_id, user_id, sku_id, rating, content)
VALUES (2, 1, 5, 3, 'duplicate review inserted by baseline verification');
SELECT COUNT(*) AS review_count_for_order2_sku5
FROM review WHERE order_id = 2 AND sku_id = 5;

SELECT 'S9: normal pay -> ship -> confirm path' AS check_name;
CALL sp_place_order(1, 1, '[{"sku_id":6,"quantity":1}]', 0, @no9, @msg9);
SET @oid9 = (SELECT order_id FROM orders WHERE order_no = @no9);
CALL sp_pay_order(@oid9, 1, @pay_msg);
CALL sp_ship_order(@oid9, @ship_msg);
CALL sp_confirm_order(@oid9, @confirm_msg);
SELECT @no9 AS order_no, @pay_msg AS pay_message, @ship_msg AS ship_message, @confirm_msg AS confirm_message;
SELECT order_id, order_no, status, pay_time FROM orders WHERE order_id = @oid9;
SELECT order_id, pay_no, pay_method, amount, status FROM payment WHERE order_id = @oid9;
