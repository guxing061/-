-- Stage 2 schema extensions.
-- Baseline schema version is 1. This is the first corrective migration.

-- Coupon claim state and count/date invariants.
ALTER TABLE coupon
    ADD COLUMN status TINYINT NOT NULL DEFAULT 1
        COMMENT '领取状态：0停止领取 1可领取' AFTER remain_count;

ALTER TABLE coupon
    ADD CONSTRAINT chk_coupon_status CHECK (status IN (0, 1)),
    ADD CONSTRAINT chk_coupon_count
        CHECK (total_count >= 0 AND remain_count >= 0 AND remain_count <= total_count),
    ADD CONSTRAINT chk_coupon_time CHECK (end_time > start_time);

-- Refund state, lifecycle timestamps and amount invariants for orders.
ALTER TABLE orders
    ADD COLUMN ship_time DATETIME NULL COMMENT '发货时间' AFTER pay_time,
    ADD COLUMN complete_time DATETIME NULL COMMENT '完成时间' AFTER ship_time,
    ADD COLUMN cancel_time DATETIME NULL COMMENT '取消时间（待支付取消/超时关闭）' AFTER complete_time,
    ADD COLUMN refund_time DATETIME NULL COMMENT '退款时间（已支付未发货退款）' AFTER cancel_time;

ALTER TABLE orders
    MODIFY COLUMN status TINYINT NOT NULL DEFAULT 1
        COMMENT '1待支付 2已支付 3已发货 4已完成 5已取消 6已退款';

ALTER TABLE orders
    ADD CONSTRAINT chk_order_status CHECK (status BETWEEN 1 AND 6),
    ADD CONSTRAINT chk_order_pay_relation
        CHECK (discount <= total_amount AND pay_amount = total_amount - discount),
    ADD CONSTRAINT fk_order_coupon
        FOREIGN KEY (uc_id) REFERENCES user_coupon(uc_id);

-- Keep the product name and SKU description as order-item snapshots.
ALTER TABLE order_item
    ADD COLUMN product_name VARCHAR(100) NULL COMMENT '商品名称（快照）' AFTER sku_id,
    ADD COLUMN spec VARCHAR(50) NULL COMMENT '规格（快照）' AFTER product_name;

UPDATE order_item oi
JOIN sku s ON s.sku_id = oi.sku_id
JOIN product p ON p.product_id = s.product_id
SET oi.product_name = p.product_name,
    oi.spec = s.spec;

ALTER TABLE order_item
    MODIFY COLUMN product_name VARCHAR(100) NOT NULL COMMENT '商品名称（快照）',
    MODIFY COLUMN spec VARCHAR(50) NOT NULL COMMENT '规格（快照）';

-- Review invariants: one review per order and SKU.
ALTER TABLE review
    ADD CONSTRAINT uk_review_order_sku UNIQUE (order_id, sku_id);

-- Stock log order association and referential integrity.
ALTER TABLE stock_log
    ADD KEY idx_log_order (order_id),
    ADD CONSTRAINT fk_log_order FOREIGN KEY (order_id) REFERENCES orders(order_id);

-- Payment method/status/value invariants used by the rewritten procedures.
ALTER TABLE payment
    ADD CONSTRAINT chk_payment_method CHECK (pay_method IN (1, 2, 3)),
    ADD CONSTRAINT chk_payment_status CHECK (status IN (1, 2)),
    ADD CONSTRAINT chk_payment_amount CHECK (amount >= 0);

ALTER TABLE user_coupon
    ADD CONSTRAINT chk_user_coupon_status CHECK (status IN (0, 1, 2));

-- Multiple local-upload images per product. The application enforces at most
-- five images per product, five MB per file, and exactly one primary image.
CREATE TABLE product_image (
    image_id    INT AUTO_INCREMENT COMMENT '图片编号',
    product_id  INT          NOT NULL COMMENT '所属商品',
    image_url   VARCHAR(500) NOT NULL COMMENT '服务器本地相对地址',
    is_primary  TINYINT      NOT NULL DEFAULT 0 COMMENT '是否主图：0否 1是',
    sort_order  INT          NOT NULL DEFAULT 0 COMMENT '显示顺序',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '上传时间',
    PRIMARY KEY (image_id),
    KEY idx_image_product (product_id, sort_order),
    CONSTRAINT chk_image_primary CHECK (is_primary IN (0, 1)),
    CONSTRAINT chk_image_sort CHECK (sort_order >= 0),
    CONSTRAINT fk_image_product FOREIGN KEY (product_id) REFERENCES product(product_id)
        ON DELETE CASCADE
) ENGINE=InnoDB COMMENT='商品图片表';

