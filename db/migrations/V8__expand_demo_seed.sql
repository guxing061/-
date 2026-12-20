-- Expand the demo dataset with a third buyer, one completed order with a
-- review, and one paid-then-refunded order that returns a coupon.
--
-- This migration uses explicit DML rather than CALL statements. It is applied
-- by Flyway and must stay deterministic on top of the V6 seed repair. Orders
-- use recent dates so the demo reports and date filters have meaningful data.
-- The stock trigger still records inventory logs; the logs are then linked to
-- the two newly inserted orders.

-- Buyer Wangwu (password remains the same legacy SHA2 demo password).
INSERT INTO `user` (user_id, username, password, phone, role)
VALUES (4, 'wangwu', SHA2('123456', 256), '13800000004', 0);

INSERT INTO address (addr_id, user_id, receiver, phone, detail, is_default)
VALUES (4, 4, '王五', '13800000004', '南昌市青山湖区新地址 8 号', 1);

-- Wangwu claims coupon 2. remain_count is decremented once for the claim and
-- is not restored when a coupon is returned after a refund.
INSERT INTO user_coupon (uc_id, user_id, coupon_id, status, get_time)
VALUES (5, 4, 2, 0, DATE_SUB(NOW(), INTERVAL 3 DAY));
UPDATE coupon SET remain_count = remain_count - 1 WHERE coupon_id = 2;

-- Completed order 7: Wangwu buys two units of SKU 8, pays with Alipay.
INSERT INTO orders (
    order_id, order_no, user_id, uc_id,
    receiver_name, receiver_phone, receiver_addr,
    total_amount, discount, pay_amount, status,
    create_time, pay_time, ship_time, complete_time
) VALUES (
    7,
    CONCAT('SO', DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 5 DAY), '%Y%m%d'), '000007'),
    4, NULL,
    '王五', '13800000004', '南昌市青山湖区新地址 8 号',
    118.00, 0.00, 118.00, 4,
    DATE_SUB(NOW(), INTERVAL 5 DAY),
    DATE_ADD(DATE_SUB(NOW(), INTERVAL 5 DAY), INTERVAL 2 MINUTE),
    DATE_ADD(DATE_SUB(NOW(), INTERVAL 5 DAY), INTERVAL 1 HOUR),
    DATE_ADD(DATE_SUB(NOW(), INTERVAL 5 DAY), INTERVAL 1 DAY)
);

INSERT INTO order_item (
    item_id, order_id, sku_id, product_name, spec, price, quantity, subtotal
) VALUES (
    10, 7, 8, '印花短袖 T 恤', '印花/M', 59.00, 2, 118.00
);

INSERT INTO payment (pay_id, order_id, pay_no, pay_method, amount, status, pay_time)
VALUES (
    6, 7,
    CONCAT(
        'PAY',
        DATE_FORMAT(
            DATE_ADD(DATE_SUB(NOW(), INTERVAL 5 DAY), INTERVAL 2 MINUTE),
            '%Y%m%d%H%i%s'
        ),
        LPAD(7, 10, '0')
    ),
    2, 118.00, 1,
    DATE_ADD(DATE_SUB(NOW(), INTERVAL 5 DAY), INTERVAL 2 MINUTE)
);

INSERT INTO review (review_id, order_id, user_id, sku_id, rating, content, create_time)
VALUES (
    4, 7, 4, 8, 4, '印花清晰，面料柔软，日常穿很合适',
    DATE_ADD(DATE_SUB(NOW(), INTERVAL 4 DAY), INTERVAL 1 HOUR)
);

-- Completed order deducts two units from SKU 8.
UPDATE sku SET stock = stock - 2 WHERE sku_id = 8;
UPDATE stock_log
SET order_id = 7, create_time = DATE_SUB(NOW(), INTERVAL 5 DAY)
WHERE sku_id = 8 AND order_id IS NULL;

-- Refunded order 8: Wangwu uses coupon 2, pays, then refunds before shipment.
INSERT INTO orders (
    order_id, order_no, user_id, uc_id,
    receiver_name, receiver_phone, receiver_addr,
    total_amount, discount, pay_amount, status,
    create_time, pay_time, refund_time
) VALUES (
    8,
    CONCAT('SO', DATE_FORMAT(DATE_SUB(NOW(), INTERVAL 2 DAY), '%Y%m%d'), '000008'),
    4, 5,
    '王五', '13800000004', '南昌市青山湖区新地址 8 号',
    118.00, 20.00, 98.00, 6,
    DATE_SUB(NOW(), INTERVAL 2 DAY),
    DATE_ADD(DATE_SUB(NOW(), INTERVAL 2 DAY), INTERVAL 3 MINUTE),
    DATE_ADD(DATE_SUB(NOW(), INTERVAL 2 DAY), INTERVAL 1 HOUR)
);

INSERT INTO order_item (
    item_id, order_id, sku_id, product_name, spec, price, quantity, subtotal
) VALUES (
    11, 8, 8, '印花短袖 T 恤', '印花/M', 59.00, 2, 118.00
);

INSERT INTO payment (pay_id, order_id, pay_no, pay_method, amount, status, pay_time)
VALUES (
    7, 8,
    CONCAT(
        'PAY',
        DATE_FORMAT(
            DATE_ADD(DATE_SUB(NOW(), INTERVAL 2 DAY), INTERVAL 3 MINUTE),
            '%Y%m%d%H%i%s'
        ),
        LPAD(8, 10, '0')
    ),
    1, 98.00, 2,
    DATE_ADD(DATE_SUB(NOW(), INTERVAL 2 DAY), INTERVAL 3 MINUTE)
);

-- The refunded order restores its stock. The trigger records the deduction
-- and restoration; both rows are linked to order 8.
UPDATE sku SET stock = stock - 2 WHERE sku_id = 8;
UPDATE sku SET stock = stock + 2 WHERE sku_id = 8;
UPDATE stock_log
SET order_id = 8
WHERE sku_id = 8 AND order_id IS NULL;
UPDATE stock_log
SET create_time = DATE_SUB(NOW(), INTERVAL 2 DAY)
WHERE order_id = 8 AND change_count < 0;
UPDATE stock_log
SET create_time = DATE_ADD(DATE_SUB(NOW(), INTERVAL 2 DAY), INTERVAL 1 HOUR)
WHERE order_id = 8 AND change_count > 0;

