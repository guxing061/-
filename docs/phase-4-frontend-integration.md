# 阶段 4：后端补齐与前端联调

- 日期：2026-12-16
- 状态：完成
- 范围：审计后端完成度，补齐全部业务接口，新增 V9 迁移，实现 Vue 3 买家端和管理后台，并完成后端、前端、数据库联调。

## 1. 验收前审计结论

阶段 3 结束时，后端实际只有认证模块：

- `POST /api/auth/register`
- `POST /api/auth/login`
- `GET /api/auth/me`

当时没有地址、商品、分类、购物车、优惠券、订单、支付、评价、后台管理、报表、图片上传等接口；`frontend/` 目录也不存在。因此本阶段没有直接在前端写假数据，而是先补齐后端业务接口和数据库迁移，再实现前端并接入真实接口。

阶段 0 约定的功能与本次实现对应关系如下：

| 阶段 0 模块 | 后端实现 | 前端页面 |
|---|---|---|
| 游客浏览商品与分类 | 公开分类树、商品列表和商品详情接口 | 首页、全部商品、商品详情 |
| 商品图片 | 上传、主图、删除、静态访问、V9 种子图片 | 商品详情轮播、后台图片弹窗 |
| 购物车 | 购物车增删改查、合并、库存校验 | 购物车页 |
| 优惠券 | 领券中心、我的优惠券、领券过程、后台模板维护 | 优惠券页、结算页、后台优惠券页 |
| 订单、支付、取消/退款、收货 | 订单接口调用存储过程；超时任务；支付前时限检查 | 确认订单、订单列表与操作弹窗 |
| 评价 | 已完成订单评价接口、后台只读评价列表 | 订单评价弹窗、后台评价页 |
| 后台分类/商品/SKU/图片/优惠券/订单/评价/库存流水 | 对应 `/api/admin/**` 接口 | 管理后台各页面 |
| 统计报表 | 热销 Top10、复购率、销售趋势 | 数据看板（表格 + ECharts） |

## 2. 后端补齐内容

### 2.1 模块与接口

新增模块按包组织：`address`、`catalog`、`cart`、`coupon`、`order`、`report`、`admin`，并扩展了 `auth`。

新增/补齐接口：

**账号与地址**

- `PATCH /api/auth/me`：修改手机号
- `POST /api/auth/change-password`：校验当前密码后改密
- `GET/POST /api/addresses`、`PUT/DELETE /api/addresses/{addressId}`、`PUT /api/addresses/{addressId}/default`

**公开商品/分类**

- `GET /api/categories`
- `GET /api/products`：支持分类（顶级分类自动包含子分类）、名称/品牌关键词、价格排序、分页
- `GET /api/products/{productId}`：规格、图片、评分、评价
- `GET /uploads/**`：上传图片静态访问

**购物车**

- `GET /api/cart`
- `POST /api/cart/items`、`PUT/DELETE /api/cart/items/{cartId}`、`DELETE /api/cart`
- 同一用户同 SKU 合并数量；加入车、改数量、下单时都检查上架状态和库存

**优惠券**

- `GET /api/coupons/available`、`GET /api/coupons/my`、`POST /api/coupons/{couponId}/claim`
- 领券调用 `sp_claim_coupon`；已有领取记录的券，后台只能改名称和领取状态

**订单**

- `GET/POST /api/orders`、`GET /api/orders/{orderId}`
- `POST /api/orders/{orderId}/pay`
- `POST /api/orders/{orderId}/cancel`：待支付取消，已支付未发货模拟退款
- `POST /api/orders/{orderId}/confirm`
- `POST /api/orders/{orderId}/reviews`
- 下单、支付、取消/退款、超时关闭、发货、确认收货均调用数据库存储过程；包含归属校验和状态校验

**管理后台**

- 分类：`GET/POST /api/admin/categories`、`PUT/DELETE /api/admin/categories/{categoryId}`
- 商品：`GET/POST /api/admin/products`、`GET/PUT/DELETE /api/admin/products/{productId}`
- 规格：`POST /api/admin/products/{productId}/skus`、`PUT/DELETE /api/admin/products/{productId}/skus/{skuId}`
- 图片：`GET/POST /api/admin/products/{productId}/images`、`PUT .../images/{imageId}/primary`、`DELETE .../images/{imageId}`
- 优惠券：`GET/POST /api/admin/coupons`、`PUT/DELETE /api/admin/coupons/{couponId}`
- 订单：`GET /api/admin/orders`、`GET /api/admin/orders/{orderId}`、`POST /api/admin/orders/{orderId}/ship`
- 评价：`GET /api/admin/reviews`
- 库存流水：`GET /api/admin/stock-logs`
- 报表：`GET /api/admin/reports/top-products`、`GET /api/admin/reports/repurchase`、`GET /api/admin/reports/sales`

### 2.2 业务规则落实

- 分类最多两级；商品只能挂在二级分类下；分类下有子分类/商品不能删除。
- 商品至少保留一个规格；已被订单、购物车、评价、库存流水引用的规格不能删除。
- 商品有订单或库存流水时只能下架，不能物理删除。
- 每个商品最多 5 张图片；单张不超过 5 MB；只接受 JPG/JPEG/PNG/WebP，使用扩展名 + 文件头双重校验；文件名使用 UUID。
- 默认地址始终保留；删除默认地址或取消默认标记后自动提升一条地址。
- 结算只处理购物车中勾选的条目；下单成功后订单商品对应购物车条目被移除。
- 支付方式 1 微信、2 支付宝、3 余额全部为模拟支付。
- 支付时限由 `ORDER_PAYMENT_TIMEOUT_MINUTES` 配置，默认 30 分钟；`MaintenanceScheduler` 定时调用 `sp_expire_unpaid_order` 和 `sp_expire_user_coupons`；支付前也检查是否超时。
- 后台不能代客退款、不能修改/删除评价、不提供用户管理和管理员角色配置。

### 2.3 关键配置

- 上传目录：`app.upload.dir`，默认 `./uploads`。
- 上传大小限制：Spring Multipart，单文件 5 MB，请求总大小 30 MB。
- 支付时限、维护扫描间隔、维护首次延迟均支持环境变量配置。
- Maven 插件设置工作目录为项目根目录，保证 `.env`、`uploads`、前端静态图片路径一致。

## 3. V9 数据库迁移与演示图片

新增：

```text
db/migrations/V9__category_leaf_and_demo_images.sql
```

内容：

1. 在顶级分类“食品”下新增二级分类“零食”；
2. 将原直接挂在“食品”下的商品 6（坚果大礼包）、商品 7（辣味薯片）移动到“零食”；
3. 为 7 个演示商品各写入 2 张图片，共 14 条 `product_image` 记录，第一张为主图。

图片文件位于：

```text
uploads/products/seed/p1-1.png ... p7-2.png
```

由 `scripts/data/generate_demo_images.py` 使用 Pillow 生成。生成结果已纳入项目文件，V9 只引用相对地址 `/uploads/products/seed/...`。

种子图片文件在数据库重置后仍需存在，因此删除“种子图片”的数据库记录时不会物理删除种子文件；该保护逻辑在 `ImageStorageService` 中实现。

最终数据库状态（已恢复到干净演示数据）：

| 项目 | 值 |
|---|---:|
| Flyway 版本 | 9 |
| 用户 | 4 |
| 订单 | 8 |
| 商品 | 7 |
| 分类 | 7 |
| 商品图片 | 14 |
| 评价 | 4 |
| 优惠券 | 3 |

## 4. 前端实现

### 4.1 技术栈

实际安装并验证的版本：

| 包 | 主要版本 |
|---|---|
| Vue | 3.5 |
| Vue Router | 4.6 |
| Pinia | 3.0 |
| Element Plus | 2.14 |
| Axios | 1.22 |
| ECharts | 5.6 |
| Vite | 6.4 |
| TypeScript | 5.9 |
| vue-tsc | 2.2 |

运行环境为 Node.js 24.14 / npm 11.9。构建产物位于 `frontend/dist`（不进入版本控制）。

### 4.2 买家端页面

| 路由 | 页面 | 主要功能 |
|---|---|---|
| `/` | 首页 | 品牌展示、分类入口、精选商品、引导领券 |
| `/products` | 全部商品 | 分类筛选、关键词搜索、价格排序、分页 |
| `/products/:id` | 商品详情 | 图片轮播、规格选择、库存/价格、数量、加入购物车、评价 |
| `/cart` | 购物车 | 勾选/全选、改数量、删除、清空、合计、去结算 |
| `/checkout` | 确认订单 | 选择/新增地址、选择可用优惠券、提交订单 |
| `/orders` | 我的订单 | 状态筛选、分页、支付、取消/退款、确认收货、评价 |
| `/coupons` | 优惠券 | 领券中心、我的优惠券 |
| `/profile` | 个人中心 | 修改手机号/密码、地址增删改和默认地址 |
| `/login`、`/register` | 登录/注册 | JWT 登录、买家注册、注册后自动登录 |

### 4.3 管理后台

后台路由要求登录且为管理员；非管理员访问会重定向回商城。

| 路由 | 页面 | 主要功能 |
|---|---|---|
| `/admin` | 数据看板 | 最近 30 天筛选、Top10、复购率、日/月销售趋势、ECharts 图表和明细表 |
| `/admin/products` | 商品管理 | 搜索/分类/状态筛选、分页、新增/编辑、上下架、规格弹窗、图片弹窗 |
| `/admin/categories` | 分类管理 | 两级树形列表、新增顶级/二级分类、编辑、删除 |
| `/admin/coupons` | 优惠券管理 | 分页、搜索、创建、编辑、停止/恢复领取、删除、核心字段锁定 |
| `/admin/orders` | 订单管理 | 状态/订单号/用户名筛选、分页、详情弹窗、发货 |
| `/admin/reviews` | 评价查看 | 只读分页 |
| `/admin/stock-logs` | 库存流水 | 按类型筛选、只读分页 |

### 4.4 前后端接入方式

- `frontend/src/api/http.ts` 封装 Axios，自动附加 Bearer token；401 时清理本地会话并跳转登录页；统一展示后端错误信息。
- `frontend/src/api/index.ts` 集中定义所有接口函数和类型。
- Pinia `auth` store 持久化 token 和用户信息；`cart` store 持久化购物车条目与结算勾选状态。
- Vite 开发服务器将 `/api`、`/uploads` 代理到 `http://127.0.0.1:8080`；生产预览也配置了相同代理。
- 路由守卫处理未登录跳转、管理员权限和已登录用户访问登录/注册页的重定向。
- 所有后台页面直接调用真实 `/api/admin/**`，不存在用 mock 替代接口的情况。

### 4.5 截图

干净演示数据下的商城首页和管理后台数据看板：

![商城首页](phase-4-screenshots/home.png)

![管理后台数据看板](phase-4-screenshots/admin-dashboard.png)

## 5. 验证结果

### 5.1 构建与单元测试

- 后端 `mvn test`：11 项测试全部通过。
- 后端 `mvn package`：成功生成 `backend/target/shopping-backend-0.1.0-SNAPSHOT.jar`。
- 前端 `npm run typecheck`：通过。
- 前端 `npm run build`：通过；Vite 提示 Element Plus / ECharts 体积较大，这是课程演示项目可接受的提示，不影响运行。

### 5.2 API 集成检查

使用真实后端、真实 MySQL 和商品/图片/报表数据执行了 67 项 API 集成检查，全部通过，覆盖：

- 登录、注册、资料修改、改密、买家访问后台返回 403；
- 分类、关键词、排序、商品详情、种子图片静态访问；
- 地址增删改、默认地址回退；
- 购物车合并、改数量、库存校验；
- 领券、重复领券拒绝、我的优惠券、停止领取规则；
- 下单扣库存和优惠券、购物车移除、模拟支付、管理员发货、确认收货、评价唯一性；
- 取消待支付订单并返还优惠券；
- 已支付未发货订单模拟退款并返还库存；
- 后台分类、商品、SKU、图片上传/主图/删除、优惠券、评价查看、库存流水；
- 热销、复购、按日/按月销售报表；
- 订单归属校验（其他买家读订单返回 404）。

### 5.3 浏览器端到端验证

使用本机 Chrome 无头浏览器、通过真实 Vite 页面完成：

1. 首页和分类/搜索/商品详情；
2. 买家注册、新增地址；
3. 领取优惠券；
4. 加入购物车、全选、进入结算、选择优惠券、提交订单；
5. 模拟支付；
6. 管理员登录，访问全部后台页面，并对待支付后订单发货；
7. 买家确认收货、提交评价，订单显示已评价；
8. 后台优惠券创建表单、商品创建表单（含 SKU）、商品图片上传和删除；
9. 数据看板 ECharts canvas 已实际绘制。

浏览器控制台检查无错误，测试期间后端接口未出现 4xx/5xx（正常业务请求范围内）。

### 5.4 支付超时与退款专项验证

- 将测试订单下单时间回拨 31 分钟，支付接口返回 409 并关闭订单；
- 另一笔订单回拨时间后等待定时任务，约 60 秒后被自动关闭；
- 超时关闭后库存恢复；
- 已支付未发货订单调用退款后，订单状态变为 6（已退款）、支付记录状态变为 2，库存恢复。

### 5.5 数据恢复

所有联调产生的用户、订单、优惠券、商品、库存流水、上传图片均通过最终数据库重置清除：

- 数据库版本 V9；
- 干净演示数据为 4 用户、8 订单、7 商品、7 分类、14 商品图片、4 评价、3 优惠券；
- MySQL、后端和 Vite 开发服务器在本阶段结束时均已停止。

## 6. 启动与复现

项目根目录说明见 [README](../README.md)，完整按钮式步骤：

```powershell
# 1. 启动数据库
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\mysql\start.ps1

# 2. 启动后端
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\backend\mvn.ps1 spring-boot:run

# 3. 新终端启动前端
cd frontend
npm install
npm run dev
```

访问：

- 商城：<http://127.0.0.1:5173>
- Swagger：<http://127.0.0.1:8080/swagger-ui.html>
- 健康检查：<http://127.0.0.1:8080/actuator/health>

演示账号：管理员 `admin/123456`，买家 `zhangsan/123456`、`lisi/123456`、`wangwu/123456`。

## 7. 遗留说明

- 课程范围内没有真实支付、物流跟踪、退款审核、用户管理、管理员角色配置、收藏、积分、短信/找回密码等能力。
- JWT 仍为无状态方案，没有 refresh token、令牌黑名单或服务端登出；修改密码后旧 token 在过期前仍有效，前端在改密后主动退出要求重新登录。
- 图片存本地磁盘，没有对象存储、CDN 或病毒扫描；上传文件通过扩展名与文件头约束为图片格式。
- 新增业务模块主要依靠 API 集成与浏览器端到端验证；仓库保留的自动化单元测试仍为阶段 3 的 11 项认证/JWT 测试，阶段 2 的数据库验证文件保留在 `db/verify/phase2`。阶段 4 的临时联调脚本验证后已移除。
- Vite 生产构建有 chunk 体积提示（Element Plus、ECharts 体积较大），不影响本课程演示；如继续优化可按路由/组件拆分 vendor chunk。
