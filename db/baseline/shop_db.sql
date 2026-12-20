-- ============================================================
-- 购物系统数据库课程设计（B 进阶版）
-- 环境：MySQL 8.0 及以上
-- 用法：
--   方式一（命令行）：mysql -u root -p < shop_db.sql
--   方式二（图形界面）：Navicat / MySQL Workbench 新建查询，整个文件直接运行
-- 字符集：utf8mb4（支持中文和表情符号）
-- 订单状态：1待支付  2已支付  3已发货  4已完成  5已取消
-- ============================================================

-- ------------------------------------------------------------
-- 一、建库
-- ------------------------------------------------------------
DROP DATABASE IF EXISTS shopping_system;
CREATE DATABASE shopping_system DEFAULT CHARSET utf8mb4 COLLATE utf8mb4_general_ci;
USE shopping_system;

-- ------------------------------------------------------------
-- 二、建表（13 张核心表）
-- ------------------------------------------------------------

-- 1. 用户表（role：0买家 1管理员）
CREATE TABLE `user` (
    user_id    INT AUTO_INCREMENT COMMENT '用户编号',
    username   VARCHAR(50)  NOT NULL UNIQUE COMMENT '用户名',
    password   VARCHAR(64)  NOT NULL COMMENT '密码（SHA2 加密存储）',
    phone      VARCHAR(20)  COMMENT '手机号',
    role       TINYINT      NOT NULL DEFAULT 0 COMMENT '角色：0买家 1管理员',
    reg_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '注册时间',
    PRIMARY KEY (user_id)
) ENGINE=InnoDB COMMENT='用户表';

-- 2. 收货地址表
CREATE TABLE address (
    addr_id    INT AUTO_INCREMENT COMMENT '地址编号',
    user_id    INT          NOT NULL COMMENT '所属用户',
    receiver   VARCHAR(50)  NOT NULL COMMENT '收货人',
    phone      VARCHAR(20)  NOT NULL COMMENT '联系电话',
    detail     VARCHAR(200) NOT NULL COMMENT '详细地址',
    is_default TINYINT      NOT NULL DEFAULT 0 COMMENT '是否默认地址：0否 1是',
    PRIMARY KEY (addr_id),
    KEY idx_addr_user (user_id),
    CONSTRAINT fk_addr_user FOREIGN KEY (user_id) REFERENCES `user`(user_id)
) ENGINE=InnoDB COMMENT='收货地址表';

-- 3. 商品分类表（parent_id 自关联形成两级分类树）
CREATE TABLE category (
    cate_id    INT AUTO_INCREMENT COMMENT '分类编号',
    parent_id  INT          NOT NULL DEFAULT 0 COMMENT '父分类编号，0 表示顶级分类',
    cate_name  VARCHAR(50)  NOT NULL COMMENT '分类名称',
    sort_order INT          NOT NULL DEFAULT 0 COMMENT '显示排序，越小越靠前',
    PRIMARY KEY (cate_id)
) ENGINE=InnoDB COMMENT='商品分类表';

-- 4. 商品表（SPU：只存通用信息）
CREATE TABLE product (
    product_id  INT AUTO_INCREMENT COMMENT '商品编号',
    cate_id     INT          NOT NULL COMMENT '所属分类',
    product_name VARCHAR(100) NOT NULL COMMENT '商品名称',
    brand       VARCHAR(50)  COMMENT '品牌',
    description VARCHAR(500) COMMENT '商品描述',
    status      TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：0下架 1上架',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (product_id),
    KEY idx_prod_cate (cate_id),
    CONSTRAINT fk_prod_cate FOREIGN KEY (cate_id) REFERENCES category(cate_id)
) ENGINE=InnoDB COMMENT='商品表(SPU)';

-- 5. 商品规格表（SKU：价格和库存都挂在规格上）
CREATE TABLE sku (
    sku_id      INT AUTO_INCREMENT COMMENT '规格编号',
    product_id  INT           NOT NULL COMMENT '所属商品',
    spec        VARCHAR(50)   NOT NULL COMMENT '规格说明，如 红色/L码',
    price       DECIMAL(10,2) NOT NULL COMMENT '单价',
    stock       INT           NOT NULL DEFAULT 0 COMMENT '库存数量',
    PRIMARY KEY (sku_id),
    KEY idx_sku_product (product_id),
    CONSTRAINT fk_sku_product FOREIGN KEY (product_id) REFERENCES product(product_id),
    CONSTRAINT chk_sku_price CHECK (price >= 0),
    CONSTRAINT chk_sku_stock CHECK (stock >= 0)
) ENGINE=InnoDB COMMENT='商品规格表(SKU)';

-- 6. 购物车表（同一用户同一规格只保留一条，数量累加）
CREATE TABLE cart_item (
    cart_id    INT AUTO_INCREMENT COMMENT '购物车编号',
    user_id    INT      NOT NULL COMMENT '用户',
    sku_id     INT      NOT NULL COMMENT '商品规格',
    quantity   INT      NOT NULL DEFAULT 1 COMMENT '数量',
    add_time   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '加入时间',
    PRIMARY KEY (cart_id),
    UNIQUE KEY uk_user_sku (user_id, sku_id),
    CONSTRAINT chk_cart_qty CHECK (quantity > 0),
    CONSTRAINT fk_cart_user FOREIGN KEY (user_id) REFERENCES `user`(user_id),
    CONSTRAINT fk_cart_sku  FOREIGN KEY (sku_id)  REFERENCES sku(sku_id)
) ENGINE=InnoDB COMMENT='购物车表';

-- 7. 优惠券模板表（满减券：满 threshold 元减 amount 元）
CREATE TABLE coupon (
    coupon_id    INT AUTO_INCREMENT COMMENT '优惠券编号',
    coupon_name  VARCHAR(100) NOT NULL COMMENT '券名称',
    threshold    DECIMAL(10,2) NOT NULL COMMENT '使用门槛（满多少元）',
    amount       DECIMAL(10,2) NOT NULL COMMENT '抵扣金额',
    total_count  INT NOT NULL COMMENT '发放总量',
    remain_count INT NOT NULL COMMENT '剩余数量',
    start_time   DATETIME NOT NULL COMMENT '生效时间',
    end_time     DATETIME NOT NULL COMMENT '失效时间',
    PRIMARY KEY (coupon_id),
    CONSTRAINT chk_coupon CHECK (amount > 0 AND amount <= threshold)
) ENGINE=InnoDB COMMENT='优惠券模板表';

-- 8. 用户持券表（status：0未使用 1已使用 2已过期）
CREATE TABLE user_coupon (
    uc_id     INT AUTO_INCREMENT COMMENT '持券编号',
    user_id   INT      NOT NULL COMMENT '用户',
    coupon_id INT      NOT NULL COMMENT '优惠券',
    status    TINYINT  NOT NULL DEFAULT 0 COMMENT '0未使用 1已使用 2已过期',
    get_time  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '领取时间',
    PRIMARY KEY (uc_id),
    UNIQUE KEY uk_user_coupon (user_id, coupon_id),
    CONSTRAINT fk_uc_user  FOREIGN KEY (user_id)  REFERENCES `user`(user_id),
    CONSTRAINT fk_uc_coupon FOREIGN KEY (coupon_id) REFERENCES coupon(coupon_id)
) ENGINE=InnoDB COMMENT='用户持券表';

-- 9. 订单主表（收货信息做"快照"：下单后用户改地址不影响历史订单）
CREATE TABLE orders (
    order_id      INT AUTO_INCREMENT COMMENT '订单编号',
    order_no      VARCHAR(32)  NOT NULL UNIQUE COMMENT '订单号，格式 SO+日期+流水',
    user_id       INT          NOT NULL COMMENT '下单用户',
    uc_id         INT          COMMENT '使用的持券编号，NULL 表示未用券',
    receiver_name VARCHAR(50)  NOT NULL COMMENT '收货人（快照）',
    receiver_phone VARCHAR(20) NOT NULL COMMENT '收货电话（快照）',
    receiver_addr VARCHAR(200) NOT NULL COMMENT '收货地址（快照）',
    total_amount  DECIMAL(10,2) NOT NULL COMMENT '商品总金额',
    discount      DECIMAL(10,2) NOT NULL DEFAULT 0 COMMENT '优惠券抵扣金额',
    pay_amount    DECIMAL(10,2) NOT NULL COMMENT '实付金额 = 总金额 - 抵扣',
    status        TINYINT      NOT NULL DEFAULT 1 COMMENT '1待支付 2已支付 3已发货 4已完成 5已取消',
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '下单时间',
    pay_time      DATETIME     COMMENT '支付时间',
    PRIMARY KEY (order_id),
    KEY idx_order_user (user_id),
    KEY idx_order_status (status),
    CONSTRAINT fk_order_user FOREIGN KEY (user_id) REFERENCES `user`(user_id),
    CONSTRAINT chk_order_pay CHECK (pay_amount >= 0 AND discount >= 0)
) ENGINE=InnoDB COMMENT='订单主表';

-- 10. 订单明细表（price 是下单时的价格快照，商家改价不影响历史订单）
CREATE TABLE order_item (
    item_id   INT AUTO_INCREMENT COMMENT '明细编号',
    order_id  INT           NOT NULL COMMENT '所属订单',
    sku_id    INT           NOT NULL COMMENT '商品规格',
    price     DECIMAL(10,2) NOT NULL COMMENT '成交单价（快照）',
    quantity  INT           NOT NULL COMMENT '购买数量',
    subtotal  DECIMAL(10,2) NOT NULL COMMENT '小计 = 单价 × 数量',
    PRIMARY KEY (item_id),
    KEY idx_oi_order (order_id),
    KEY idx_oi_sku (sku_id),
    CONSTRAINT chk_oi_qty CHECK (quantity > 0),
    CONSTRAINT fk_oi_order FOREIGN KEY (order_id) REFERENCES orders(order_id),
    CONSTRAINT fk_oi_sku   FOREIGN KEY (sku_id)  REFERENCES sku(sku_id)
) ENGINE=InnoDB COMMENT='订单明细表';

-- 11. 支付记录表（与订单 1:1）
CREATE TABLE payment (
    pay_id     INT AUTO_INCREMENT COMMENT '支付编号',
    order_id   INT           NOT NULL UNIQUE COMMENT '订单（一单一支付）',
    pay_no     VARCHAR(32)   NOT NULL UNIQUE COMMENT '支付单号',
    pay_method TINYINT       NOT NULL COMMENT '支付方式：1微信 2支付宝 3余额',
    amount     DECIMAL(10,2) NOT NULL COMMENT '支付金额',
    status     TINYINT       NOT NULL DEFAULT 1 COMMENT '1成功 2已退款',
    pay_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '支付时间',
    PRIMARY KEY (pay_id),
    CONSTRAINT fk_pay_order FOREIGN KEY (order_id) REFERENCES orders(order_id)
) ENGINE=InnoDB COMMENT='支付记录表';

-- 12. 商品评价表（只有"已完成"的订单才能评价，用触发器强制）
CREATE TABLE review (
    review_id   INT AUTO_INCREMENT COMMENT '评价编号',
    order_id    INT          NOT NULL COMMENT '来源订单',
    user_id     INT          NOT NULL COMMENT '评价人',
    sku_id      INT          NOT NULL COMMENT '评价的规格',
    rating      TINYINT      NOT NULL COMMENT '评分 1~5 星',
    content     VARCHAR(500) COMMENT '评价内容',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '评价时间',
    PRIMARY KEY (review_id),
    KEY idx_review_sku (sku_id),
    CONSTRAINT chk_rating CHECK (rating BETWEEN 1 AND 5),
    CONSTRAINT fk_review_order FOREIGN KEY (order_id) REFERENCES orders(order_id),
    CONSTRAINT fk_review_user  FOREIGN KEY (user_id)  REFERENCES `user`(user_id),
    CONSTRAINT fk_review_sku   FOREIGN KEY (sku_id)   REFERENCES sku(sku_id)
) ENGINE=InnoDB COMMENT='商品评价表';

-- 13. 库存流水表（sku 库存每次变化都自动留痕，由触发器写入）
CREATE TABLE stock_log (
    log_id       INT AUTO_INCREMENT COMMENT '流水编号',
    sku_id       INT      NOT NULL COMMENT '商品规格',
    change_count INT      NOT NULL COMMENT '变化数量，负数扣减、正数回补',
    change_type  TINYINT  NOT NULL COMMENT '1销售扣减 2回补/补货',
    order_id     INT      COMMENT '关联订单（补货时为空）',
    create_time  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发生时间',
    PRIMARY KEY (log_id),
    KEY idx_log_sku (sku_id),
    CONSTRAINT fk_log_sku FOREIGN KEY (sku_id) REFERENCES sku(sku_id)
) ENGINE=InnoDB COMMENT='库存流水表';

-- ------------------------------------------------------------
-- 三、视图
-- ------------------------------------------------------------

-- 视图1：在售商品一览（商品 + 分类 + 规格 三表连接，前台浏览直接查它）
CREATE OR REPLACE VIEW v_product_on_sale AS
SELECT p.product_id    AS 商品编号,
       p.product_name AS 商品名称,
       c.cate_name    AS 分类,
       p.brand        AS 品牌,
       s.sku_id       AS 规格编号,
       s.spec         AS 规格,
       s.price        AS 单价,
       s.stock        AS 库存
FROM product p
JOIN category c ON p.cate_id = c.cate_id
JOIN sku s       ON p.product_id = s.product_id
WHERE p.status = 1;

-- 视图2：订单全貌（订单 + 用户 + 明细 + 商品，查"我的订单"直接查它）
CREATE OR REPLACE VIEW v_order_full AS
SELECT o.order_no     AS 订单号,
       u.username    AS 买家,
       p.product_name AS 商品名称,
       s.spec        AS 规格,
       oi.price      AS 成交单价,
       oi.quantity   AS 数量,
       oi.subtotal   AS 小计,
       o.pay_amount  AS 实付金额,
       CASE o.status WHEN 1 THEN '待支付' WHEN 2 THEN '已支付'
                     WHEN 3 THEN '已发货' WHEN 4 THEN '已完成'
                     ELSE '已取消' END AS 订单状态,
       o.create_time AS 下单时间
FROM orders o
JOIN `user` u     ON o.user_id = u.user_id
JOIN order_item oi ON o.order_id = oi.order_id
JOIN sku s        ON oi.sku_id = s.sku_id
JOIN product p    ON s.product_id = p.product_id;

-- ------------------------------------------------------------
-- 四、触发器
-- ------------------------------------------------------------
DELIMITER $$

-- 触发器1：sku 库存一旦变化，自动写入库存流水表（追溯每一笔库存变动）
CREATE TRIGGER trg_sku_stock_log
AFTER UPDATE ON sku
FOR EACH ROW
BEGIN
    IF NEW.stock <> OLD.stock THEN
        INSERT INTO stock_log (sku_id, change_count, change_type, order_id)
        VALUES (NEW.sku_id, NEW.stock - OLD.stock,
                IF(NEW.stock < OLD.stock, 1, 2), NULL);
    END IF;
END$$

-- 触发器2：评价前的强制校验——只有"已完成"订单、且订单里真的买过这个商品，才允许评价
CREATE TRIGGER trg_review_check
BEFORE INSERT ON review
FOR EACH ROW
BEGIN
    DECLARE v_status TINYINT;
    SELECT status INTO v_status FROM orders
    WHERE order_id = NEW.order_id AND user_id = NEW.user_id;
    IF v_status IS NULL OR v_status <> 4 THEN
        SIGNAL SQLSTATE '45000'
        SET MESSAGE_TEXT = '评价失败：只有已完成的订单才能评价';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM order_item
                   WHERE order_id = NEW.order_id AND sku_id = NEW.sku_id) THEN
        SIGNAL SQLSTATE '45000'
        SET MESSAGE_TEXT = '评价失败：该订单中没有购买过此商品';
    END IF;
END$$

-- ------------------------------------------------------------
-- 五、存储过程
-- ------------------------------------------------------------

-- 过程1：下单（核心演示：一个事务完成 校验→扣库存→写订单→核销优惠券，防超卖）
-- 参数：p_items 为 JSON 数组，如 '[{"sku_id":1,"quantity":2},{"sku_id":3,"quantity":1}]'
--       p_uc_id 使用的持券编号，传 0 表示不用券
-- 说明：过程体加 sp 标签，任何校验不通过都用 LEAVE sp 立即结束，保证"失败必回滚、不会误下单"
CREATE PROCEDURE sp_place_order(
    IN  p_user_id INT,
    IN  p_addr_id INT,
    IN  p_items   JSON,
    IN  p_uc_id   INT,
    OUT p_order_no VARCHAR(32),
    OUT p_msg     VARCHAR(100)
)
sp: BEGIN
    DECLARE i INT DEFAULT 0;
    DECLARE n INT;
    DECLARE v_sku INT;
    DECLARE v_qty INT;
    DECLARE v_total DECIMAL(10,2);
    DECLARE v_discount DECIMAL(10,2) DEFAULT 0;
    DECLARE v_err VARCHAR(200);
    DECLARE v_short INT DEFAULT 0;
    DECLARE v_order_id INT;
    DECLARE v_name VARCHAR(50);
    DECLARE v_phone VARCHAR(20);
    DECLARE v_detail VARCHAR(200);

    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        GET DIAGNOSTICS CONDITION 1 v_err = MESSAGE_TEXT;
        ROLLBACK;
        SET p_order_no = NULL;
        SET p_msg = CONCAT('下单失败：数据库异常（', v_err, '），已回滚');
        DROP TEMPORARY TABLE IF EXISTS tmp_items;
    END;

    -- 0) 把 JSON 明细展开到临时表，方便集合运算
    DROP TEMPORARY TABLE IF EXISTS tmp_items;
    CREATE TEMPORARY TABLE tmp_items (sku_id INT, quantity INT, price DECIMAL(10,2));
    SET n = JSON_LENGTH(p_items);
    WHILE i < n DO
        SET v_sku = CAST(JSON_EXTRACT(p_items, CONCAT('$[', i, '].sku_id')) AS UNSIGNED);
        SET v_qty = CAST(JSON_EXTRACT(p_items, CONCAT('$[', i, '].quantity')) AS UNSIGNED);
        IF v_sku IS NULL OR v_qty IS NULL OR v_qty <= 0 THEN
            SET p_order_no = NULL;
            SET p_msg = '下单失败：商品明细格式不正确';
            DROP TEMPORARY TABLE IF EXISTS tmp_items;
            LEAVE sp;
        END IF;
        INSERT INTO tmp_items (sku_id, quantity) VALUES (v_sku, v_qty);
        SET i = i + 1;
    END WHILE;

    -- 1) 预检查：记录单价快照 + 商品是否存在 + 是否缺货
    UPDATE tmp_items t JOIN sku s ON s.sku_id = t.sku_id
    SET t.price = s.price;
    SELECT SUM(t.price * t.quantity) INTO v_total FROM tmp_items t;
    IF v_total IS NULL THEN
        SET p_order_no = NULL;
        SET p_msg = '下单失败：商品不存在或明细为空';
        DROP TEMPORARY TABLE IF EXISTS tmp_items;
        LEAVE sp;
    END IF;
    SELECT COUNT(*) INTO v_short
    FROM tmp_items t JOIN sku s ON s.sku_id = t.sku_id
    WHERE s.stock < t.quantity;
    IF v_short > 0 THEN
        SET p_order_no = NULL;
        SET p_msg = CONCAT('下单失败：有 ', v_short, ' 件商品库存不足');
        DROP TEMPORARY TABLE IF EXISTS tmp_items;
        LEAVE sp;
    END IF;

    -- 2) 优惠券校验：必须是本人的券、未使用、在有效期、满足门槛
    --    注意：先 SET v_discount = NULL 再查，防止"查不到行时变量残留旧值"的 MySQL 特性
    IF p_uc_id > 0 THEN
        SET v_discount = NULL;
        SELECT c.amount INTO v_discount
        FROM user_coupon uc JOIN coupon c ON uc.coupon_id = c.coupon_id
        WHERE uc.uc_id = p_uc_id AND uc.user_id = p_user_id AND uc.status = 0
          AND NOW() BETWEEN c.start_time AND c.end_time
          AND c.remain_count > 0 AND c.threshold <= v_total;
        IF v_discount IS NULL THEN
            SET p_order_no = NULL;
            SET p_msg = '下单失败：优惠券不可用（已用/过期/不满足门槛）';
            DROP TEMPORARY TABLE IF EXISTS tmp_items;
            LEAVE sp;
        END IF;
    END IF;

    -- 3) 取收货地址快照
    SELECT receiver, phone, detail INTO v_name, v_phone, v_detail
    FROM address WHERE addr_id = p_addr_id AND user_id = p_user_id;
    IF v_name IS NULL THEN
        SET p_order_no = NULL;
        SET p_msg = '下单失败：收货地址不存在';
        DROP TEMPORARY TABLE IF EXISTS tmp_items;
        LEAVE sp;
    END IF;

    -- 4) 正式下单：一个事务完成 扣库存 + 写订单 + 写明细 + 核销券
    START TRANSACTION;
    UPDATE sku s JOIN tmp_items t ON s.sku_id = t.sku_id
    SET s.stock = s.stock - t.quantity
    WHERE s.stock >= t.quantity;                       -- 条件更新，双保险防超卖
    IF ROW_COUNT() < (SELECT COUNT(*) FROM tmp_items) THEN
        ROLLBACK;
        SET p_order_no = NULL;
        SET p_msg = '下单失败：并发下单导致库存不足';
        DROP TEMPORARY TABLE IF EXISTS tmp_items;
        LEAVE sp;
    END IF;

    INSERT INTO orders (order_no, user_id, uc_id, receiver_name, receiver_phone,
                        receiver_addr, total_amount, discount, pay_amount, status)
    VALUES ('TMP', p_user_id, IF(p_uc_id > 0, p_uc_id, NULL),
            v_name, v_phone, v_detail, v_total, IFNULL(v_discount, 0),
            v_total - IFNULL(v_discount, 0), 1);
    SET v_order_id = LAST_INSERT_ID();
    SET p_order_no = CONCAT('SO', DATE_FORMAT(NOW(), '%Y%m%d'), LPAD(v_order_id, 6, '0'));
    UPDATE orders SET order_no = p_order_no WHERE order_id = v_order_id;

    INSERT INTO order_item (order_id, sku_id, price, quantity, subtotal)
    SELECT v_order_id, sku_id, price, quantity, price * quantity FROM tmp_items;

    -- 让触发器记下的扣减流水关联到本订单（方便追溯）
    UPDATE stock_log sl JOIN tmp_items t ON sl.sku_id = t.sku_id
    SET sl.order_id = v_order_id
    WHERE sl.order_id IS NULL;

    IF p_uc_id > 0 THEN
        UPDATE user_coupon SET status = 1 WHERE uc_id = p_uc_id;
    END IF;
    COMMIT;

    SET p_msg = CONCAT('下单成功，应付 ', v_total - IFNULL(v_discount, 0), ' 元');
    DROP TEMPORARY TABLE IF EXISTS tmp_items;
END$$

-- 过程2：支付（模拟支付成功：写支付记录 + 订单变为已支付）
CREATE PROCEDURE sp_pay_order(
    IN p_order_id INT,
    IN p_method   TINYINT,   -- 1微信 2支付宝 3余额
    OUT p_msg     VARCHAR(100)
)
BEGIN
    DECLARE v_status TINYINT;
    DECLARE v_amount DECIMAL(10,2);
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        SET p_msg = '支付失败：数据库异常';
    END;
    SELECT status, pay_amount INTO v_status, v_amount
    FROM orders WHERE order_id = p_order_id;
    IF v_status IS NULL THEN
        SET p_msg = '支付失败：订单不存在';
    ELSEIF v_status <> 1 THEN
        SET p_msg = '支付失败：当前订单状态不可支付';
    ELSE
        INSERT INTO payment (order_id, pay_no, pay_method, amount, status)
        VALUES (p_order_id,
                CONCAT('PAY', DATE_FORMAT(NOW(), '%Y%m%d%H%i%s'), LPAD(p_order_id, 5, '0')),
                p_method, v_amount, 1);
        UPDATE orders SET status = 2, pay_time = NOW() WHERE order_id = p_order_id;
        SET p_msg = CONCAT('支付成功，金额 ', v_amount, ' 元');
    END IF;
END$$

-- 过程3：取消订单（仅待支付可取消，库存自动回补，触发器自动记流水）
CREATE PROCEDURE sp_cancel_order(
    IN p_order_id INT,
    OUT p_msg     VARCHAR(100)
)
BEGIN
    DECLARE v_status TINYINT;
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        SET p_msg = '取消失败：数据库异常';
    END;
    SELECT status INTO v_status FROM orders WHERE order_id = p_order_id;
    IF v_status IS NULL THEN
        SET p_msg = '取消失败：订单不存在';
    ELSEIF v_status <> 1 THEN
        SET p_msg = '取消失败：只有待支付订单才能取消';
    ELSE
        START TRANSACTION;
        UPDATE sku s JOIN order_item oi ON s.sku_id = oi.sku_id
        SET s.stock = s.stock + oi.quantity
        WHERE oi.order_id = p_order_id;               -- 回补库存，触发器自动写流水
        UPDATE orders SET status = 5 WHERE order_id = p_order_id;
        COMMIT;
        SET p_msg = '订单已取消，库存已回补';
    END IF;
END$$

-- 过程4：发货（已支付 → 已发货）
CREATE PROCEDURE sp_ship_order(IN p_order_id INT, OUT p_msg VARCHAR(100))
BEGIN
    UPDATE orders SET status = 3
    WHERE order_id = p_order_id AND status = 2;
    IF ROW_COUNT() = 0 THEN
        SET p_msg = '发货失败：只有已支付订单才能发货';
    ELSE
        SET p_msg = '发货成功';
    END IF;
END$$

-- 过程5：确认收货（已发货 → 已完成，之后才能评价）
CREATE PROCEDURE sp_confirm_order(IN p_order_id INT, OUT p_msg VARCHAR(100))
BEGIN
    UPDATE orders SET status = 4
    WHERE order_id = p_order_id AND status = 3;
    IF ROW_COUNT() = 0 THEN
        SET p_msg = '确认收货失败：只有已发货订单才能确认';
    ELSE
        SET p_msg = '交易完成，可以评价了';
    END IF;
END$$

DELIMITER ;

-- ------------------------------------------------------------
-- 六、测试数据
-- ------------------------------------------------------------
USE shopping_system;

-- 用户（密码统一是 123456 的 SHA2 值）
INSERT INTO `user` (username, password, phone, role) VALUES
('zhangsan', SHA2('123456', 256), '13800000001', 0),
('lisi',     SHA2('123456', 256), '13800000002', 0),
('admin',    SHA2('123456', 256), '13800000000', 1);

-- 收货地址
INSERT INTO address (user_id, receiver, phone, detail, is_default) VALUES
(1, '张三', '13800000001', '江西省上饶市鄱阳县 XX 路 1 号', 1),
(1, '张三', '13800000001', '江西省上饶市信州区 YY 小区 5 栋', 0),
(2, '李四', '13800000002', '南昌市红谷滩区 ZZ 大厦 12 楼', 1);

-- 商品分类（3 个顶级 + 3 个二级）
INSERT INTO category (cate_id, parent_id, cate_name, sort_order) VALUES
(1, 0, '手机数码', 1),
(2, 0, '服饰', 2),
(3, 0, '食品', 3),
(4, 1, '手机', 1),
(5, 1, '耳机', 2),
(6, 2, 'T恤', 1);

-- 商品（SPU）
INSERT INTO product (product_id, cate_id, product_name, brand, description, status) VALUES
(1, 4, '旗舰手机 Pro', '星河', '6.7 英寸屏，256GB 存储', 1),
(2, 4, '青春手机 Lite', '星河', '轻薄机身，128GB 存储', 1),
(3, 5, '无线降噪耳机', '声科', '主动降噪，续航 30 小时', 1),
(4, 6, '纯棉短袖 T 恤', '简衣', '新疆棉，宽松版型', 1),
(5, 6, '印花短袖 T 恤', '简衣', '卡通印花，尺码齐全', 1),
(6, 3, '坚果大礼包', '山货铺', '混合坚果 8 袋装', 1),
(7, 3, '辣味薯片', '脆脆', '香辣味 135g', 1);

-- 商品规格（SKU）：注意 sku_id=14 库存只有 2，用来演示"库存不足回滚"
INSERT INTO sku (product_id, spec, price, stock) VALUES
(1, '黑色/256GB', 5999.00, 50),
(1, '白色/256GB', 5999.00, 30),
(2, '蓝色/128GB', 2999.00, 80),
(3, '白色',      899.00, 100),
(4, '黑色/L',    79.00, 200),
(4, '黑色/XL',   79.00, 150),
(4, '白色/L',    79.00, 0),
(5, '印花/M',    59.00, 120),
(6, '8 袋装',    49.90, 300),
(7, '香辣味',     9.90, 500),
(7, '原味',       9.90, 2);

-- 优惠券（注意券 3 已过期，用来演示过期券不可用）
INSERT INTO coupon (coupon_id, coupon_name, threshold, amount, total_count, remain_count, start_time, end_time) VALUES
(1, '满 1000 减 150', 1000.00, 150.00, 100, 98, '2026-12-01 00:00:00', '2026-12-31 23:59:59'),
(2, '满 100 减 20',    100.00,  20.00, 200, 195, '2026-12-01 00:00:00', '2026-12-31 23:59:59'),
(3, '满 50 减 5',       50.00,   5.00,  50,  50, '2026-10-01 00:00:00', '2026-10-31 23:59:59');

-- 用户持券
INSERT INTO user_coupon (uc_id, user_id, coupon_id, status) VALUES
(1, 1, 1, 0),
(2, 1, 2, 0),
(3, 1, 3, 0),
(4, 2, 2, 0);

-- 历史订单（模拟往期数据，让报表类查询有结果可看）
INSERT INTO orders (order_id, order_no, user_id, uc_id, receiver_name, receiver_phone,
                    receiver_addr, total_amount, discount, pay_amount, status, create_time, pay_time) VALUES
(1, 'SO20261205000001', 1, 2, '张三', '13800000001', '江西省上饶市鄱阳县 XX 路 1 号', 6998.00, 20.00, 6978.00, 4, '2026-12-05 10:00:00', '2026-12-05 10:02:00'),
(2, 'SO20261208000002', 1, NULL, '张三', '13800000001', '江西省上饶市鄱阳县 XX 路 1 号', 158.00, 0.00, 158.00, 4, '2026-12-08 14:00:00', '2026-12-08 14:01:00'),
(3, 'SO20261209000003', 2, 4, '李四', '13800000002', '南昌市红谷滩区 ZZ 大厦 12 楼', 2999.00, 20.00, 2979.00, 3, '2026-12-09 09:00:00', '2026-12-09 09:05:00'),
(4, 'SO20261210000004', 2, NULL, '李四', '13800000002', '南昌市红谷滩区 ZZ 大厦 12 楼', 59.90, 0.00, 59.90, 2, '2026-12-10 20:00:00', '2026-12-10 20:01:00'),
(5, 'SO20261211000005', 1, NULL, '张三', '13800000001', '江西省上饶市鄱阳县 XX 路 1 号', 9.90, 0.00, 9.90, 5, '2026-12-11 08:00:00', NULL),
(6, 'SO20261212000006', 2, NULL, '李四', '13800000002', '南昌市红谷滩区 ZZ 大厦 12 楼', 5999.00, 0.00, 5999.00, 4, '2026-12-12 11:00:00', '2026-12-12 11:03:00');

INSERT INTO order_item (order_id, sku_id, price, quantity, subtotal) VALUES
(1, 1, 5999.00, 1, 5999.00), (1, 4, 899.00, 1, 899.00), (1, 6, 100.00, 1, 100.00),
(2, 5, 79.00, 2, 158.00),
(3, 3, 2999.00, 1, 2999.00),
(4, 9, 49.90, 1, 49.90), (4, 10, 9.90, 1, 9.90),
(5, 11, 9.90, 1, 9.90),
(6, 2, 5999.00, 1, 5999.00);

INSERT INTO payment (order_id, pay_no, pay_method, amount, status, pay_time) VALUES
(1, 'PAY2026120510000010001', 1, 6978.00, 1, '2026-12-05 10:02:00'),
(2, 'PAY2026120814010020002', 2, 158.00, 1, '2026-12-08 14:01:00'),
(3, 'PAY2026120909050030003', 1, 2979.00, 1, '2026-12-09 09:05:00'),
(4, 'PAY2026121020010040004', 3, 59.90, 1, '2026-12-10 20:01:00'),
(6, 'PAY2026121211030060006', 1, 5999.00, 1, '2026-12-12 11:03:00');

-- 历史订单的评价（订单 1、2、6 已完成，可以评价）
INSERT INTO review (order_id, user_id, sku_id, rating, content) VALUES
(1, 1, 1, 5, '手机很流畅，降噪耳机也给力'),
(2, 1, 5, 4, 'T 恤穿着舒服，黑色百搭'),
(6, 2, 2, 5, '给家人买的，白色很漂亮');

-- 补两条历史库存流水，让流水表不为空
INSERT INTO stock_log (sku_id, change_count, change_type, order_id, create_time) VALUES
(1, -1, 1, 1, '2026-12-05 10:02:00'),
(3, -1, 1, 3, '2026-12-09 09:05:00');

-- 购物车（模拟用户已加购）
INSERT INTO cart_item (user_id, sku_id, quantity) VALUES
(1, 10, 3),
(1, 6, 1),
(2, 9, 2);

-- ============================================================
-- 七、功能演示脚本（导入后按顺序执行，可直接截图写进报告）
-- ============================================================

-- 功能 1：浏览商品（查视图）
-- SELECT * FROM v_product_on_sale WHERE 分类 = '手机';
-- SELECT * FROM v_product_on_sale WHERE 单价 < 100 ORDER BY 单价;

-- 功能 2：加入购物车（同一规格重复加购会报唯一键冲突，应改为更新数量）
-- INSERT INTO cart_item (user_id, sku_id, quantity) VALUES (2, 10, 1);
-- UPDATE cart_item SET quantity = quantity + 1 WHERE user_id = 1 AND sku_id = 10;

-- 功能 3：下单（张三买 1 部黑色手机 + 1 副耳机，用满 1000 减 150 券，持券编号 1）
-- CALL sp_place_order(1, 1, '[{"sku_id":1,"quantity":1},{"sku_id":4,"quantity":1}]', 1, @no, @msg);
-- SELECT @no AS 订单号, @msg AS 结果;
-- SELECT * FROM v_order_full WHERE 订单号 = @no;      -- 查看订单全貌
-- SELECT * FROM stock_log ORDER BY log_id DESC;       -- 触发器自动记了 2 条扣减流水

-- 功能 4：库存不足自动回滚（买 10 包原味薯片，库存只有 2）
-- CALL sp_place_order(1, 1, '[{"sku_id":11,"quantity":10}]', 0, @no, @msg);
-- SELECT @no, @msg;   -- 提示库存不足；orders / sku / stock_log 均无变化

-- 功能 5：过期券不可用（券 3 已过期，持券编号 3）
-- CALL sp_place_order(1, 1, '[{"sku_id":10,"quantity":10}]', 3, @no, @msg);
-- SELECT @no, @msg;

-- 功能 6：支付 → 发货 → 确认收货（完整状态流转，订单号换成功能 3 生成的）
-- CALL sp_pay_order(@order_id, 1, @msg);      SELECT @msg;
-- CALL sp_ship_order(@order_id, @msg);        SELECT @msg;
-- CALL sp_confirm_order(@order_id, @msg);     SELECT @msg;

-- 功能 7：取消订单（库存自动回补 + 触发器写回补流水）
-- CALL sp_cancel_order(@order_id, @msg);  SELECT @msg;
-- SELECT * FROM stock_log ORDER BY log_id DESC;

-- 功能 8：评价控制（演示触发器拦截）
-- INSERT INTO review (order_id, user_id, sku_id, rating, content)
-- VALUES (3, 2, 3, 5, '想评价');   -- 订单 3 是"已发货"，报错：只有已完成的订单才能评价
-- INSERT INTO review (order_id, user_id, sku_id, rating, content)
-- VALUES (2, 1, 5, 5, '很好');     -- 订单 2 已完成且买过 sku 5，评价成功

-- 功能 9：热销商品 Top10（多表连接 + 分组 + 窗口函数排名）
-- SELECT p.product_name AS 商品, SUM(oi.quantity) AS 销量,
--        SUM(oi.subtotal) AS 销售额,
--        RANK() OVER (ORDER BY SUM(oi.quantity) DESC) AS 排名
-- FROM order_item oi
-- JOIN sku s     ON oi.sku_id = s.sku_id
-- JOIN product p ON s.product_id = p.product_id
-- JOIN orders o  ON oi.order_id = o.order_id
-- WHERE o.status IN (2, 3, 4)
-- GROUP BY p.product_id, p.product_name
-- ORDER BY 销量 DESC LIMIT 10;

-- 功能 10：用户复购率
-- SELECT COUNT(*) AS 客户总数,
--        SUM(CASE WHEN cnt > 1 THEN 1 ELSE 0 END) AS 复购客户数,
--        CONCAT(ROUND(SUM(CASE WHEN cnt > 1 THEN 1 ELSE 0 END) * 100.0 / COUNT(*), 1), '%') AS 复购率
-- FROM (SELECT user_id, COUNT(*) AS cnt FROM orders
--       WHERE status IN (2, 3, 4) GROUP BY user_id) t;

-- 功能 11：月度销售报表（分组统计 + 累计窗口）
-- SELECT m.月份, m.当日销售额,
--        SUM(m.当日销售额) OVER (ORDER BY m.月份) AS 累计销售额
-- FROM (SELECT DATE_FORMAT(pay_time, '%Y-%m-%d') AS 月份,
--              SUM(amount) AS 当日销售额
--       FROM payment WHERE status = 1
--       GROUP BY DATE_FORMAT(pay_time, '%Y-%m-%d')) m;

-- 功能 12：索引效果对比（EXPLAIN 前后对比，写进报告很加分）
-- EXPLAIN SELECT * FROM orders WHERE user_id = 1;      -- 走 idx_order_user 索引
-- EXPLAIN SELECT * FROM orders WHERE status = 1;       -- 全表扫描，可作为优化讨论
