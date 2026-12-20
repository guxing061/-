# 数据库设计说明

- 数据库：MySQL 8.0.45
- 数据库名：`shopping_system`
- 字符集/排序规则：`utf8mb4` / `utf8mb4_general_ci`
- 时区：`+08:00`
- 当前 Flyway 版本：`9`
- 当前结构：14 张业务表、2 个视图、2 个触发器、8 个存储过程

本说明对应最终 V9 数据库；原始建表脚本见 [shop_db.sql](../db/baseline/shop_db.sql)，增量变更见 [db/migrations](../db/migrations)。

## 1. 设计目标

- 以“用户—商品—购物车—订单—支付—评价”为主线，支撑课程设计要求的完整交易闭环。
- 交易关键逻辑放在数据库存储过程中：下单、支付、取消/退款、超时关闭、发货、确认收货、领券和优惠券过期。
- 订单保存收货信息、商品名称、规格、成交价的快照，避免后续商品或地址修改影响历史订单。
- 用外键、唯一键、检查约束和行锁保证金额、数量、库存、优惠券和重复操作的一致性。
- 后端只使用最小权限应用账号 `shop_app`，不持有 DDL 权限；数据库迁移由 Flyway CLI 执行。
- 应用层负责权限、资源归属、参数校验、上传文件、支付时限配置和后台业务规则。

## 2. 实体关系

```mermaid
erDiagram
    USER ||--o{ ADDRESS : owns
    USER ||--o{ CART_ITEM : has
    USER ||--o{ USER_COUPON : holds
    USER ||--o{ ORDERS : places
    USER ||--o{ REVIEW : writes
    CATEGORY ||--o{ CATEGORY : parent_of
    CATEGORY ||--o{ PRODUCT : contains
    PRODUCT ||--o{ SKU : has
    PRODUCT ||--o{ PRODUCT_IMAGE : has
    SKU ||--o{ CART_ITEM : selected_as
    COUPON ||--o{ USER_COUPON : issued_as
    USER_COUPON ||--o{ ORDERS : applied_to
    SKU ||--o{ ORDER_ITEM : sold_as
    ORDERS ||--|{ ORDER_ITEM : contains
    ORDERS ||--o| PAYMENT : paid_by
    ORDERS ||--o{ REVIEW : receives
    ORDERS ||--o{ STOCK_LOG : associated_with
    SKU ||--o{ REVIEW : reviewed_as
    SKU ||--o{ STOCK_LOG : tracks
```

说明：

- `category` 使用 `parent_id` 自关联，`parent_id = 0` 表示顶级分类。数据库没有自引用外键，分类层级、最多两级以及“商品只能挂在二级分类下”由后端业务层校验。
- `orders.uc_id` 可空，指向实际使用的 `user_coupon`；一个持券编号只会被一个下单过程核销，应用层也保证一单最多一张券。
- `stock_log.order_id` 可空：补货流水通常为空，销售扣减、取消、退款、超时回补产生的流水由存储过程关联到订单。

## 3. 数据表

### 3.1 用户与地址

| 表 | 主键与关键字段 | 说明 |
|---|---|---|
| `user` | `user_id` 主键；`username` 唯一；`password`、`phone`、`role`、`reg_time` | `role=0` 买家，`role=1` 管理员。原始演示密码为 SHA2-256，登录成功后由后端升级为 BCrypt（60 字符，字段容量 64）。 |
| `address` | `addr_id` 主键；`user_id` 外键；`receiver`、`phone`、`detail`、`is_default` | 收货地址属于用户。至少保留一个默认地址、删除默认地址后的回退、默认地址唯一性由后端事务维护。 |

### 3.2 分类与商品

| 表 | 主键与关键字段 | 说明 |
|---|---|---|
| `category` | `cate_id` 主键；`parent_id`、`cate_name`、`sort_order` | 两级分类树，顶级 `parent_id=0`。V9 在“食品”下新增二级分类“零食”。 |
| `product` | `product_id` 主键；`cate_id` 外键；`product_name`、`brand`、`description`、`status`、`create_time` | SPU 通用信息；`status=0` 下架、`1` 上架。商品只能归属二级分类。 |
| `sku` | `sku_id` 主键；`product_id` 外键；`spec`、`price`、`stock` | SKU 保存规格、价格和库存；`price >= 0`、`stock >= 0` 检查；每次库存变化由触发器写入 `stock_log`。 |
| `product_image` | `image_id` 主键；`product_id` 外键（`ON DELETE CASCADE`）；`image_url`、`is_primary`、`sort_order`、`create_time` | V2 新增。图片文件保存于项目 `uploads/`，数据库只存 `/uploads/...` 相对地址；每商品最多 5 张、单张不超过 5 MB、只允许 JPG/JPEG/PNG/WebP 由后端校验。 |

### 3.3 购物车、优惠券与订单

| 表 | 主键与关键字段 | 说明 |
|---|---|---|
| `cart_item` | `cart_id` 主键；`user_id`、`sku_id` 外键；`quantity`、`add_time`；唯一键 `(user_id, sku_id)` | 同一用户同一 SKU 只保留一条记录，数量累加；`quantity > 0`。 |
| `coupon` | `coupon_id` 主键；`coupon_name`、`threshold`、`amount`、`total_count`、`remain_count`、`status`、`start_time`、`end_time` | 满减券模板；`status` 为 V2 新增，`0` 停止领取、`1` 可领取；数量和金额、有效期由检查约束保证。 |
| `user_coupon` | `uc_id` 主键；`user_id`、`coupon_id` 外键；`status`、`get_time`；唯一键 `(user_id, coupon_id)` | 用户持券；`status`：0 未使用、1 已使用、2 已过期。每人每券限领一张；是否过期同时按 `end_time` 计算。 |
| `orders` | `order_id` 主键；`order_no` 唯一；`user_id`、`uc_id` 外键；收货信息快照；`total_amount`、`discount`、`pay_amount`；`status`；一组生命周期时间 | 状态：1 待支付、2 已支付、3 已发货、4 已完成、5 已取消、6 已退款。`discount <= total_amount` 且 `pay_amount = total_amount - discount`。 |
| `order_item` | `item_id` 主键；`order_id`、`sku_id` 外键；`product_name`、`spec` 快照；`price`、`quantity`、`subtotal` | 下单时保存商品名和规格快照；`price` 为成交价，`subtotal = price × quantity`；`quantity > 0`。 |
| `payment` | `pay_id` 主键；`order_id` 唯一外键；`pay_no` 唯一；`pay_method`、`amount`、`status`、`pay_time` | 一单一支付；支付方式 1 微信、2 支付宝、3 余额（均模拟）；状态 1 成功、2 已退款；金额不小于 0。 |

`orders` 的时间字段：

- `create_time`：下单时间。
- `pay_time`：支付时间。
- `ship_time`：发货时间。
- `complete_time`：完成时间。
- `cancel_time`：待支付取消或超时关闭时间。
- `refund_time`：已支付未发货订单的模拟退款时间。
- `pay_time`、`ship_time`、`complete_time`、`cancel_time`、`refund_time` 以及状态 6 均为 V2 新增；`uc_id` 外键为 V2 新增。

### 3.4 评价与库存流水

| 表 | 主键与关键字段 | 说明 |
|---|---|---|
| `review` | `review_id` 主键；`order_id`、`user_id`、`sku_id` 外键；`rating`、`content`、`create_time`；唯一键 `(order_id, sku_id)` | `rating` 为 1~5；V2 增加唯一键防止重复评价；触发器校验订单归属、已完成状态和购买关系。评价提交后后端不提供修改、删除或审核接口。 |
| `stock_log` | `log_id` 主键；`sku_id`、`order_id` 外键；`change_count`、`change_type`、`create_time` | 每次 SKU 库存变化自动留痕。`change_count` 负数表示扣减、正数回补；`change_type`：1 销售扣减、2 回补/补货。补货流水的 `order_id` 通常为空。 |

## 4. 视图

| 视图 | 定义来源 | 字段与用途 |
|---|---|---|
| `v_product_on_sale` | 原始基线 | 连接 `product`、`category`、`sku`，只返回 `product.status=1` 的商品规格；用于了解在售商品规格的宽表视图。 |
| `v_order_full` | V3 重建 | 读取 `order_item` 中的商品名称和规格快照，展示订单号、买家、商品、规格、成交价、数量、小计、实付金额、订单状态（含已退款）和下单时间；商品改价或改名不会改变历史订单展示。 |

## 5. 触发器

| 触发器 | 触发时机 | 作用 |
|---|---|---|
| `trg_sku_stock_log` | `AFTER UPDATE ON sku` | 当 `stock` 发生变化时写入 `stock_log`，记录变化数量与类型；普通手工补货不会自动关联订单。 |
| `trg_review_check` | `BEFORE INSERT ON review` | V3 重建；校验订单属于评价人、订单状态为已完成、订单明细确实包含该 SKU、该订单该 SKU 尚未评价；`uk_review_order_sku` 作为并发插入的最后防线。 |

## 6. 存储过程与状态机

当前 8 个存储过程：

| 存储过程 | 输入与输出 | 职责 |
|---|---|---|
| `sp_place_order` | `p_user_id`、`p_addr_id`、`p_items JSON`、`p_uc_id`；输出 `p_order_no`、`p_msg` | 事务内校验地址、商品状态、SKU、库存和优惠券；合并重复 SKU；扣库存；写入订单、明细、支付前状态和库存流水。 |
| `sp_pay_order` | `p_order_id`、`p_user_id`、`p_method`；输出 `p_msg` | 校验归属、状态和支付方式，创建支付记录；防止重复支付。 |
| `sp_cancel_order` | `p_order_id`、`p_user_id`；输出 `p_msg` | 待支付订单取消；已支付未发货订单退款（支付记录改为已退款、订单状态 6）；返还库存和有效优惠券。 |
| `sp_expire_unpaid_order` | `p_order_id`；输出 `p_msg` | 系统关闭待支付订单，状态 5，返还库存和有效优惠券；不校验买家，供定时任务调用。 |
| `sp_ship_order` | `p_order_id`；输出 `p_msg` | 已支付订单发货，状态 2→3；管理员权限由后端校验。 |
| `sp_confirm_order` | `p_order_id`、`p_user_id`；输出 `p_msg` | 买家确认收货，状态 3→4，校验订单归属。 |
| `sp_claim_coupon` | `p_user_id`、`p_coupon_id`；输出 `p_uc_id`、`p_msg` | 校验领取状态、有效期、剩余数量和是否已领取；扣减 `remain_count` 并创建持券记录。 |
| `sp_expire_user_coupons` | 输出 `p_expired` | 把已过期且未使用的持券标记为已过期。 |

订单状态机：

```text
1 待支付 ──支付──> 2 已支付 ──发货──> 3 已发货 ──确认收货──> 4 已完成
    │                 │
    │取消/超时        │买家自助退款（未发货）
    v                 v
5 已取消          6 已退款
```

其他状态取值：

- 优惠券模板：0 停止领取、1 可领取。
- 用户持券：0 未使用、1 已使用、2 已过期。
- 支付：1 成功、2 已退款。
- 商品：0 下架、1 上架。

## 7. 事务、锁和一致性

- 下单在单个事务内锁定地址、SKU 和商品状态，按当前价格重新计算并校验库存；重复 SKU 先聚合。库存扣减、订单写入、订单明细写入、优惠券核销和库存流水写入一起提交或回滚。
- 支付、取消/退款、发货、确认收货使用订单行锁和带状态条件的更新；并发支付、重复退款、支付与取消竞争、发货与退款竞争时最多一个动作成功。
- 库存流水在事务中按本订单产生的变动关联到订单，不依赖“同 SKU 且 order_id 为空”的模糊匹配，因此普通补货流水不会被误认领。
- 取消、退款、超时关闭会按订单恢复库存；未过期的优惠券恢复为未使用，已过期则标记为过期。优惠券“剩余数量”在领券时扣减，下单用券不再检查 `remain_count`，避免发完后老用户无法使用已领券。
- 评价先由触发器校验业务条件，再由唯一键 `(order_id, sku_id)` 防止并发重复提交。
- 分类最多两级、商品只能位于二级分类、分类有子分类/商品时不能删除、有订单或库存流水的商品只能下架、每个商品最多 5 张图片等属于应用层规则，由后端事务和参数校验实现。

## 8. 索引与约束

主要唯一约束：

- `user.username`、`orders.order_no`、`payment.pay_no`、`payment.order_id`。
- `cart_item(user_id, sku_id)`、`user_coupon(user_id, coupon_id)`、`review(order_id, sku_id)`。

主要检查约束：

- 价格、库存、购物车数量、订单明细数量、支付金额、优惠券数量和金额关系、订单金额关系、订单状态 1~6、优惠券状态、支付方式 1~3、支付状态 1~2、评价 1~5。

主要外键：

- 地址、购物车、持券、订单、评价归属于用户。
- 商品归属分类；规格、图片归属商品；购物车、订单明细、评价、库存流水归属规格。
- 订单明细、支付、库存流水归属订单；优惠券持券归属优惠券模板。

V2 和 V7 为高频查询增加了：

- 商品、规格、购物车、订单、评价和流水的常规连接索引。
- 订单超时扫描索引 `(status, create_time)`。
- 报表查询索引：`orders(status, pay_time)` 和 `payment(status, pay_time)`。

## 9. 迁移历史

Flyway 把原始基线作为版本 1，后续迁移不可修改：

| 版本 | 文件 | 内容 |
|---|---|---|
| 1 | `db/baseline/shop_db.sql` | 13 张表、2 视图、2 触发器、5 存储过程 |
| 2 | `V2__extend_schema.sql` | 优惠券状态、订单退款状态与时间字段、订单商品快照、评价唯一约束、库存流水外键、支付约束、`product_image` 表 |
| 3 | `V3__order_view_and_review_trigger.sql` | 重建订单视图、重写评价触发器 |
| 4 | `V4__coupon_procedures.sql` | 领券与优惠券过期处理 |
| 5 | `V5__order_procedures.sql` | 下单、支付、取消/退款、超时关闭、发货、确认收货 |
| 6 | `V6__repair_seed_data.sql` | 修复演示数据中的券状态、日期、剩余数量 |
| 7 | `V7__query_indexes.sql` | 超时扫描和报表索引 |
| 8 | `V8__expand_demo_seed.sql` | 扩充 `wangwu`、已完成和已退款演示订单 |
| 9 | `V9__category_leaf_and_demo_images.sql` | 新增“零食”二级分类、调整商品 6/7、写入 14 张演示图片 |

当前干净数据量（V9）：

| 表 | 行数 | 表 | 行数 |
|---|---:|---|---:|
| `user` | 4 | `address` | 4 |
| `category` | 7 | `product` | 7 |
| `sku` | 11 | `product_image` | 14 |
| `cart_item` | 3 | `coupon` | 3 |
| `user_coupon` | 5 | `orders` | 8 |
| `order_item` | 11 | `payment` | 7 |
| `review` | 4 | `stock_log` | 5 |

## 10. 应用层职责

以下规则不由数据库单独表达，而由 Spring Boot 后端负责：

- 登录、JWT、密码升级（SHA2 → BCrypt）、角色和资源归属校验。
- 分类最多两级、商品只能挂二级分类。
- 商品图片的文件读取与保存、格式/大小/数量校验、UUID 文件名和静态访问。
- 关闭领取的优惠券核心权益锁定；已被领取的券不可删除。
- 订单支付时限（默认 30 分钟）的配置、支付前检查、定时扫描。
- 管理员发货权限、后台 CRUD 权限；后台不提供管理账号管理和评价修改/删除。
- 不向客户端泄露数据库原始错误。

## 11. 参考

- [数据库环境与基线验证](phase-1-database-baseline.md)
- [数据库修复与验证](phase-2-database-fixes.md)
- [后端说明](../backend/README.md)
- [阶段 5 测试报告](phase-5-test-report.md)
- [迁移目录](../db/migrations)
