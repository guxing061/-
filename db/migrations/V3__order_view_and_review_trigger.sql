-- Use the frozen order-item snapshots in the order view and add status 6.
CREATE OR REPLACE VIEW v_order_full AS
SELECT o.order_id       AS 订单编号,
       o.order_no       AS 订单号,
       u.username       AS 买家,
       oi.product_name  AS 商品名称,
       oi.spec          AS 规格,
       oi.price         AS 成交单价,
       oi.quantity      AS 数量,
       oi.subtotal      AS 小计,
       o.pay_amount     AS 实付金额,
       CASE o.status
           WHEN 1 THEN '待支付'
           WHEN 2 THEN '已支付'
           WHEN 3 THEN '已发货'
           WHEN 4 THEN '已完成'
           WHEN 5 THEN '已取消'
           WHEN 6 THEN '已退款'
           ELSE '未知'
       END AS 订单状态,
       o.create_time    AS 下单时间
FROM orders o
JOIN `user` u ON o.user_id = u.user_id
JOIN order_item oi ON o.order_id = oi.order_id;

-- Enforce the review rules with clear messages. The unique key added in V2
-- remains the final guard against concurrent duplicate submissions.
DROP TRIGGER IF EXISTS trg_review_check;

DELIMITER //
CREATE TRIGGER trg_review_check
BEFORE INSERT ON review
FOR EACH ROW
BEGIN
    DECLARE v_status TINYINT;

    SET v_status = (
        SELECT o.status
        FROM orders o
        WHERE o.order_id = NEW.order_id AND o.user_id = NEW.user_id
        LIMIT 1
    );

    IF v_status IS NULL OR v_status <> 4 THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = '评价失败：只有已完成且属于当前用户的订单才能评价';
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM order_item
        WHERE order_id = NEW.order_id AND sku_id = NEW.sku_id
    ) THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = '评价失败：该订单中没有购买过此商品';
    END IF;

    IF EXISTS (
        SELECT 1 FROM review
        WHERE order_id = NEW.order_id AND sku_id = NEW.sku_id
    ) THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = '评价失败：该订单中的该商品已经评价过';
    END IF;
END//
DELIMITER ;

