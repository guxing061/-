# 阶段 5：测试与交付报告

- 日期：2026-12-16
- 状态：完成
- 范围：接口集成测试、真实 MySQL 并发测试、浏览器端到端测试、权限与安全测试，以及阶段 5 的交付文档。
- 依据：阶段 0 确认的需求基线、阶段 1~4 的实现，以及最初规划中的“第 5 阶段：测试与交付”。

## 1. 结论

阶段 5 的全部测试和交付物已完成，最终结果：

| 测试/检查 | 结果 |
|---|---|
| 后端单元测试 | 11/11 通过 |
| 数据库功能检查 | 14 个检查小节执行，退出码 0，无 SQL 错误 |
| 真实 MySQL 并发检查 | 32/32 通过 |
| 接口集成测试 | 114/114 通过 |
| 权限与安全测试 | 75/75 通过 |
| 浏览器端到端测试 | 10 个步骤通过，控制台和网络检查无错误 |
| 后端打包 | 成功生成可执行 jar |
| 前端类型检查与构建 | `vue-tsc` 与 `vite build` 均通过 |
| 最终数据库 | V9 干净演示数据 |
| 当前服务状态 | MySQL、后端、Vite 均已停止 |

测试过程中发现并修复了两类错误处理问题，详见第 9 节。修复后重新运行了相关测试和全量回归。

## 2. 测试环境

| 项目 | 值 |
|---|---|
| 操作系统 | Windows 11 / PowerShell 5.1 |
| 数据库 | MySQL 8.0.45，`127.0.0.1:3307`，库 `shopping_system` |
| Java | 17.0.4 |
| 后端 | Spring Boot 3.5.16，Spring JDBC，JWT |
| 前端 | Vue 3.5、Vite 6.4.6、Element Plus、Pinia、Vue Router、ECharts |
| Node / npm | 24.14.0 / 11.9.0 |
| 浏览器 | Google Chrome 158.0.8127.108（无头模式） |
| 迁移工具 | Flyway 11.8.2 CLI；基线脚本 1，增量 V2~V9 |
| 测试日期 | 2026-12-16 |

测试前通过 `scripts/mysql/reset-database.ps1 -Force` 重建数据库，测试后再次重建。后端通过 `scripts/backend/mvn.ps1 spring-boot:run` 运行，前端通过 `npm run dev` 运行在 5173 端口，后端在 8080 端口。

## 3. 测试资产

| 资产 | 说明 |
|---|---|
| [tests/api_integration_test.py](../tests/api_integration_test.py) | 114 项接口集成检查 |
| [tests/permission_security_test.py](../tests/permission_security_test.py) | 75 项权限与安全、上传安全检查 |
| [frontend/e2e/smoke.mjs](../frontend/e2e/smoke.mjs) | 浏览器端到端场景；通过 `npm run test:e2e` 执行 |
| [db/verify/phase2/functional_checks.sql](../db/verify/phase2/functional_checks.sql) | 数据库单会话功能检查 |
| [db/verify/phase2/ConcurrencyChecks.java](../db/verify/phase2/ConcurrencyChecks.java) | 真实 MySQL 并发检查 |
| [tests/README.md](../tests/README.md) | 前置条件、命令、测试数据和重置说明 |
| [docs/test-results](test-results) | 本次运行的原始日志 |

测试脚本使用演示账号 `admin`、`zhangsan` 并临时注册随机买家账号。临时账号、订单、优惠券和图片会在最终重置时清除，账号命名规则见 [测试账号](test-accounts.md)。

## 4. 数据库功能检查

在干净 V9 数据库上运行 `functional_checks.sql`，退出码 0，覆盖 14 个检查小节：

1. 重复 SKU 合并、优惠券使用、金额、库存和流水关联；
2. 支付、发货、确认收货及跨用户归属校验；
3. 已完成订单评价；
4. 领券、重复领券、待支付取消和优惠券返还；
5. 已支付未发货退款、退款后禁止发货；
6. 未支付超时关闭、库存回补和关闭后支付拦截；
7. 下架商品不可下单；
8. 手工补货流水不被订单误关联；
9. 空明细、负数数量、不存在 SKU、非本人地址、过期券、停止领取券、非法支付方式；
10. 跨用户取消、非法支付方式；
11. 优惠券过期处理过程；
12. 停止领取的优惠券不可领取；
13. 评价规则；
14. 商品名/规格改名后的订单快照和历史订单视图。

原始输出：[01-db-functional-checks.txt](test-results/01-db-functional-checks.txt)。

## 5. 真实 MySQL 并发测试

运行 `ConcurrencyChecks.java`（使用两个真实 JDBC 连接和外部行锁制造竞争），结果为 **32/32 通过**：

1. 同一持券并发下两笔订单：只有一单成功，库存只扣一次，券只核销一次；
2. 最后两件库存被并发购买：只有一单成功，库存归零不为负；
3. 同一订单并发支付：只生成一条支付记录；
4. 同一订单并发退款：只退一次，库存只回补一次；
5. 支付与取消竞争：最终状态、支付和库存保持一致；
6. 发货与退款竞争：只有一个动作成功；
7. 两个用户并发领取最后一张券：只有一人成功，仅一条持券记录。

原始输出：[02-db-concurrency-checks.txt](test-results/02-db-concurrency-checks.txt)。

## 6. 接口集成测试

`tests/api_integration_test.py` 共 **114 项检查全部通过**，主要覆盖：

- 健康检查和公开 OpenAPI 文档；
- 管理员/买家登录、注册、重复用户名、修改手机号、改密、旧密码失效；
- 分类树、顶级分类下方商品、关键词、价格排序、商品详情和种子图片静态访问；
- 地址新增、默认地址切换、编辑、删除后的默认回退和非法手机号；
- 领券、重复领券、停止领取后隐藏、已有持券仍可使用、其他买家不能领取停止领取的券；
- 购物车合并、数量修改、超过库存拒绝、下单后移除条目；
- 使用优惠券下单、金额计算、支付、重复支付拒绝、后台按订单筛选、发货、确认收货、评价、重复评价拒绝、评价 SKU 不在订单中拒绝；
- 待支付取消、已支付未发货退款、库存恢复、退款后禁止发货；
- 后台分类/商品/规格/图片上传/主图/删除；
- 被订单引用的商品不能删除、无订单商品可删除；
- 库存修改生成流水、后台优惠券 CRUD、评价查看、库存流水、热销/复购/按日/按月报表；
- 非法路径参数、非法分页参数、非法状态筛选、错误 Content-Type 和不合法 JSON 的统一错误响应。

原始输出：[03-api-integration.txt](test-results/03-api-integration.txt)。

## 7. 权限与安全测试

`tests/permission_security_test.py` 共 **75 项检查全部通过**，覆盖：

- 无 token 访问受保护接口返回 401；
- 非法 JWT 和篡改签名的 JWT 被拒绝；
- 注册时附加 `role`/`id` 不能创建管理员；修改资料不能改变用户名/角色；
- 买家访问 16 个后台读/写接口均返回 403；
- CORS 允许本地前端来源，拒绝恶意来源；
- 浏览器安全响应头存在；
- 带引号的搜索词、非法排序值、SQL 注入式账号输入不会造成异常；
- 买家 B 不能编辑、删除、设为默认买家 A 的地址，不能用 A 的地址下单；
- 买家 B 不能读取/支付/取消/确认/评价 A 的订单，订单状态保持不变；
- 买家 B 不能修改/删除 A 的购物车；
- 买家 B 不能使用 A 的优惠券，订单列表不暴露 A 的订单；
- 没有用户管理后台接口，也没有管理员代退款接口；
- 图片上传：买家被拒、非法扩展名、伪造图片、扩展名/内容不一致、缺失文件、超出 5 MB、超过 5 张、路径穿越式文件名均被正确处理；
- 无效上传不会留下图片记录，上传测试图片最终被清理。

原始输出：[04-permission-security.txt](test-results/04-permission-security.txt)。

## 8. 浏览器端到端测试

使用本机 Chrome 无头浏览器对运行中的真实前端和后端执行 `frontend/e2e/smoke.mjs`，10 个步骤全部通过：

1. 首页商品展示（干净数据下 7 个商品）；
2. 商品搜索“耳机”并进入详情；
3. 未登录访问 `/cart` 被路由守卫引导到登录页；
4. 注册买家并自动登录；
5. 新增收货地址；
6. 领取优惠券；
7. 加入购物车、勾选、进入结算、选择优惠券、提交订单并模拟支付；
8. 管理员登录，数据看板两个 ECharts canvas 实际绘制，访问商品/分类/优惠券/评价/库存流水页面，按订单号筛选并发货；
9. 买家确认收货、提交评价，订单标记已评价；买家访问 `/admin` 被重定向回首页；
10. 检查浏览器控制台、页面异常和 HTTP 响应，无错误。

原始输出：[05-e2e.txt](test-results/05-e2e.txt)。测试截图在每次运行时生成到 `frontend/e2e/artifacts/`（已在 `.gitignore` 中）。

## 9. 缺陷发现与修复

### 9.1 上传错误处理

- **现象**：不安全/不完整的上传请求触发 Spring 异常，最初被通用 `Exception` 处理器映射为 500 `INTERNAL_ERROR`：
  - 缺失 `file` 分部的 multipart 请求；
  - 超过 5 MB 的上传文件。
- **修复**：
  - 在 `GlobalExceptionHandler` 中增加 `MaxUploadSizeExceededException`、`MissingServletRequestPartException`、`MultipartException` 等处理；
  - 超大文件返回 413 `UPLOAD_TOO_LARGE`，缺失文件/格式错误返回 400，并使用统一 `ApiResponse`；
  - `ImageStorageService` 的大小错误也使用 413/`UPLOAD_TOO_LARGE`。
- **回归**：安全测试从 73/75 变为 75/75；合法上传、数量上限、路径穿越文件名测试继续通过。

### 9.2 参数格式错误和错误 Content-Type

- **现象**：非数字路径参数（如 `/api/products/abc`）、非数字分页/筛选参数、非 JSON Content-Type 请求最初返回 500，而不是统一的 4xx 错误。
- **修复**：在 `GlobalExceptionHandler` 中增加 `MethodArgumentTypeMismatchException`、`HttpMediaTypeNotSupportedException`、`HttpMediaTypeNotAcceptableException`、`MissingServletRequestParameterException` 等处理；分别返回 400/415/406 的 `ApiResponse`。
- **回归**：接口集成测试增加 5 项异常请求检查，最终 114/114 通过。

修复后重新执行了数据库功能检查、并发检查、接口集成检查、安全检查、浏览器端到端检查和构建测试，全部通过。

## 10. 构建、单元测试与回归

- 后端 `mvn test`：11 项测试全部通过（AuthServiceTest 4、PasswordServiceTest 4、JwtServiceTest 3）。
- 后端 `mvn package`：生成 `backend/target/shopping-backend-0.1.0-SNAPSHOT.jar`。
- 前端 `npm run typecheck`：通过。
- 前端 `npm run build`：通过；存在 Element Plus/ECharts 打包体积超过 500 kB 的警告，不影响运行。
- 阶段 5 的浏览器测试依赖 `playwright-core@1.66.0`，已作为前端开发依赖写入 `package.json` 和 `package-lock.json`。
- 最终检查结果：
  - [06-backend-tests-and-package.txt](test-results/06-backend-tests-and-package.txt)
  - [07-frontend-typecheck-and-build.txt](test-results/07-frontend-typecheck-and-build.txt)

## 11. 最终数据与服务状态

测试全部结束后重新执行了数据库重置：

| 表/项目 | 数量 |
|---|---:|
| `flyway_schema_history` 最大版本 | 9 |
| `user` | 4 |
| `address` | 4 |
| `category` | 7 |
| `product` | 7 |
| `sku` | 11 |
| `product_image` | 14 |
| `cart_item` | 3 |
| `coupon` | 3 |
| `user_coupon` | 5 |
| `orders` | 8 |
| `order_item` | 11 |
| `payment` | 7 |
| `review` | 4 |
| `stock_log` | 5 |

记录：[08-final-clean-database.txt](test-results/08-final-clean-database.txt)。

当前 MySQL、后端和 Vite 均已停止；数据库处于 V9 干净演示状态。

## 12. 阶段 5 交付物

完整索引见 [阶段 5 交付物清单](phase-5-deliverables.md)，包括：

- [启动与部署说明](deployment-guide.md)
- [数据库设计说明](database-design.md)
- [接口文档](api-documentation.md)
- [OpenAPI JSON](openapi.json)
- [测试账号](test-accounts.md)
- [答辩演示流程](demo-script.md)
- 本测试报告及测试原始日志
- [测试脚本说明](../tests/README.md)

## 13. 测试限制

- 后端保留的自动化单元测试仍以认证/JWT 为主；新增业务模块由接口集成、权限安全、数据库并发和浏览器脚本覆盖。
- 数据库功能检查和并发检查会直接修改数据，每次运行前后都需要重置。
- 浏览器测试以本机 Chrome 无头模式执行；未在 Firefox/Safari 或多移动设备上做兼容性测试。
- 没有进行压力/容量测试，并发测试针对业务正确性而非吞吐量。
- 支付、退款、余额均为模拟流程；没有真实支付回调、退款审核、物流跟踪、短信或对象存储。
