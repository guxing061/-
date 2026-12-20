# 接口文档

- 后端地址：`http://127.0.0.1:8080`
- 前端开发代理：`http://127.0.0.1:5173` 下的 `/api/**`、`/uploads/**`
- OpenAPI JSON：[openapi.json](openapi.json)
- 在线文档：<http://127.0.0.1:8080/swagger-ui.html>
- 健康检查：<http://127.0.0.1:8080/actuator/health>

本文档描述最终 V9 系统的业务接口。字段、约束和完整响应模型以 OpenAPI JSON 和 Swagger UI 为准。

## 1. 通用约定

### 1.1 认证

- 登录、注册和公开商品浏览不需要令牌。
- 其余 `/api/**` 需要请求头：

```http
Authorization: Bearer <jwt>
```

- `/api/admin/**` 需要管理员角色（JWT 和数据库用户中的 `role=1`）。
- 注册只能创建买家（`role=0`）；管理员来自预置种子账号。

### 1.2 统一响应

```json
{
  "success": true,
  "code": "OK",
  "message": "获取成功",
  "data": {},
  "timestamp": "2026-12-16T05:00:00Z"
}
```

失败时 `success` 为 `false`，`data` 通常为 `null`；参数校验失败时 `data` 是字段到错误信息的映射。

### 1.3 数据约定

- JSON 字段使用 camelCase。
- 金额使用十进制数字，单位元，保留两位小数。
- 日期时间使用服务器本地时间（`Asia/Shanghai`）的 ISO 格式，例如 `2026-12-16T12:00:00`。
- 分页响应 `data`：

```json
{
  "content": [],
  "total": 0,
  "page": 1,
  "size": 10,
  "totalPages": 0
}
```

- 普通 JSON 请求使用 `Content-Type: application/json`。
- 图片上传使用 `multipart/form-data`，字段名为 `file`。

### 1.4 错误码

| HTTP | 业务码 | 场景 |
|---|---|---|
| 400 | `VALIDATION_ERROR` | 参数校验失败、参数格式错误、缺少上传文件、业务前置校验失败 |
| 400 | `REQUEST_BODY_INVALID` | JSON 或 multipart 请求格式错误 |
| 400 / 409 | `ORDER_FAILED` | 下单失败：参数/状态/优惠券等为 400，库存或并发冲突为 409 |
| 401 | `UNAUTHORIZED` | 未登录、JWT 无效或过期 |
| 401 | `INVALID_CREDENTIALS` | 用户名或密码错误 |
| 403 | `FORBIDDEN` | 无权限、角色不足或操作他人订单 |
| 404 | `NOT_FOUND` | 资源不存在或对当前用户不可见 |
| 405 | `METHOD_NOT_ALLOWED` | 请求方法不支持 |
| 406 | `NOT_ACCEPTABLE` | 无法提供客户端接受的响应格式 |
| 409 | `CONFLICT` | 业务冲突（重复用户名、库存不足、重复评价、状态不允许等） |
| 409 | `CLAIM_FAILED` | 领券失败（重复领取、停止领取、发完、过期等） |
| 409 | `DATA_CONFLICT` | 数据库约束冲突 |
| 413 | `UPLOAD_TOO_LARGE` | 上传图片超过 5 MB |
| 415 | `UNSUPPORTED_MEDIA_TYPE` | 请求内容类型不支持 |
| 500 | `INTERNAL_ERROR` | 未预期错误；不暴露数据库原始信息 |

错误示例：

```json
{
  "success": false,
  "code": "VALIDATION_ERROR",
  "message": "请求参数校验失败",
  "data": { "phone": "手机号格式不正确" },
  "timestamp": "2026-12-16T05:00:00Z"
}
```

## 2. 账号与地址

| 方法 | 路径 | 访问 | 说明 |
|---|---|---|---|
| POST | `/api/auth/register` | 公开 | 注册买家并返回 JWT |
| POST | `/api/auth/login` | 公开 | 登录并返回 JWT |
| GET | `/api/auth/me` | 登录 | 当前用户资料 |
| PATCH | `/api/auth/me` | 登录 | 修改手机号 |
| POST | `/api/auth/change-password` | 登录 | 校验当前密码后修改密码 |
| GET/POST | `/api/addresses` | 登录 | 地址列表/新增地址 |
| PUT/DELETE | `/api/addresses/{addressId}` | 登录 | 编辑/删除本人地址 |
| PUT | `/api/addresses/{addressId}/default` | 登录 | 设为默认地址 |

注册请求：

```json
{
  "username": "alice",
  "password": "secret123",
  "phone": "13900001234"
}
```

登录成功后 `data`：

```json
{
  "token": "<jwt>",
  "tokenType": "Bearer",
  "expiresInSeconds": 43200,
  "user": { "id": 5, "username": "alice", "phone": "13900001234", "role": 0 }
}
```

`PATCH /api/auth/me` 请求体只接受 `phone`（可空）；额外字段会被忽略，不能修改用户名或角色。旧演示账号使用 SHA2 密码，首次登录成功后自动升级为 BCrypt。

地址请求体：

```json
{
  "receiver": "张三",
  "phone": "13900001234",
  "detail": "上海市浦东新区测试路 88 号",
  "isDefault": true
}
```

## 3. 公开商品与图片

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/categories` | 两级分类树 |
| GET | `/api/products` | 上架商品分页列表 |
| GET | `/api/products/{productId}` | 商品详情、规格、图片和评价 |
| GET | `/uploads/**` | 本地图片静态访问 |

`GET /api/products` 查询参数：

| 参数 | 说明 |
|---|---|
| `categoryId` | 分类编号；选择顶级分类时会包含其二级分类商品 |
| `keyword` | 商品名称或品牌关键词 |
| `sort` | `default`、`price_asc`、`price_desc` |
| `page`、`size` | 分页，`size` 最大 100 |

商品详情 `data` 包含：`productId`、`productName`、`brand`、`description`、`categoryId`、`categoryName`、`status`、`skus`、`images`、`rating`、`reviewCount`、`reviews`。

图片规则：每商品最多 5 张；单张不超过 5 MB；只接受 JPG/JPEG/PNG/WebP，校验扩展名和文件头；返回的地址为 `/uploads/products/<uuid>.<ext>`。

## 4. 购物车与优惠券

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/cart` | 当前用户购物车 |
| POST | `/api/cart/items` | 加入购物车；同 SKU 合并并校验库存 |
| PUT | `/api/cart/items/{cartId}` | 修改数量 |
| DELETE | `/api/cart/items/{cartId}` | 移除条目 |
| DELETE | `/api/cart` | 清空购物车 |
| GET | `/api/coupons/available` | 领券中心 |
| GET | `/api/coupons/my` | 我的优惠券 |
| POST | `/api/coupons/{couponId}/claim` | 领取优惠券 |

加入购物车：

```json
{ "skuId": 3, "quantity": 2 }
```

修改数量：

```json
{ "quantity": 1 }
```

购物车 `data` 是数组，每项包含 `cartId`、`skuId`、`productId`、`productName`、`spec`、`price`、`stock`、`quantity`、`available`、`imageUrl`、`subtotal`。若商品下架或库存不足，`available` 为 `false`。

我的优惠券有效状态：`0` 未使用、`1` 已使用、`2` 已过期。已领取但未过期且启用的券在停止领取后仍可使用；领券中心会隐藏已停止领取的券。

## 5. 订单、支付、退款与评价

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/orders` | 我的订单分页，可按 `status` 筛选 |
| POST | `/api/orders` | 提交订单 |
| GET | `/api/orders/{orderId}` | 我的订单详情 |
| POST | `/api/orders/{orderId}/pay` | 模拟支付 |
| POST | `/api/orders/{orderId}/cancel` | 待支付取消；已支付未发货退款 |
| POST | `/api/orders/{orderId}/confirm` | 确认收货 |
| POST | `/api/orders/{orderId}/reviews` | 评价已完成订单中的 SKU |

提交订单：

```json
{
  "addressId": 1,
  "ucId": 1,
  "items": [
    { "skuId": 3, "quantity": 1 }
  ]
}
```

- `ucId` 可为 `null` 或省略，表示不使用优惠券。
- 订单创建成功后，请求中对应 SKU 的购物车条目会被移除。
- 商品名称、规格、成交价、收货信息在下单时保存快照。
- 支付请求体：`{ "payMethod": 1 }`，其中 `1` 微信、`2` 支付宝、`3` 余额，均为模拟支付。
- 取消接口：待支付订单变为状态 5；已支付未发货订单直接退款，订单变为状态 6、支付记录变为状态 2，库存与有效优惠券按规则恢复。
- 支付状态/订单状态：订单 1 待支付、2 已支付、3 已发货、4 已完成、5 已取消、6 已退款。
- 评价请求体：`{ "skuId": 3, "rating": 5, "content": "..." }`；每完成订单中的每种 SKU 只能评价一次，评分 1~5，内容最多 500 字。
- 支付时限默认 30 分钟，可通过 `ORDER_PAYMENT_TIMEOUT_MINUTES` 配置；超时由后端支付前检查和定时任务关闭。

订单详情主要字段：`orderId`、`orderNo`、`userId`、`username`、`receiverName`、`receiverPhone`、`receiverAddr`、`ucId`、`couponName`、`totalAmount`、`discount`、`payAmount`、`status`、`statusText`、`createTime`、`payTime`、`shipTime`、`completeTime`、`cancelTime`、`refundTime`、`items`、`payment`。

## 6. 管理后台

以下接口全部需要管理员 JWT。

| 模块 | 接口 | 说明 |
|---|---|---|
| 分类 | `GET/POST /api/admin/categories`；`PUT/DELETE /api/admin/categories/{categoryId}` | 分类树维护；有子分类/商品不能删除 |
| 商品 | `GET/POST /api/admin/products`；`GET/PUT/DELETE /api/admin/products/{productId}` | 商品列表、新增、详情、修改、删除 |
| 规格 | `POST /api/admin/products/{productId}/skus`；`PUT/DELETE /api/admin/products/{productId}/skus/{skuId}` | 规格、价格、库存维护 |
| 图片 | `GET/POST /api/admin/products/{productId}/images`；`PUT .../images/{imageId}/primary`；`DELETE .../images/{imageId}` | 图片上传、列表、主图、删除 |
| 优惠券 | `GET/POST /api/admin/coupons`；`PUT/DELETE /api/admin/coupons/{couponId}` | 优惠券模板维护 |
| 订单 | `GET /api/admin/orders`；`GET /api/admin/orders/{orderId}`；`POST /api/admin/orders/{orderId}/ship` | 订单查询、详情、发货 |
| 评价 | `GET /api/admin/reviews` | 只读查看 |
| 库存流水 | `GET /api/admin/stock-logs` | 只读分页，可按 `changeType` 筛选 |
| 报表 | `GET /api/admin/reports/top-products`；`GET /api/admin/reports/repurchase`；`GET /api/admin/reports/sales` | 热销、复购、销售趋势 |

新增商品：

```json
{
  "productName": "新品 T 恤",
  "categoryId": 6,
  "brand": "品牌",
  "description": "商品描述",
  "status": 1,
  "skus": [
    { "spec": "黑色/256GB", "price": 3999.00, "stock": 50 },
    { "spec": "白色/256GB", "price": 3999.00, "stock": 30 }
  ]
}
```

商品基础信息修改请求不包含 `skus`，字段为 `productName`、`categoryId`、`brand`、`description`、`status`。规格新增/修改请求为 `{ "spec": "...", "price": 0, "stock": 0 }`。

分类新增 `{ "name": "...", "parentId": 0, "sortOrder": 0 }`；分类编辑 `{ "name": "...", "sortOrder": 0 }`。商品只能挂在二级分类下。

上传图片：

```http
POST /api/admin/products/1/images
Content-Type: multipart/form-data
Authorization: Bearer <admin-token>

file=<binary>
```

图片上传成功返回 `imageId`、`imageUrl`、`primary`、`sortOrder`、`createTime`。超过 5 MB 返回 413 `UPLOAD_TOO_LARGE`；缺失文件返回 400；不支持的类型或伪造文件内容返回 400；每商品超过 5 张返回 409。

优惠券新增/编辑请求字段：

```json
{
  "couponName": "满 100 减 10",
  "threshold": 100.00,
  "amount": 10.00,
  "totalCount": 100,
  "startTime": "2026-12-01T00:00:00",
  "endTime": "2026-12-31T23:59:59",
  "status": 1
}
```

已有用户领取的优惠券只能修改名称和领取状态；门槛、抵扣金额、发放总量和有效期会被后端锁定并返回 409。

管理端列表通用参数：`page`（默认 1）、`size`（默认 10/8，最大 100）；商品支持 `categoryId`、`keyword`、`status`，订单支持 `status`、`orderNo`、`username`，优惠券支持 `keyword`，评价和库存流水使用分页，库存流水支持 `changeType`。

报表接口参数：

- `startDate`、`endDate`：`YYYY-MM-DD`；缺省时默认最近 30 天。
- 热销接口支持 `limit`（默认 10）；统计状态 2/3/4 的订单，按销量降序。
- 销售趋势支持 `granularity=day|month`，返回每期销售额和累计销售额。

## 7. 访问控制与安全

- 买家只能操作自己的地址、购物车、订单和优惠券；跨用户订单读写分别返回 404/403。
- 买家访问任意 `/api/admin/**` 返回 403；无令牌访问受保护路径返回 401。
- JWT 签名被篡改、格式错误或过期时返回 401。
- 公开路径：登录、注册、商品和分类浏览、`/uploads/**`、OpenAPI、健康检查。
- CORS 默认允许本地开发地址 `http://localhost:5173` 和 `http://127.0.0.1:5173`，可通过 `APP_CORS_ALLOWED_ORIGINS` 修改。
- 上传文件必须通过扩展名和文件头校验；应用生成 UUID 文件名，避免使用原始文件名。

## 8. 验证

- 自动化接口、并发、安全和浏览器测试说明见 [tests/README.md](../tests/README.md)。
- 阶段 5 测试结果见 [阶段 5 测试报告](phase-5-test-report.md)。
- [openapi.json](openapi.json) 为运行中的后端导出的 OpenAPI 3 规范，包含 41 个路径项、77 个 schema。
