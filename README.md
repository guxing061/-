# 拾光集市 · 课程设计购物系统

基于 **Spring Boot 3 + Vue 3 + MySQL 8** 的 Web 商城课程设计。当前代码包含完整的买家端、管理后台、后端业务接口、自动化测试，以及阶段 2 建立、阶段 4 补齐到 **V9** 的数据库迁移链；阶段 5 的测试与交付文档也已完成。

> 项目已部署到云服务器（Ubuntu 22.04 + MySQL 8 + Spring Boot + Nginx，V9 干净演示数据；公网地址已脱敏）。本机 `var/mysql` 中的数据同为 V9 干净演示数据，本机服务当前均已停止；下面的本地启动步骤仍可用于开发。云服务器部署记录见 [docs/cloud-deployment.md](docs/cloud-deployment.md)。

## 功能范围

- **游客**：浏览分类、搜索商品、查看商品详情与评价；登录或注册后参与交易。
- **买家**：注册登录、维护收货地址、购物车、领券中心、我的优惠券、下单、模拟支付、取消订单、已支付未发货订单的模拟退款、确认收货、已完成订单评价。
- **管理员**：分类新增/改名/删除、商品与上下架、规格与库存、商品图片与主图、优惠券模板与停止领取、订单查询与发货、评价查看、库存流水。
- **统计报表**：热销商品 Top 10、用户复购率、销售额与累计趋势（支持按日/按月），图表和表格展示。
- **约束**：分类最多两级，商品只能挂在二级分类下；分类有子分类/商品不可删除；有订单或库存流水的商品只能下架。

所有支付、退款均为课程演示流程，不接入真实支付渠道。

## 技术栈

| 层次 | 技术 |
|---|---|
| 后端 | Java 17、Spring Boot 3.5.16、Spring Web/Security/Validation、Spring JDBC `JdbcClient`、JJWT、springdoc-openapi |
| 数据库 | MySQL 8.0.45、Flyway CLI、14 张业务表、2 个视图、2 个触发器、8 个存储过程 |
| 前端 | Vue 3、TypeScript、Vite 6、Element Plus、Pinia、Vue Router、Axios、ECharts |
| 工具 | 本地 Maven 3.9.16、Node.js/npm、项目内 `.tools` 工具缓存 |

## 目录结构

```text
backend/                 Spring Boot 后端（API、存储过程调用、定时任务、图片存储）
frontend/                Vue 3 买家端与管理后台
db/
  baseline/              不可变原始基线
  migrations/            Flyway 迁移 V2~V9
  verify/                阶段 2 数据库行为与并发验证
docs/                    阶段 0~5 文档、测试结果与界面截图
scripts/
  mysql/                 数据库初始化、启动、停止、迁移、重置脚本
  backend/               Maven 调用入口
  data/                  演示图片生成脚本
tests/                   阶段 5 接口集成测试与权限安全测试脚本
uploads/products/seed/   演示商品图片（V9 种子数据引用）
var/, .tools/            本机运行数据与工具（不进入版本控制）
```

## 快速开始

环境：Windows PowerShell、Java 17、Node.js 20+（已验证 Node 24.14）、MySQL 免安装版已由阶段 1 脚本准备。

云服务器部署与运维命令（服务管理、数据库重置、备份、更新）见 [docs/cloud-deployment.md](docs/cloud-deployment.md)。

### 1. 启动数据库

当前 MySQL 已停止，直接启动即可：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\mysql\start.ps1
```

首次初始化数据目录时使用（会初始化 `var\mysql`，再导入基线并执行全部迁移）：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\mysql\init.ps1
```

需要恢复到干净演示数据时执行（会清空数据库，仅用于开发环境）：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\mysql\reset-database.ps1 -Force
```

数据库监听 `127.0.0.1:3307`，数据库名 `shopping_system`。连接凭据来自项目根目录 `.env`（不进入版本控制）。

### 2. 启动后端

在项目根目录执行：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\backend\mvn.ps1 spring-boot:run
```

也可以使用已构建的 jar（同样在项目根目录执行，使上传目录与 `.env` 路径正确）：

```powershell
java -jar backend\target\shopping-backend-0.1.0-SNAPSHOT.jar
```

后端地址：

- API 根地址：`http://127.0.0.1:8080`
- Swagger UI：`http://127.0.0.1:8080/swagger-ui.html`
- OpenAPI JSON：`http://127.0.0.1:8080/v3/api-docs`
- 健康检查：`http://127.0.0.1:8080/actuator/health`

后端**不在启动时自动迁移数据库**，这是为了保持 `shop_app` 账号没有 DDL 权限；迁移使用阶段 1/2 的 Flyway 脚本。当前迁移链到 V9。

### 3. 启动前端

```powershell
cd frontend
npm install
npm run dev
```

打开 <http://127.0.0.1:5173>。Vite 会把 `/api` 和 `/uploads` 代理到 `http://127.0.0.1:8080`。

常用命令：

```powershell
npm run typecheck   # vue-tsc --noEmit
npm run build       # 生产构建到 frontend/dist
npm run preview     # 预览构建结果
npm run test:e2e    # 浏览器端到端测试（需要先启动后端、Vite 和 Chrome/Edge）
```

如果 `npm install` 或构建时出现子进程被拦截的 `EPERM`，请在普通本机终端运行，或以有权限的终端重新执行；这是当前自动化执行环境的沙箱限制，不是项目代码问题。

### 4. 演示账号

| 角色 | 用户名 | 密码 |
|---|---|---|
| 管理员 | `admin` | `123456` |
| 买家 | `zhangsan` | `123456` |
| 买家 | `lisi` | `123456` |
| 买家 | `wangwu` | `123456` |

演示账号在原始基线中使用 SHA2-256 密码，首次登录成功后会自动升级为 BCrypt。管理员账号来自种子数据，买家可通过注册页注册新账号。以上账号仅用于本地演示，公网部署前请修改密码。

## 配置

复制 `.env.example` 为 `.env`（当前工作区已有一个本机 `.env`，不要提交或公开其中的密钥）。主要配置：

| 变量 | 说明 |
|---|---|
| `MYSQL_PORT` / `MYSQL_DATABASE` | 数据库端口/库名 |
| `MYSQL_APP_USER` / `MYSQL_APP_PASSWORD` | 后端最小权限应用账号 |
| `JWT_SECRET` | JWT 签名密钥（至少 32 字节，无默认值） |
| `JWT_EXPIRES_MINUTES` | JWT 有效期，默认 720 分钟 |
| `SERVER_PORT` | 后端端口，默认 8080 |
| `APP_CORS_ALLOWED_ORIGINS` | 允许的前端来源 |
| `ORDER_PAYMENT_TIMEOUT_MINUTES` | 订单支付时限，默认 30 分钟 |
| `APP_UPLOAD_DIR` | 图片根目录，默认 `./uploads`（以后端进程工作目录为基准） |

后端详细配置、接口清单和安全约定见 [backend/README.md](backend/README.md)。

## 验证

- 后端单元测试：`mvn test` 共 11 项全部通过；`mvn package` 成功生成可执行 jar。
- 前端 `npm run typecheck` 和 `npm run build` 均通过。
- 数据库功能检查：`functional_checks.sql` 的 14 个检查小节在干净 V9 库上执行通过。
- 真实 MySQL 并发检查：32/32 通过。
- 接口集成测试：114/114 通过。
- 权限与安全测试：75/75 通过。
- 浏览器端到端测试：10 个步骤通过，数据看板 ECharts 实际绘制，控制台和网络检查无错误。
- 测试中发现的上传异常、非法参数类型、错误 Content-Type 统一错误处理问题已修复并回归；完整结果见 [阶段 5 测试报告](docs/phase-5-test-report.md)。
- 订单支付时限与已支付未发货退款专项验证通过；最终数据库已恢复 V9 干净演示数据。

自动化测试说明见 [tests/README.md](tests/README.md)。测试会修改数据库，运行前后都需要重置。

## 文档

- [阶段 0：需求范围](docs/phase-0-scope.md)
- [阶段 1：数据库环境与基线](docs/phase-1-database-baseline.md)
- [阶段 2：数据库修复与验证](docs/phase-2-database-fixes.md)
- [阶段 3：后端基础与认证](docs/phase-3-backend-foundation.md)
- [阶段 4：后端补齐与前端联调](docs/phase-4-frontend-integration.md)（包含接口审计、实现清单、页面说明、验证结果和截图）
- [阶段 5：测试与交付报告](docs/phase-5-test-report.md)
- [阶段 5 交付物清单](docs/phase-5-deliverables.md)
- [云服务器部署记录](docs/cloud-deployment.md)

阶段 5 交付文档：

- [启动与部署说明](docs/deployment-guide.md)
- [数据库设计说明](docs/database-design.md)
- [接口文档](docs/api-documentation.md)
- [OpenAPI JSON](docs/openapi.json)
- [测试账号](docs/test-accounts.md)
- [答辩演示流程](docs/demo-script.md)
- [测试脚本说明](tests/README.md)

## 说明与限制

- 本系统为课程设计演示项目，支付、退款全部模拟，不接真实支付渠道。
- 管理员只有一个预置角色；不提供管理员账号管理、角色配置、用户封禁或用户管理页面。
- 退款仅由买家对“已支付且未发货”的订单自助模拟发起；管理员只查看和发货，不代退款、不审核。
- 图片保存在本地 `uploads/`，数据库保存相对地址；JPG/PNG/WebP，单张不超过 5 MB，每个商品最多 5 张。
- 不实现真实支付钱包、物流跟踪、退款审核、收藏、多商家、积分、短信、找回密码等超出范围的功能。
