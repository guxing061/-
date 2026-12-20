-- Phase 2 functional checks.
-- Requires a fresh database created by reset-database.ps1 (baseline + V2..V9).
-- This script mutates data and leaves expected test data behind.
-- Reset the database again after reviewing the output.
USE shopping_system;

SELECT '1.1 place order: duplicate SKU aggregated, coupon 1, user 1' AS section;
CALL sp_place_order(
    1, 1,
    '[{"sku_id":3,"quantity":1},{"sku_id":3,"quantity":1}]',
    1, @no_1, @msg_1
);
SELECT @no_1 AS order_no, @msg_1 AS message;
SET @oid_1 = (SELECT order_id FROM orders WHERE order_no = @no_1);
SELECT sku_id, product_name, spec, price, quantity, subtotal
FROM order_item WHERE order_id = @oid_1;
SELECT sku_id, stock FROM sku WHERE sku_id = 3;
SELECT log_id, sku_id, change_count, order_id
FROM stock_log WHERE order_id = @oid_1 ORDER BY log_id;

SELECT '1.2 pay / ship / confirm with ownership checks' AS section;
CALL sp_pay_order(@oid_1, 2, 1, @msg_pay_wrong);
SELECT 'pay by another user' AS step, @msg_pay_wrong AS message;
CALL sp_pay_order(@oid_1, 1, 2, @msg_pay);
CALL sp_ship_order(@oid_1, @msg_ship);
CALL sp_confirm_order(@oid_1, 2, @msg_confirm_wrong);
SELECT 'confirm by another user' AS step, @msg_confirm_wrong AS message;
CALL sp_confirm_order(@oid_1, 1, @msg_confirm);
SELECT @msg_pay AS pay_message, @msg_ship AS ship_message, @msg_confirm AS confirm_message;
SELECT order_id, status, pay_time, ship_time, complete_time
FROM orders WHERE order_id = @oid_1;
SELECT order_id, pay_method, amount, status
FROM payment WHERE order_id = @oid_1;

SELECT '1.3 submit one review for the completed order' AS section;
INSERT INTO review (order_id, user_id, sku_id, rating, content)
VALUES (@oid_1, 1, 3, 5, 'phase2 functional review');
SELECT review_id, order_id, user_id, sku_id, rating, content
FROM review WHERE order_id = @oid_1;

SELECT '2.1 claim coupon 1 as user 2, then reject duplicate claim' AS section;
CALL sp_claim_coupon(2, 1, @uc_2, @msg_claim);
SELECT @uc_2 AS uc_id, @msg_claim AS message;
SELECT remain_count FROM coupon WHERE coupon_id = 1;
CALL sp_claim_coupon(2, 1, @uc_2_dup, @msg_claim_dup);
SELECT 'duplicate claim' AS step, @uc_2_dup AS uc_id, @msg_claim_dup AS message;

SELECT '2.2 user 2 places an order with the coupon, then cancels it' AS section;
CALL sp_place_order(2, 3, '[{"sku_id":3,"quantity":1}]', @uc_2, @no_2, @msg_2);
SET @oid_2 = (SELECT order_id FROM orders WHERE order_no = @no_2);
SELECT @no_2 AS order_no, @msg_2 AS message;
CALL sp_cancel_order(@oid_2, 2, @msg_cancel_2);
SELECT @msg_cancel_2 AS message;
SELECT order_id, status, cancel_time, refund_time FROM orders WHERE order_id = @oid_2;
SELECT uc_id, status FROM user_coupon WHERE uc_id = @uc_2;
SELECT sku_id, stock FROM sku WHERE sku_id = 3;
SELECT log_id, sku_id, change_count, order_id
FROM stock_log WHERE order_id = @oid_2 ORDER BY log_id;

SELECT '2.3 user 2 places and pays another order, then refunds before shipment' AS section;
CALL sp_place_order(2, 3, '[{"sku_id":3,"quantity":1}]', @uc_2, @no_3, @msg_3);
SET @oid_3 = (SELECT order_id FROM orders WHERE order_no = @no_3);
CALL sp_pay_order(@oid_3, 2, 3, @msg_pay_3);
CALL sp_cancel_order(@oid_3, 2, @msg_refund_3);
SELECT @msg_pay_3 AS pay_message, @msg_refund_3 AS refund_message;
SELECT order_id, status, pay_time, cancel_time, refund_time FROM orders WHERE order_id = @oid_3;
SELECT order_id, status FROM payment WHERE order_id = @oid_3;
SELECT uc_id, status FROM user_coupon WHERE uc_id = @uc_2;
SELECT sku_id, stock FROM sku WHERE sku_id = 3;
SELECT log_id, sku_id, change_count, order_id
FROM stock_log WHERE order_id = @oid_3 ORDER BY log_id;
CALL sp_ship_order(@oid_3, @msg_ship_refunded);
SELECT 'ship a refunded order' AS step, @msg_ship_refunded AS message;

SELECT '2.4 unpaid timeout closes an order and returns its coupon' AS section;
CALL sp_place_order(2, 3, '[{"sku_id":3,"quantity":1}]', @uc_2, @no_4, @msg_4);
SET @oid_4 = (SELECT order_id FROM orders WHERE order_no = @no_4);
CALL sp_expire_unpaid_order(@oid_4, @msg_expire_4);
SELECT @msg_expire_4 AS message;
SELECT order_id, status, cancel_time FROM orders WHERE order_id = @oid_4;
SELECT uc_id, status FROM user_coupon WHERE uc_id = @uc_2;
SELECT log_id, sku_id, change_count, order_id
FROM stock_log WHERE order_id = @oid_4 ORDER BY log_id;
CALL sp_pay_order(@oid_4, 2, 1, @msg_pay_closed);
SELECT 'pay a closed order' AS step, @msg_pay_closed AS message;

SELECT '3. off-shelf product cannot be ordered' AS section;
UPDATE product SET status = 0 WHERE product_id = 2;
CALL sp_place_order(1, 1, '[{"sku_id":3,"quantity":1}]', 0, @no_5, @msg_5);
SELECT @no_5 AS order_no, @msg_5 AS message;
UPDATE product SET status = 1 WHERE product_id = 2;

SELECT '4. stock-log association after manual restock and order/cancel' AS section;
UPDATE sku SET stock = stock + 5 WHERE sku_id = 7;
SELECT log_id, sku_id, change_count, change_type, order_id
FROM stock_log WHERE sku_id = 7 ORDER BY log_id;
CALL sp_place_order(1, 1, '[{"sku_id":7,"quantity":1}]', 0, @no_6, @msg_6);
SET @oid_6 = (SELECT order_id FROM orders WHERE order_no = @no_6);
CALL sp_cancel_order(@oid_6, 1, @msg_cancel_6);
SELECT @no_6 AS order_no, @msg_6 AS place_message, @msg_cancel_6 AS cancel_message;
SELECT log_id, sku_id, change_count, change_type, order_id
FROM stock_log WHERE sku_id = 7 ORDER BY log_id;

SELECT '5. invalid items, invalid address and expired coupon' AS section;
CALL sp_place_order(1, 1, '[]', 0, @no_7, @msg_7);
SELECT 'empty items' AS step, @no_7 AS order_no, @msg_7 AS message;
CALL sp_place_order(1, 1, '[{"sku_id":3,"quantity":-1}]', 0, @no_8, @msg_8);
SELECT 'negative quantity' AS step, @no_8 AS order_no, @msg_8 AS message;
CALL sp_place_order(1, 1, '[{"sku_id":999999,"quantity":1}]', 0, @no_9, @msg_9);
SELECT 'missing SKU' AS step, @no_9 AS order_no, @msg_9 AS message;
CALL sp_place_order(1, 3, '[{"sku_id":3,"quantity":1}]', 0, @no_10, @msg_10);
SELECT 'foreign address' AS step, @no_10 AS order_no, @msg_10 AS message;
CALL sp_claim_coupon(2, 3, @uc_expired, @msg_expired);
SELECT 'claim expired coupon 3' AS step, @uc_expired AS uc_id, @msg_expired AS message;

SELECT '6. ownership and invalid payment method' AS section;
CALL sp_place_order(2, 3, '[{"sku_id":10,"quantity":1}]', 0, @no_11, @msg_11);
SET @oid_11 = (SELECT order_id FROM orders WHERE order_no = @no_11);
CALL sp_cancel_order(@oid_11, 1, @msg_cancel_wrong);
SELECT 'cancel another user order' AS step, @msg_cancel_wrong AS message;
CALL sp_cancel_order(@oid_11, 2, @msg_cancel_11);
SELECT 'cancel own order' AS step, @msg_cancel_11 AS message;
CALL sp_place_order(1, 1, '[{"sku_id":10,"quantity":1}]', 0, @no_12, @msg_12);
SET @oid_12 = (SELECT order_id FROM orders WHERE order_no = @no_12);
CALL sp_pay_order(@oid_12, 1, 9, @msg_method);
SELECT 'invalid payment method' AS step, @msg_method AS message;

SELECT '7. explicit coupon expiry procedure' AS section;
INSERT INTO coupon (
    coupon_name, threshold, amount, total_count, remain_count, status, start_time, end_time
) VALUES (
    '阶段2过期券测试', 10.00, 1.00, 10, 10, 1,
    DATE_SUB(NOW(), INTERVAL 10 DAY), DATE_SUB(NOW(), INTERVAL 1 DAY)
);
SET @cid_exp = LAST_INSERT_ID();
INSERT INTO user_coupon (user_id, coupon_id, status) VALUES (2, @cid_exp, 0);
CALL sp_expire_user_coupons(@expired_count);
SELECT @expired_count AS expired_count,
       (SELECT status FROM user_coupon WHERE user_id = 2 AND coupon_id = @cid_exp) AS uc_status;

SELECT '8. stopped coupon cannot be claimed' AS section;
INSERT INTO coupon (
    coupon_name, threshold, amount, total_count, remain_count, status, start_time, end_time
) VALUES (
    '阶段2停止领取测试', 10.00, 1.00, 5, 5, 0,
    DATE_SUB(NOW(), INTERVAL 1 DAY), DATE_ADD(NOW(), INTERVAL 1 DAY)
);
SET @cid_stopped = LAST_INSERT_ID();
CALL sp_claim_coupon(1, @cid_stopped, @uc_stopped, @msg_stopped);
SELECT @uc_stopped AS uc_id, @msg_stopped AS message;
SELECT remain_count FROM coupon WHERE coupon_id = @cid_stopped;

SELECT '9. review rule and product snapshot' AS section;
INSERT INTO review (order_id, user_id, sku_id, rating, content)
VALUES (1, 1, 4, 5, 'phase2 review on seeded completed order');
SELECT review_id, order_id, user_id, sku_id, rating
FROM review WHERE order_id = 1;

CALL sp_place_order(1, 1, '[{"sku_id":3,"quantity":1}]', 0, @no_13, @msg_13);
SET @oid_13 = (SELECT order_id FROM orders WHERE order_no = @no_13);
UPDATE product SET product_name = '阶段2快照改名' WHERE product_id = 2;
UPDATE sku SET spec = '阶段2快照新规格' WHERE sku_id = 3;
SELECT order_id, product_name, spec
FROM order_item WHERE order_id = @oid_13;
SELECT 订单编号, 商品名称, 规格, 订单状态
FROM v_order_full WHERE 订单编号 = @oid_13;
