-- Rewritten transactional order procedures.
-- Ownership is checked for buyer actions; administrator checks are handled by
-- the application before calling sp_ship_order and administrative endpoints.

DROP PROCEDURE IF EXISTS sp_place_order;
DROP PROCEDURE IF EXISTS sp_pay_order;
DROP PROCEDURE IF EXISTS sp_cancel_order;
DROP PROCEDURE IF EXISTS sp_expire_unpaid_order;
DROP PROCEDURE IF EXISTS sp_ship_order;
DROP PROCEDURE IF EXISTS sp_confirm_order;

DELIMITER //

CREATE PROCEDURE sp_place_order(
    IN p_user_id INT,
    IN p_addr_id INT,
    IN p_items JSON,
    IN p_uc_id INT,
    OUT p_order_no VARCHAR(32),
    OUT p_msg VARCHAR(100)
)
outer_sp: BEGIN
    sp: BEGIN
    DECLARE v_not_found TINYINT DEFAULT 0;
    DECLARE v_i INT DEFAULT 0;
    DECLARE v_n INT DEFAULT 0;
    DECLARE v_sku INT;
    DECLARE v_qty INT;
    DECLARE v_sku_text VARCHAR(100);
    DECLARE v_qty_text VARCHAR(100);
    DECLARE v_price DECIMAL(10,2);
    DECLARE v_stock INT;
    DECLARE v_spec VARCHAR(50);
    DECLARE v_product_name VARCHAR(100);
    DECLARE v_pstatus TINYINT;
    DECLARE v_log_before INT;
    DECLARE v_total DECIMAL(10,2) DEFAULT 0;
    DECLARE v_discount DECIMAL(10,2) DEFAULT 0;
    DECLARE v_pay DECIMAL(10,2);
    DECLARE v_order_id INT;
    DECLARE v_receiver VARCHAR(50);
    DECLARE v_phone VARCHAR(20);
    DECLARE v_addr VARCHAR(200);
    DECLARE v_uc_status TINYINT;
    DECLARE v_uc_amount DECIMAL(10,2);
    DECLARE v_uc_threshold DECIMAL(10,2);
    DECLARE v_uc_start DATETIME;
    DECLARE v_uc_end DATETIME;
    DECLARE v_locked_count INT DEFAULT 0;
    DECLARE v_item_count INT DEFAULT 0;
    DECLARE v_log_count INT DEFAULT 0;
    DECLARE v_fail_msg VARCHAR(100) DEFAULT NULL;
    DECLARE v_err VARCHAR(200);

    DECLARE cur_sku CURSOR FOR
        SELECT t.sku_id, t.quantity, s.price, s.stock, s.spec, p.product_name, p.status
        FROM tmp_items t
        JOIN sku s ON s.sku_id = t.sku_id
        JOIN product p ON p.product_id = s.product_id
        ORDER BY t.sku_id
        FOR UPDATE;

    DECLARE CONTINUE HANDLER FOR NOT FOUND SET v_not_found = 1;
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        GET DIAGNOSTICS CONDITION 1 v_err = MESSAGE_TEXT;
        ROLLBACK;
        SET p_order_no = NULL;
        SET p_msg = LEFT(CONCAT('下单失败：数据库异常（', IFNULL(v_err, '未知错误'), '）'), 100);
    END;

    SET p_order_no = NULL;
    SET p_msg = '下单失败';

    DROP TEMPORARY TABLE IF EXISTS tmp_items;
    DROP TEMPORARY TABLE IF EXISTS tmp_locked;
    CREATE TEMPORARY TABLE tmp_items (
        sku_id INT NOT NULL PRIMARY KEY,
        quantity INT NOT NULL
    );
    CREATE TEMPORARY TABLE tmp_locked (
        sku_id INT NOT NULL PRIMARY KEY,
        quantity INT NOT NULL,
        price DECIMAL(10,2) NOT NULL,
        product_name VARCHAR(100) NOT NULL,
        spec VARCHAR(50) NOT NULL,
        log_before INT NOT NULL
    );

    IF p_items IS NULL OR JSON_TYPE(p_items) <> 'ARRAY' THEN
        SET p_msg = '下单失败：商品明细格式不正确';
        LEAVE sp;
    END IF;
    SET v_n = JSON_LENGTH(p_items);
    IF v_n IS NULL OR v_n = 0 THEN
        SET p_msg = '下单失败：商品明细为空';
        LEAVE sp;
    END IF;

    WHILE v_i < v_n DO
        SET v_sku_text = JSON_UNQUOTE(JSON_EXTRACT(p_items, CONCAT('$[', v_i, '].sku_id')));
        SET v_qty_text = JSON_UNQUOTE(JSON_EXTRACT(p_items, CONCAT('$[', v_i, '].quantity')));
        IF v_sku_text IS NULL OR v_qty_text IS NULL
           OR v_sku_text NOT REGEXP '^[0-9]+$'
           OR v_qty_text NOT REGEXP '^[0-9]+$' THEN
            SET p_msg = '下单失败：商品明细格式不正确';
            LEAVE sp;
        END IF;
        SET v_sku = CAST(v_sku_text AS UNSIGNED);
        SET v_qty = CAST(v_qty_text AS UNSIGNED);
        IF v_sku <= 0 OR v_qty <= 0 THEN
            SET p_msg = '下单失败：商品明细格式不正确';
            LEAVE sp;
        END IF;
        INSERT INTO tmp_items (sku_id, quantity)
        VALUES (v_sku, v_qty)
        ON DUPLICATE KEY UPDATE quantity = quantity + VALUES(quantity);
        SET v_i = v_i + 1;
    END WHILE;

    SET TRANSACTION ISOLATION LEVEL READ COMMITTED;
    START TRANSACTION;

    SET v_not_found = 0;
    SELECT receiver, phone, detail
    INTO v_receiver, v_phone, v_addr
    FROM address
    WHERE addr_id = p_addr_id AND user_id = p_user_id
    FOR SHARE;
    IF v_not_found = 1 OR v_receiver IS NULL THEN
        ROLLBACK;
        SET p_msg = '下单失败：收货地址不存在';
        LEAVE sp;
    END IF;

    OPEN cur_sku;
    SET v_not_found = 0;
    read_items: LOOP
        FETCH cur_sku INTO v_sku, v_qty, v_price, v_stock, v_spec, v_product_name, v_pstatus;
        IF v_not_found = 1 THEN
            LEAVE read_items;
        END IF;
        IF v_pstatus <> 1 THEN
            SET v_fail_msg = '下单失败：商品已下架';
            LEAVE read_items;
        END IF;
        IF v_stock < v_qty THEN
            SET v_fail_msg = '下单失败：有商品库存不足';
            LEAVE read_items;
        END IF;
        SELECT COALESCE(MAX(log_id), 0)
        INTO v_log_before
        FROM stock_log
        WHERE sku_id = v_sku;
        INSERT INTO tmp_locked (sku_id, quantity, price, product_name, spec, log_before)
        VALUES (v_sku, v_qty, v_price, v_product_name, v_spec, v_log_before);
        SET v_locked_count = v_locked_count + 1;
    END LOOP;
    CLOSE cur_sku;

    IF v_fail_msg IS NOT NULL THEN
        ROLLBACK;
        SET p_msg = v_fail_msg;
        LEAVE sp;
    END IF;
    SELECT COUNT(*) INTO v_item_count FROM tmp_items;
    IF v_locked_count <> v_item_count THEN
        ROLLBACK;
        SET p_msg = '下单失败：部分商品不存在';
        LEAVE sp;
    END IF;

    SELECT COALESCE(SUM(price * quantity), 0)
    INTO v_total
    FROM tmp_locked;

    IF p_uc_id IS NOT NULL AND p_uc_id <> 0 THEN
        SET v_not_found = 0;
        SET v_uc_status = NULL;
        SELECT uc.status, c.amount, c.threshold, c.start_time, c.end_time
        INTO v_uc_status, v_uc_amount, v_uc_threshold, v_uc_start, v_uc_end
        FROM user_coupon uc
        JOIN coupon c ON c.coupon_id = uc.coupon_id
        WHERE uc.uc_id = p_uc_id AND uc.user_id = p_user_id
        FOR UPDATE;
        IF v_not_found = 1 OR v_uc_status IS NULL
           OR v_uc_status <> 0
           OR NOW() < v_uc_start OR NOW() > v_uc_end
           OR v_total < v_uc_threshold THEN
            ROLLBACK;
            SET p_msg = '下单失败：优惠券不可用（已用/过期/不满足门槛）';
            LEAVE sp;
        END IF;
        UPDATE user_coupon
        SET status = 1
        WHERE uc_id = p_uc_id AND user_id = p_user_id AND status = 0;
        IF ROW_COUNT() <> 1 THEN
            ROLLBACK;
            SET p_msg = '下单失败：优惠券不可用（已用/过期/不满足门槛）';
            LEAVE sp;
        END IF;
        SET v_discount = v_uc_amount;
    END IF;

    SET v_pay = v_total - v_discount;
    INSERT INTO orders (order_no, user_id, uc_id, receiver_name, receiver_phone,
                        receiver_addr, total_amount, discount, pay_amount, status)
    VALUES ('TMP', p_user_id,
            IF(p_uc_id IS NULL OR p_uc_id = 0, NULL, p_uc_id),
            v_receiver, v_phone, v_addr, v_total, v_discount, v_pay, 1);
    SET v_order_id = LAST_INSERT_ID();
    SET p_order_no = CONCAT('SO', DATE_FORMAT(NOW(), '%Y%m%d'), LPAD(v_order_id, 6, '0'));
    UPDATE orders SET order_no = p_order_no WHERE order_id = v_order_id;

    UPDATE sku s
    JOIN tmp_locked t ON s.sku_id = t.sku_id
    SET s.stock = s.stock - t.quantity
    WHERE s.stock >= t.quantity;
    IF ROW_COUNT() <> v_locked_count THEN
        ROLLBACK;
        SET p_order_no = NULL;
        SET p_msg = '下单失败：并发下单导致库存不足';
        LEAVE sp;
    END IF;

    UPDATE stock_log sl
    JOIN tmp_locked t ON sl.sku_id = t.sku_id
    SET sl.order_id = v_order_id
    WHERE sl.log_id > t.log_before AND sl.order_id IS NULL;
    SELECT COUNT(*) INTO v_log_count FROM stock_log WHERE order_id = v_order_id;
    IF v_log_count <> v_locked_count THEN
        ROLLBACK;
        SET p_order_no = NULL;
        SET p_msg = '下单失败：库存流水记录异常';
        LEAVE sp;
    END IF;

    INSERT INTO order_item (order_id, sku_id, product_name, spec, price, quantity, subtotal)
    SELECT v_order_id, sku_id, product_name, spec, price, quantity, price * quantity
    FROM tmp_locked;

        COMMIT;
        SET p_msg = CONCAT('下单成功，应付 ', v_pay, ' 元');
    END sp;
    DROP TEMPORARY TABLE IF EXISTS tmp_items;
    DROP TEMPORARY TABLE IF EXISTS tmp_locked;
END outer_sp//

CREATE PROCEDURE sp_pay_order(
    IN p_order_id INT,
    IN p_user_id INT,
    IN p_method TINYINT,
    OUT p_msg VARCHAR(100)
)
proc: BEGIN
    DECLARE v_not_found TINYINT DEFAULT 0;
    DECLARE v_status TINYINT;
    DECLARE v_owner INT;
    DECLARE v_amount DECIMAL(10,2);
    DECLARE v_err VARCHAR(200);

    DECLARE CONTINUE HANDLER FOR NOT FOUND SET v_not_found = 1;
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        GET DIAGNOSTICS CONDITION 1 v_err = MESSAGE_TEXT;
        ROLLBACK;
        SET p_msg = LEFT(CONCAT('支付失败：数据库异常（', IFNULL(v_err, '未知错误'), '）'), 100);
    END;

    SET p_msg = '支付失败';
    IF p_method IS NULL OR p_method NOT IN (1, 2, 3) THEN
        SET p_msg = '支付失败：支付方式不正确';
        LEAVE proc;
    END IF;

    SET TRANSACTION ISOLATION LEVEL READ COMMITTED;
    START TRANSACTION;

    SET v_not_found = 0;
    SELECT status, user_id, pay_amount
    INTO v_status, v_owner, v_amount
    FROM orders
    WHERE order_id = p_order_id
    FOR UPDATE;
    IF v_not_found = 1 OR v_status IS NULL THEN
        ROLLBACK;
        SET p_msg = '支付失败：订单不存在';
        LEAVE proc;
    END IF;
    IF p_user_id IS NULL OR v_owner <> p_user_id THEN
        ROLLBACK;
        SET p_msg = '支付失败：无权操作该订单';
        LEAVE proc;
    END IF;
    IF v_status <> 1 THEN
        ROLLBACK;
        SET p_msg = '支付失败：当前订单状态不可支付';
        LEAVE proc;
    END IF;

    INSERT INTO payment (order_id, pay_no, pay_method, amount, status)
    VALUES (
        p_order_id,
        CONCAT('PAY', DATE_FORMAT(NOW(), '%Y%m%d%H%i%s'), LPAD(p_order_id, 10, '0')),
        p_method,
        v_amount,
        1
    );
    UPDATE orders
    SET status = 2, pay_time = NOW()
    WHERE order_id = p_order_id AND status = 1;
    IF ROW_COUNT() <> 1 THEN
        ROLLBACK;
        SET p_msg = '支付失败：订单状态已变化';
        LEAVE proc;
    END IF;

    COMMIT;
    SET p_msg = CONCAT('支付成功，金额 ', v_amount, ' 元');
END proc//

CREATE PROCEDURE sp_cancel_order(
    IN p_order_id INT,
    IN p_user_id INT,
    OUT p_msg VARCHAR(100)
)
outer_sp: BEGIN
    sp: BEGIN
    DECLARE v_not_found TINYINT DEFAULT 0;
    DECLARE v_status TINYINT;
    DECLARE v_owner INT;
    DECLARE v_uc_id INT;
    DECLARE v_sku INT;
    DECLARE v_qty INT;
    DECLARE v_log_before INT;
    DECLARE v_uc_status TINYINT;
    DECLARE v_c_start DATETIME;
    DECLARE v_c_end DATETIME;
    DECLARE v_err VARCHAR(200);

    DECLARE cur_restore CURSOR FOR
        SELECT s.sku_id, SUM(oi.quantity)
        FROM order_item oi
        JOIN sku s ON s.sku_id = oi.sku_id
        WHERE oi.order_id = p_order_id
        GROUP BY s.sku_id
        ORDER BY s.sku_id
        FOR UPDATE;

    DECLARE CONTINUE HANDLER FOR NOT FOUND SET v_not_found = 1;
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        GET DIAGNOSTICS CONDITION 1 v_err = MESSAGE_TEXT;
        ROLLBACK;
        SET p_msg = LEFT(CONCAT('取消/退款失败：数据库异常（', IFNULL(v_err, '未知错误'), '）'), 100);
    END;

    SET p_msg = '取消/退款失败';
    IF p_order_id IS NULL OR p_user_id IS NULL THEN
        SET p_msg = '取消/退款失败：参数不正确';
        LEAVE sp;
    END IF;

    DROP TEMPORARY TABLE IF EXISTS tmp_restore;
    CREATE TEMPORARY TABLE tmp_restore (
        sku_id INT NOT NULL PRIMARY KEY,
        quantity INT NOT NULL,
        log_before INT NOT NULL
    );

    SET TRANSACTION ISOLATION LEVEL READ COMMITTED;
    START TRANSACTION;

    SET v_not_found = 0;
    SELECT status, user_id, uc_id
    INTO v_status, v_owner, v_uc_id
    FROM orders
    WHERE order_id = p_order_id
    FOR UPDATE;
    IF v_not_found = 1 OR v_status IS NULL THEN
        ROLLBACK;
        SET p_msg = '取消/退款失败：订单不存在';
        LEAVE sp;
    END IF;
    IF v_owner <> p_user_id THEN
        ROLLBACK;
        SET p_msg = '取消/退款失败：无权操作该订单';
        LEAVE sp;
    END IF;
    IF v_status NOT IN (1, 2) THEN
        ROLLBACK;
        SET p_msg = '取消/退款失败：当前订单状态不允许取消或退款';
        LEAVE sp;
    END IF;

    OPEN cur_restore;
    SET v_not_found = 0;
    restore_items: LOOP
        FETCH cur_restore INTO v_sku, v_qty;
        IF v_not_found = 1 THEN
            LEAVE restore_items;
        END IF;
        SELECT COALESCE(MAX(log_id), 0)
        INTO v_log_before
        FROM stock_log
        WHERE sku_id = v_sku;
        INSERT INTO tmp_restore (sku_id, quantity, log_before)
        VALUES (v_sku, v_qty, v_log_before);
    END LOOP;
    CLOSE cur_restore;

    UPDATE sku s
    JOIN tmp_restore t ON s.sku_id = t.sku_id
    SET s.stock = s.stock + t.quantity;

    UPDATE stock_log sl
    JOIN tmp_restore t ON sl.sku_id = t.sku_id
    SET sl.order_id = p_order_id
    WHERE sl.log_id > t.log_before AND sl.order_id IS NULL;

    IF v_uc_id IS NOT NULL THEN
        SET v_not_found = 0;
        SET v_uc_status = NULL;
        SELECT uc.status, c.start_time, c.end_time
        INTO v_uc_status, v_c_start, v_c_end
        FROM user_coupon uc
        JOIN coupon c ON c.coupon_id = uc.coupon_id
        WHERE uc.uc_id = v_uc_id
        FOR UPDATE;
        IF v_not_found = 1 OR v_uc_status IS NULL THEN
            ROLLBACK;
            SET p_msg = '取消/退款失败：优惠券数据异常';
            LEAVE sp;
        END IF;
        UPDATE user_coupon
        SET status = IF(NOW() BETWEEN v_c_start AND v_c_end, 0, 2)
        WHERE uc_id = v_uc_id AND status = 1;
    END IF;

    IF v_status = 1 THEN
        UPDATE orders
        SET status = 5, cancel_time = NOW()
        WHERE order_id = p_order_id AND status = 1;
        IF ROW_COUNT() <> 1 THEN
            ROLLBACK;
            SET p_msg = '取消失败：订单状态已变化';
            LEAVE sp;
        END IF;
        COMMIT;
        SET p_msg = '订单已取消，库存已回补';
    ELSE
        UPDATE payment
        SET status = 2
        WHERE order_id = p_order_id AND status = 1;
        IF ROW_COUNT() <> 1 THEN
            ROLLBACK;
            SET p_msg = '退款失败：支付记录状态异常';
            LEAVE sp;
        END IF;
        UPDATE orders
        SET status = 6, refund_time = NOW()
        WHERE order_id = p_order_id AND status = 2;
        IF ROW_COUNT() <> 1 THEN
            ROLLBACK;
            SET p_msg = '退款失败：订单状态已变化';
            LEAVE sp;
        END IF;
        COMMIT;
        SET p_msg = '退款成功，库存和优惠券已恢复';
    END IF;
    END sp;
    DROP TEMPORARY TABLE IF EXISTS tmp_restore;
END outer_sp//

CREATE PROCEDURE sp_expire_unpaid_order(
    IN p_order_id INT,
    OUT p_msg VARCHAR(100)
)
outer_sp: BEGIN
    sp: BEGIN
    DECLARE v_not_found TINYINT DEFAULT 0;
    DECLARE v_status TINYINT;
    DECLARE v_uc_id INT;
    DECLARE v_sku INT;
    DECLARE v_qty INT;
    DECLARE v_log_before INT;
    DECLARE v_uc_status TINYINT;
    DECLARE v_c_start DATETIME;
    DECLARE v_c_end DATETIME;
    DECLARE v_err VARCHAR(200);

    DECLARE cur_restore CURSOR FOR
        SELECT s.sku_id, SUM(oi.quantity)
        FROM order_item oi
        JOIN sku s ON s.sku_id = oi.sku_id
        WHERE oi.order_id = p_order_id
        GROUP BY s.sku_id
        ORDER BY s.sku_id
        FOR UPDATE;

    DECLARE CONTINUE HANDLER FOR NOT FOUND SET v_not_found = 1;
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        GET DIAGNOSTICS CONDITION 1 v_err = MESSAGE_TEXT;
        ROLLBACK;
        SET p_msg = LEFT(CONCAT('自动关闭失败：数据库异常（', IFNULL(v_err, '未知错误'), '）'), 100);
    END;

    SET p_msg = '自动关闭失败';
    IF p_order_id IS NULL THEN
        SET p_msg = '自动关闭失败：参数不正确';
        LEAVE sp;
    END IF;

    DROP TEMPORARY TABLE IF EXISTS tmp_restore;
    CREATE TEMPORARY TABLE tmp_restore (
        sku_id INT NOT NULL PRIMARY KEY,
        quantity INT NOT NULL,
        log_before INT NOT NULL
    );

    SET TRANSACTION ISOLATION LEVEL READ COMMITTED;
    START TRANSACTION;

    SET v_not_found = 0;
    SELECT status, uc_id
    INTO v_status, v_uc_id
    FROM orders
    WHERE order_id = p_order_id
    FOR UPDATE;
    IF v_not_found = 1 OR v_status IS NULL THEN
        ROLLBACK;
        SET p_msg = '自动关闭失败：订单不存在';
        LEAVE sp;
    END IF;
    IF v_status <> 1 THEN
        ROLLBACK;
        SET p_msg = '自动关闭失败：只有待支付订单才能关闭';
        LEAVE sp;
    END IF;

    OPEN cur_restore;
    SET v_not_found = 0;
    restore_items: LOOP
        FETCH cur_restore INTO v_sku, v_qty;
        IF v_not_found = 1 THEN
            LEAVE restore_items;
        END IF;
        SELECT COALESCE(MAX(log_id), 0)
        INTO v_log_before
        FROM stock_log
        WHERE sku_id = v_sku;
        INSERT INTO tmp_restore (sku_id, quantity, log_before)
        VALUES (v_sku, v_qty, v_log_before);
    END LOOP;
    CLOSE cur_restore;

    UPDATE sku s
    JOIN tmp_restore t ON s.sku_id = t.sku_id
    SET s.stock = s.stock + t.quantity;

    UPDATE stock_log sl
    JOIN tmp_restore t ON sl.sku_id = t.sku_id
    SET sl.order_id = p_order_id
    WHERE sl.log_id > t.log_before AND sl.order_id IS NULL;

    IF v_uc_id IS NOT NULL THEN
        SET v_not_found = 0;
        SET v_uc_status = NULL;
        SELECT uc.status, c.start_time, c.end_time
        INTO v_uc_status, v_c_start, v_c_end
        FROM user_coupon uc
        JOIN coupon c ON c.coupon_id = uc.coupon_id
        WHERE uc.uc_id = v_uc_id
        FOR UPDATE;
        IF v_not_found = 1 OR v_uc_status IS NULL THEN
            ROLLBACK;
            SET p_msg = '自动关闭失败：优惠券数据异常';
            LEAVE sp;
        END IF;
        UPDATE user_coupon
        SET status = IF(NOW() BETWEEN v_c_start AND v_c_end, 0, 2)
        WHERE uc_id = v_uc_id AND status = 1;
    END IF;

    UPDATE orders
    SET status = 5, cancel_time = NOW()
    WHERE order_id = p_order_id AND status = 1;
    IF ROW_COUNT() <> 1 THEN
        ROLLBACK;
        SET p_msg = '自动关闭失败：订单状态已变化';
        LEAVE sp;
    END IF;

    COMMIT;
    SET p_msg = '未支付订单已关闭，库存已回补';
    END sp;
    DROP TEMPORARY TABLE IF EXISTS tmp_restore;
END outer_sp//

CREATE PROCEDURE sp_ship_order(
    IN p_order_id INT,
    OUT p_msg VARCHAR(100)
)
proc: BEGIN
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        SET p_msg = '发货失败：数据库异常';
    END;

    SET p_msg = '发货失败';
    IF p_order_id IS NULL THEN
        SET p_msg = '发货失败：参数不正确';
        LEAVE proc;
    END IF;

    SET TRANSACTION ISOLATION LEVEL READ COMMITTED;
    START TRANSACTION;
    UPDATE orders
    SET status = 3, ship_time = NOW()
    WHERE order_id = p_order_id AND status = 2;
    IF ROW_COUNT() <> 1 THEN
        ROLLBACK;
        SET p_msg = '发货失败：只有已支付订单才能发货';
        LEAVE proc;
    END IF;
    COMMIT;
    SET p_msg = '发货成功';
END proc//

CREATE PROCEDURE sp_confirm_order(
    IN p_order_id INT,
    IN p_user_id INT,
    OUT p_msg VARCHAR(100)
)
proc: BEGIN
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        SET p_msg = '确认收货失败：数据库异常';
    END;

    SET p_msg = '确认收货失败';
    IF p_order_id IS NULL OR p_user_id IS NULL THEN
        SET p_msg = '确认收货失败：参数不正确';
        LEAVE proc;
    END IF;

    SET TRANSACTION ISOLATION LEVEL READ COMMITTED;
    START TRANSACTION;
    UPDATE orders
    SET status = 4, complete_time = NOW()
    WHERE order_id = p_order_id AND user_id = p_user_id AND status = 3;
    IF ROW_COUNT() <> 1 THEN
        ROLLBACK;
        SET p_msg = '确认收货失败：只有已发货订单才能确认';
        LEAVE proc;
    END IF;
    COMMIT;
    SET p_msg = '交易完成，可以评价了';
END proc//

DELIMITER ;
