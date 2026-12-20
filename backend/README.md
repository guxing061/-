# 购物系统后端

## 技术栈

- Java 17、Spring Boot 3.5.16
- Spring Web、Spring Security、Spring Validation
- Spring JDBC `JdbcClient` + `JdbcTemplate`（存储过程调用）
- MySQL Connector/J、MySQL 8.0.45
- JJWT 0.12.7、springdoc-openapi 2.8.17
- Spring Scheduling（未支付订单与优惠券过期维护）
- Maven 3.9.16

业务 SQL 使用显式 SQL 和参数绑定；下单、支付、取消/退款、超时关闭、发货、确认收货、领券和券过期使用 MySQL 存储过程。项目未引入 JPA/MyBatis。

## 前置条件

1. MySQL 已启动。
2. 数据库迁移已应用。当前迁移链由阶段 2 的 V2~V8 和阶段 4 的 `V9__category_leaf_and_demo_images.sql` 组成，最终版本为 **V9**。

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\mysql\start.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\mysql\migrate.ps1
```

后端以最小权限应用账号 `shop_app` 连接数据库，**不在启动时自动执行数据库迁移**；迁移继续由 Flyway CLI 脚本完成。需要重建演示数据时：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\mysql\reset-database.ps1 -Force
```

## 配置

`application.yml` 通过 `spring.config.import` 加载项目根目录和当前目录的 `.env`；操作系统环境变量优先于 `.env`。

| 变量 | 说明 |
|---|---|
| `MYSQL_PORT` | 数据库端口，默认 `3307` |
| `MYSQL_DATABASE` | 数据库名，默认 `shopping_system` |
| `MYSQL_APP_USER` | 应用账号，默认 `shop_app` |
| `MYSQL_APP_PASSWORD` | 应用账号密码 |
| `JWT_SECRET` | JWT 签名密钥，至少 32 字节；没有默认值 |
| `JWT_EXPIRES_MINUTES` | JWT 有效期，默认 720 分钟 |
| `SERVER_PORT` | 后端端口，默认 `8080` |
| `APP_CORS_ALLOWED_ORIGINS` | 允许的前端来源，逗号分隔，默认 `http://localhost:5173,http://127.0.0.1:5173` |
| `ORDER_PAYMENT_TIMEOUT_MINUTES` | 支付时限，默认 `30` 分钟 |
| `APP_UPLOAD_DIR` | 图片上传根目录，默认 `./uploads`；以后端进程工作目录为准 |
| `MAINTENANCE_SCAN_MS` | 定时维护间隔，默认 `60000` 毫秒 |
| `MAINTENANCE_INITIAL_DELAY_MS` | 首次维护延迟，默认 `45000` 毫秒 |

`.env` 不进入版本控制；`.env.example` 提供本机开发示例值。真实使用时请替换 `JWT_SECRET` 和数据库密码。

## 构建、测试和启动

在项目根目录执行：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\backend\mvn.ps1 test
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\backend\mvn.ps1 package
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\backend\mvn.ps1 spring-boot:run
```

Maven 插件已把工作目录配置为项目根目录，因此 `spring-boot:run` 与前端、`.env`、`uploads` 的相对路径一致。也可以运行构建出的 jar（同样建议在项目根目录执行）：

```powershell
java -jar backend\target\shopping-backend-0.1.0-SNAPSHOT.jar
```

访问地址：

- API 根地址：`http://127.0.0.1:8080`
- Swagger UI：`http://127.0.0.1:8080/swagger-ui.html`
- OpenAPI JSON：`http://127.0.0.1:8080/v3/api-docs`
- 健康检查：`http://127.0.0.1:8080/actuator/health`

## API 清单

除特别标注外，`/api/**` 都需要登录；`/api/admin/**` 需要管理员角色。资源归属校验在业务层完成，买家只能操作自己的订单和地址。

### 账号与地址

| 方法 | 路径 | 访问 | 说明 |
|---|---|---|---|
| POST | `/api/auth/register` | 公开 | 注册买家（`role=0`）并返回 JWT |
| POST | `/api/auth/login` | 公开 | 登录；旧 SHA2-256 密码成功后自动升级为 BCrypt |
| GET | `/api/auth/me` | 登录 | 当前用户资料 |
| PATCH | `/api/auth/me` | 登录 | 修改当前用户手机号 |
| POST | `/api/auth/change-password` | 登录 | 校验当前密码后修改密码 |
| GET/POST | `/api/addresses` | 登录 | 地址列表/新增地址 |
| PUT/DELETE | `/api/addresses/{addressId}` | 登录 | 编辑/删除本人地址 |
| PUT | `/api/addresses/{addressId}/default` | 登录 | 设置本人默认地址 |

### 商品、分类与静态图片

| 方法 | 路径 | 访问 | 说明 |
|---|---|---|---|
| GET | `/api/categories` | 公开 | 两级分类树 |
| GET | `/api/products` | 公开 | 只返回上架商品；支持 `categoryId`、`keyword`、`sort=price_asc/price_desc`、`page`、`size` |
| GET | `/api/products/{productId}` | 公开 | 上架商品详情：规格、图片、评分和评价 |
| GET | `/uploads/**` | 公开 | 本地图片静态访问 |

### 购物车

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/cart` | 当前用户购物车 |
| POST | `/api/cart/items` | 加入购物车；同一 SKU 合并数量并校验库存 |
| PUT | `/api/cart/items/{cartId}` | 修改数量 |
| DELETE | `/api/cart/items/{cartId}` | 移除条目 |
| DELETE | `/api/cart` | 清空购物车 |

### 优惠券

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/coupons/available` | 领券中心；返回可领取券和当前用户已领但仍在有效期的券 |
| GET | `/api/coupons/my` | 我的优惠券；有效状态按当前时间计算 |
| POST | `/api/coupons/{couponId}/claim` | 领券，调用 `sp_claim_coupon` |

### 订单与评价

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/orders` | 我的订单分页；可按状态筛选 |
| POST | `/api/orders` | 下单；请求 `{addressId, ucId, items:[{skuId, quantity}]}` |
| GET | `/api/orders/{orderId}` | 我的订单详情（含地址、优惠、商品快照和支付记录） |
| POST | `/api/orders/{orderId}/pay` | 模拟支付；`payMethod` 为 1 微信、2 支付宝、3 余额 |
| POST | `/api/orders/{orderId}/cancel` | 待支付订单取消；已支付未发货订单模拟退款 |
| POST | `/api/orders/{orderId}/confirm` | 已发货订单确认收货 |
| POST | `/api/orders/{orderId}/reviews` | 已完成订单评价已购 SKU；每单每 SKU 一次 |

### 管理后台

以下接口全部要求管理员角色：

| 模块 | 接口 | 说明 |
|---|---|---|
| 分类 | `GET/POST /api/admin/categories`；`PUT/DELETE /api/admin/categories/{categoryId}` | 两级分类维护；有子分类/商品时不能删 |
| 商品 | `GET/POST /api/admin/products`；`GET/PUT/DELETE /api/admin/products/{productId}` | 含下架商品的列表、详情和维护 |
| 规格 | `POST /api/admin/products/{productId}/skus`；`PUT/DELETE /api/admin/products/{productId}/skus/{skuId}` | 价格、库存和规格名称维护 |
| 图片 | `GET /api/admin/products/{productId}/images`；`POST` 同路径（multipart `file`）；`PUT .../images/{imageId}/primary`；`DELETE .../images/{imageId}` | 上传、主图和删除；最多 5 张 |
| 优惠券 | `GET/POST /api/admin/coupons`；`PUT/DELETE /api/admin/coupons/{couponId}` | 模板维护和停止领取；领取后锁定核心权益 |
| 订单 | `GET /api/admin/orders`；`GET /api/admin/orders/{orderId}`；`POST /api/admin/orders/{orderId}/ship` | 查询、详情和发货 |
| 评价 | `GET /api/admin/reviews` | 只读分页查看 |
| 库存流水 | `GET /api/admin/stock-logs` | 只读分页；可按 `changeType` 筛选 |
| 报表 | `GET /api/admin/reports/top-products`；`GET /api/admin/reports/repurchase`；`GET /api/admin/reports/sales` | 热销 Top N、复购率、销售额与累计趋势；默认最近 30 天 |

列表接口分页参数为 `page`（默认 1）和 `size`；具体 DTO、字段和错误响应可在 Swagger UI/OpenAPI 文档中查看。

## 安全约定

- 注册只能创建买家；管理员来自预置种子数据，没有管理员账号管理或角色配置接口。
- 新注册密码使用 BCrypt；旧演示账号仍为 SHA2-256 时，首次成功登录后立即升级。
- 密码长度 6~64 个字符，同时受 BCrypt 72 字节限制；用户名 3~50 位，只允许字母、数字和下划线；手机号可选，填写时为 11 位中国大陆手机号。
- JWT 为无状态令牌，claims 包含用户编号、用户名和角色；当前不实现 refresh token、令牌黑名单、服务端登出和登录限流。登出由前端删除本地令牌实现。
- 公开路径：注册、登录、分类/商品浏览、`/uploads/**`、OpenAPI、Swagger UI、健康检查；根路径 `/error` 也允许错误处理进入。
- 管理员只能查看评价和库存流水，不能修改或删除评价；后台不提供用户管理页面。
- 图片上传校验扩展名和文件头（JPG/JPEG/PNG/WebP 对应魔数），单张不超过 5 MB，每个商品最多 5 张，应用生成 UUID 文件名；不返回服务器绝对路径。
- 业务异常、参数类型错误、缺失上传文件、超出大小限制和非法 multipart 请求统一由全局异常处理转换为 JSON，不返回数据库原始错误。

## 定时任务与支付时限

- `MaintenanceScheduler` 定期执行：
  - 扫描 `status=1` 且超过 `ORDER_PAYMENT_TIMEOUT_MINUTES` 的订单，逐个调用 `sp_expire_unpaid_order`；
  - 调用 `sp_expire_user_coupons` 标记过期用户券。
- 支付接口在支付前也会检查订单支付时限；超时则关闭订单并拒绝支付。
- 订单关闭、取消、退款和超时由存储过程保证状态锁与库存/优惠券返还的并发安全。
- 定时任务间隔和首轮延迟可通过 `MAINTENANCE_SCAN_MS`、`MAINTENANCE_INITIAL_DELAY_MS` 配置；支付时限可通过 `ORDER_PAYMENT_TIMEOUT_MINUTES` 配置。

## 图片存储

- 上传文件目录由 `APP_UPLOAD_DIR` 决定，默认是后端工作目录下的 `uploads`。通过 Maven 插件或从项目根目录运行 jar 时，即项目根目录的 `uploads/`。
- 静态访问映射：`/uploads/**`。
- 演示图片位于 `uploads/products/seed/`，由 `scripts/data/generate_demo_images.py` 生成，并由 V9 写入 `product_image`（7 个商品、每商品 2 张，共 14 张）。
- 种子图片文件在数据库重置后仍会被 V9 引用，因此删除种子图片的数据库记录时不会物理删除 `uploads/products/seed/` 下的文件；用户上传的文件删除图片记录时会同步删除文件。

## 统一响应和错误

成功和失败都使用：

```json
{
  "success": true,
  "code": "OK",
  "message": "登录成功",
  "data": {},
  "timestamp": "2026-12-16T04:00:00Z"
}
```

错误响应的 `success` 为 `false`，`data` 通常为 `null`；参数校验错误时 `data` 是字段错误映射。

| HTTP | 业务码 | 场景 |
|---|---|---|
| 400 | `VALIDATION_ERROR` | 参数校验失败或业务前置校验失败 |
| 400 | `REQUEST_BODY_INVALID` | JSON 请求体无法解析 |
| 400 / 409 | `ORDER_FAILED` | 下单业务失败（参数/状态/优惠券等为 400，库存或并发冲突为 409） |
| 401 | `UNAUTHORIZED` | 未登录、令牌无效或过期 |
| 401 | `INVALID_CREDENTIALS` | 用户名或密码错误 |
| 403 | `FORBIDDEN` | 无权限或订单不属于当前用户 |
| 404 | `NOT_FOUND` | 资源不存在或对当前用户不可见 |
| 405 | `METHOD_NOT_ALLOWED` | 请求方法不支持 |
| 406 | `NOT_ACCEPTABLE` | 无法提供客户端接受的响应格式 |
| 409 | `CONFLICT` | 业务冲突（如用户名重复、库存不足、重复评价、状态不允许） |
| 409 | `CLAIM_FAILED` | 领券失败（重复领取、已停止领取、库存不足、不在有效期等） |
| 409 | `DATA_CONFLICT` | 数据库约束冲突 |
| 413 | `UPLOAD_TOO_LARGE` | 上传文件超过 5 MB |
| 415 | `UNSUPPORTED_MEDIA_TYPE` | 请求内容类型不支持 |
| 500 | `INTERNAL_ERROR` | 未预期的服务端错误，不返回数据库原始信息 |

## 测试

`mvn test` 的 11 项单元测试不依赖 MySQL，覆盖：

- BCrypt 哈希匹配与 SHA2 兼容校验；
- 旧 SHA2 登录后的 BCrypt 升级；
- JWT 签发和解析、角色权限映射；
- 注册时的密码哈希写入与买家角色设置。

阶段 4 的接口集成、浏览器端到端和异常流程验证记录见项目文档：

- [阶段 4：后端补齐与前端联调](../docs/phase-4-frontend-integration.md)
- 数据库验证：[阶段 2](../docs/phase-2-database-fixes.md)
- 阶段 5 的完整自动化测试（接口、并发、安全、浏览器）见 [阶段 5 测试报告](../docs/phase-5-test-report.md) 和 [`tests/`](../tests/README.md)。
