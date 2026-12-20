# 阶段 3：后端基础与认证

- 日期：2026-12-16
- 状态：完成
- 范围：Spring Boot 后端骨架、数据源、统一响应和异常、JWT 安全、注册登录、旧密码升级、接口文档。尚未实现商品、购物车、订单等业务接口，也未开始前端。

## 1. 技术选型与工程骨架

- Java 17
- Spring Boot 3.5.16
- Spring Security、Spring Validation、Spring Web
- Spring JDBC `JdbcClient`
- MySQL Connector/J（MySQL 8.0.45）
- JJWT 0.12.7
- springdoc-openapi 2.8.17
- Maven 3.9.16

工程位于 `backend/`，主类为 `com.shopping.ShoppingBackendApplication`。

数据访问采用 Spring JDBC `JdbcClient`，没有引入有状态 ORM；业务 SQL 可以显式控制，也便于后续直接调用 MySQL 存储过程。Maven 和依赖缓存位于项目 `.tools` 目录，另提供 `scripts/backend/mvn.ps1` 作为本机 Maven 调用入口。

## 2. 配置与数据源

- 数据源使用最小权限应用账号 `shop_app`，连接 `127.0.0.1:3307/shopping_system`。
- 通过 `spring.config.import` 把项目根目录 `.env` 作为 properties 加载，同时也兼容 `./.env`。
- 数据库密码、JWT 密钥等不写死在 Java 代码或 `application.yml` 中；缺少 `JWT_SECRET` 时启动失败。
- JWT 密钥长度至少 32 字节；本机 `.env` 中已生成高强度开发密钥。
- **后端不自动执行数据库迁移**：Flyway 继续通过 `scripts/mysql/migrate.ps1` 单独运行，后端只使用 `shop_app` 的 DML/EXECUTE 权限，不持有 DDL 权限。
- HikariCP 连接池、优雅停机和基础 Actuator 健康检查已配置。
- CORS 默认允许 `http://localhost:5173` 和 `http://127.0.0.1:5173`，后续前端开发服务器可以直接联调。

## 3. 统一接口约定

所有业务接口统一返回：

```json
{
  "success": true,
  "code": "OK",
  "message": "登录成功",
  "data": {},
  "timestamp": "2026-12-16T04:00:00Z"
}
```

已处理的错误类别：

| HTTP | 业务码 | 场景 |
|---|---|---|
| 400 | `VALIDATION_ERROR` | 参数校验失败，`data` 返回字段错误映射 |
| 400 | `REQUEST_BODY_INVALID` | 请求体 JSON 无法解析 |
| 401 | `UNAUTHORIZED` | 未登录、JWT 无效或过期 |
| 401 | `INVALID_CREDENTIALS` | 登录用户名或密码错误 |
| 403 | `FORBIDDEN` | 无权限 |
| 404 | `NOT_FOUND` | 资源或接口不存在 |
| 405 | `METHOD_NOT_ALLOWED` | 请求方法不支持 |
| 409 | `CONFLICT` | 业务冲突（如用户名已存在） |
| 409 | `DATA_CONFLICT` | 数据库约束冲突 |
| 500 | `INTERNAL_ERROR` | 未预期异常；记录服务日志，不返回数据库原始错误 |

安全过滤器链产生的 401/403 也使用同样的 JSON 结构。

## 4. 认证与安全

已实现接口：

| 方法 | 路径 | 访问要求 | 说明 |
|---|---|---|---|
| POST | `/api/auth/register` | 公开 | 创建买家账号，返回 JWT |
| POST | `/api/auth/login` | 公开 | 登录并返回 JWT，旧 SHA2 密码自动升级 |
| GET | `/api/auth/me` | 需要登录 | 返回当前用户资料 |

实现要点：

- 注册接口只能创建 `role=0` 的买家；管理员来自预置数据，不能通过公开注册创建。
- 新注册密码使用 BCrypt。
- 登录时识别 64 位十六进制 SHA2-256 旧密码，校验成功后立刻改写为 BCrypt；原演示账号 `zhangsan`、`admin` 已验证可以正常登录并升级。
- 登录失败统一返回“用户名或密码错误”，不区分用户是否存在。
- JWT 使用 HS 算法签名，claims 包含用户编号（subject）、用户名和角色；有效期由 `JWT_EXPIRES_MINUTES` 配置，默认 720 分钟。
- 无状态会话：不创建服务端 HttpSession、不使用 Cookie。
- `/api/admin/**` 已预置为仅 `ROLE_ADMIN` 可访问；其他 `/api/**` 默认需要认证；注册、登录、文档和健康检查公开。
- 当前不实现：refresh token、令牌黑名单、服务端登出、登录限流、修改密码后立即吊销旧令牌。登出由前端删除本地令牌实现。
- “当前用户”接口始终从数据库重新读取，不直接信任 JWT 中可能过期的用户资料。

## 5. 验证结果

### 5.1 单元测试

`mvn test` 共 **11 项测试全部通过**：

- BCrypt 匹配、SHA2 兼容校验、非法哈希拒绝；
- 旧 SHA2 登录后的 BCrypt 升级；
- BCrypt 登录不重复改写密码；
- 注册时密码哈希和买家角色写入；
- JWT 签发/解析、管理员和买家权限映射、无效令牌和过短密钥拒绝。

### 5.2 构建与运行

- `mvn package` 成功生成可执行 jar：`backend/target/shopping-backend-0.1.0-SNAPSHOT.jar`。
- 已分别通过 Maven `spring-boot:run`（包含 `scripts/backend/mvn.ps1` 入口）和 `java -jar` 启动验证。
- 启动时成功连接 MySQL；数据库连接池、健康检查和 OpenAPI 文档均可用。

### 5.3 HTTP 接口检查

使用真实运行中的后端执行了 24 项 HTTP 检查，全部通过：

- 健康检查返回 200；OpenAPI 文档公开可访问；
- 无令牌访问 `/api/auth/me` 返回统一格式的 401；
- 注册返回 201 和 Bearer token，使用 token 访问 `/api/auth/me` 成功；
- 重复用户名返回 409；无效注册参数返回 400 和字段错误映射；
- 手机号省略时允许注册，存储为 `NULL`；
- 旧演示买家登录成功，首次登录后数据库哈希从 64 位 SHA2 变为 60 位 BCrypt 哈希，第二次登录仍成功；
- 错误密码、不存在的用户返回 401；
- 管理员登录成功，返回 `role=1`；
- CORS 预检请求从 `http://localhost:5173` 发起时返回 200 和正确允许来源；
- 无效 JWT、损坏 JSON、空登录参数、管理员用户名非法注册、超长 UTF-8 密码、未知受保护路径均返回预期错误；
- Swagger/OpenAPI 与受保护接口路径行为符合配置。

验证过程中创建了临时测试用户，并触发了演示账号密码升级；结束时通过 `reset-database.ps1 -Force` 重建数据库，当前数据已恢复为阶段 2 的干净演示数据。

## 6. 遗留与下一步

- 后端当前没有商品、购物车、订单、地址、优惠券和管理后台业务接口。
- `server` 仅运行在 HTTP 本地开发模式；生产环境还需要反向代理、HTTPS、密钥管理、登录限流、令牌吊销策略等。
- Maven 依赖和仓库镜像目前使用本机 `.tools`；正式交付时可补充标准化的依赖缓存或构建说明。
- 当前提供 `springdoc` 在线文档，但还没有独立的后端接口文档文件；可在业务接口完成后导出或补充。
- 下一阶段进入业务垂直切片，建议从“账号资料与地址 + 商品分类/商品/SKU/图片浏览 + 管理端商品维护”开始，同时继续使用现有 JWT 安全基础。

## 7. 相关文件

- 后端说明：`backend/README.md`
- Maven 辅助入口：`scripts/backend/mvn.ps1`
- 后端源码：`backend/src/main/java/com/shopping`
- 单元测试：`backend/src/test/java/com/shopping`
- 本机数据库配置：项目根目录 `.env`（不进入版本控制）

## 8. 阶段 4 补充记录

- 本页记录的是阶段 3 的快照；阶段 4 已补齐地址、分类/商品/SKU/图片、购物车、优惠券、订单/支付/退款/评价、后台管理、库存流水和统计报表接口。
- 阶段 4 同时实现 Vue 3 买家端与管理后台，并新增 `V9__category_leaf_and_demo_images.sql`。
- 阶段 4 的变更、接口清单和验证结果见 `docs/phase-4-frontend-integration.md`；后端 README 已更新。
