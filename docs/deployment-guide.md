# 启动与部署说明

> 本文档描述通用的本机开发/自建服务器部署流程。本项目当前已部署的阿里云实例、访问地址和运维命令见 [云服务器部署记录](cloud-deployment.md)。

## 1. 系统组成

系统由三个部分组成：

| 组件 | 默认地址 | 说明 |
|---|---|---|
| MySQL 8.0.45 | `127.0.0.1:3307` | 数据库 `shopping_system` |
| Spring Boot 后端 | `http://127.0.0.1:8080` | REST API、图片静态访问、定时任务 |
| Vue 3 前端 | `http://127.0.0.1:5173` | Vite 开发服务器 |

前后端是独立进程；Vite 开发服务器通过代理把 `/api` 和 `/uploads` 转发到后端。生产部署可以由 Nginx 等 Web 服务器承担同样的转发和前端静态文件服务。

## 2. 前置条件

### 2.1 本地演示环境

- Windows 10/11，PowerShell 5.1 或更高
- Java 17（当前验证版本 17.0.4）
- Node.js 20 或更高（当前验证版本 24.14），npm 11
- 项目内 MySQL 8.0.45 免安装工具位于 `.tools/mysql-8.0.45-winx64`
- 项目内 Maven 位于 `.tools/apache-maven-3.9.16`，使用 `scripts/backend/mvn.ps1` 调用

不需要单独安装 MySQL 或 Maven；脚本和 `.tools` 已经提供。

### 2.2 环境变量

开发配置来自项目根目录 `.env`（已被 `.gitignore` 忽略）。首次准备时复制 `.env.example`：

```powershell
Copy-Item .env.example .env
```

按实际环境修改数据库密码、JWT 密钥等。必须设置 `JWT_SECRET`，且至少 32 字节。数据库 root 密码、应用账号密码、JWT 密钥不要提交到版本库。

`.env.example` 中的默认示例值仅用于本机开发；真实部署必须更换。

## 3. 首次初始化数据库

如果 `var/mysql` 尚未初始化，在项目根目录执行：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\mysql\init.ps1
```

该脚本会：

1. 初始化 MySQL 数据目录；
2. 启动 MySQL，设置 root 密码；
3. 导入不可变基线 `db/baseline/shop_db.sql`；
4. 创建最小权限应用账号 `shop_app`；
5. 执行 Flyway 迁移。

如果数据目录已经存在，脚本会拒绝覆盖并退出。当前工作区已经有 V9 数据目录，日常只需启动：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\mysql\start.ps1
```

需要恢复演示数据时执行（**会清空数据库**，仅用于开发/演示环境）：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\mysql\reset-database.ps1 -Force
```

数据库迁移由 Flyway CLI 管理，当前版本链为 V1（原始基线）+ V2~V9。后端启动时**不会自动执行迁移**，这是为了让 `shop_app` 账号不拥有 DDL 权限。迁移入口：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\mysql\migrate.ps1
```

## 4. 开发/演示启动

建议打开三个终端，分别在项目根目录执行（前端终端可进入 `frontend`）：

```powershell
# 终端 1：数据库
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\mysql\start.ps1

# 终端 2：后端
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\backend\mvn.ps1 spring-boot:run

# 终端 3：前端
cd frontend
npm install
npm run dev
```

前端依赖若已在 `frontend/node_modules` 中，可以跳过 `npm install`。

访问地址：

- 商城：<http://127.0.0.1:5173>
- Swagger UI：<http://127.0.0.1:8080/swagger-ui.html>
- OpenAPI JSON：<http://127.0.0.1:8080/v3/api-docs>
- 健康检查：<http://127.0.0.1:8080/actuator/health>

后端启动成功后可先用健康检查确认。若使用自动化工具或 CI 执行 PowerShell，请保证后台 MySQL 进程在测试期间存活。

## 5. 使用 jar 运行后端

构建：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\backend\mvn.ps1 package
```

从项目根目录运行（保证 `.env` 和 `uploads` 相对路径正确）：

```powershell
java -jar backend\target\shopping-backend-0.1.0-SNAPSHOT.jar
```

`spring-boot:run` 和后端 Maven 插件已把工作目录设置为项目根目录。上传图片默认写入项目根目录的 `uploads/`；如果从其他目录直接启动 jar，`app.upload.dir` 会相对该启动目录解析，可能导致图片访问路径与项目不一致。

## 6. 前端构建与生产部署

### 6.1 构建

```powershell
cd frontend
npm run typecheck
npm run build
```

产物位于 `frontend/dist`。`npm run preview` 会在 4173 端口预览，并且与开发服务器一样配置了 `/api`、`/uploads` 代理，适合演示；不建议把 Vite preview 直接当作公网生产服务器。

### 6.2 同源静态部署（推荐）

推荐由一个 Web 服务器同时提供 `frontend/dist` 和对后端的反向代理，使浏览器只访问一个来源。示例 Nginx 配置（Linux 路径按实际修改）：

```nginx
server {
    listen 80;
    server_name shop.example.com;

    root /opt/shopping-app/frontend/dist;
    index index.html;
    client_max_body_size 30m;

    location /api/ {
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }

    location /uploads/ {
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host $host;
    }

    location / {
        try_files $uri $uri/ /index.html;
    }
}
```

注意：

- `try_files` 必须回退到 `index.html`，否则 `/products`、`/orders` 等前端路由刷新会 404。
- 当前图片通过后端 `/uploads/**` 提供，因此生产环境应让后端继续托管 `uploads` 目录，或把该路径同步到静态文件服务；不能只把 `frontend/dist` 拷走。
- 如果前端和后端不在同一来源，需要设置 `APP_CORS_ALLOWED_ORIGINS`，并让前端代理地址指向后端。
- 生产环境建议 HTTPS、限制 Swagger UI/Actuator 公网暴露、更换默认密码和 JWT 密钥。

## 7. 配置参考

完整配置表见 [后端说明](../backend/README.md)。常用变量：

| 变量 | 说明 |
|---|---|
| `MYSQL_PORT` / `MYSQL_DATABASE` | 数据库端口/库名 |
| `MYSQL_APP_USER` / `MYSQL_APP_PASSWORD` | 后端使用的最小权限账号 |
| `JWT_SECRET` | JWT 签名密钥，至少 32 字节，无默认值 |
| `JWT_EXPIRES_MINUTES` | 令牌有效期，默认 720 分钟 |
| `SERVER_PORT` | 后端端口，默认 8080 |
| `APP_CORS_ALLOWED_ORIGINS` | 允许的前端来源，逗号分隔 |
| `ORDER_PAYMENT_TIMEOUT_MINUTES` | 订单支付时限，默认 30 分钟 |
| `APP_UPLOAD_DIR` | 图片上传根目录，默认 `./uploads` |
| `MAINTENANCE_SCAN_MS` / `MAINTENANCE_INITIAL_DELAY_MS` | 定时维护间隔和首轮延迟 |

前端默认代理到 `http://127.0.0.1:8080`，配置在 `frontend/vite.config.ts` 的 `server.proxy` 和 `preview.proxy` 中。

## 8. 停止与清理

```powershell
# 停止前端/后端：在对应终端按 Ctrl+C

# 停止数据库
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\mysql\stop.ps1
```

演示或测试后需要恢复干净数据：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\mysql\reset-database.ps1 -Force
```

提交或备份前，确认：

- `.env` 不被提交；
- 数据库已恢复到期望的版本（当前 V9）；
- 浏览器端临时注册的用户和订单已通过重置清除；
- 后端和前端进程已停止，MySQL 已按需要停止。

## 9. 启动后验证

```powershell
# 后端健康检查
(Invoke-WebRequest http://127.0.0.1:8080/actuator/health -UseBasicParsing).Content

# 数据库迁移状态
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\mysql\migrate.ps1 -InfoOnly

# 自动化测试（服务启动后）
python tests\api_integration_test.py
python tests\permission_security_test.py

# 浏览器端到端（需要 Chrome/Edge 和 Vite 开发服务器）
cd frontend
npm run test:e2e
```

阶段 5 测试说明见 [tests/README.md](../tests/README.md)，完整结果见 [阶段 5 测试报告](phase-5-test-report.md)。

## 10. 常见问题

| 现象 | 排查方向 |
|---|---|
| 后端启动时数据库连接失败 | MySQL 是否启动、端口是否为 3307、`.env` 中账号密码是否正确 |
| 启动时报缺少 `JWT_SECRET` | `.env` 是否存在且包含至少 32 字节的 `JWT_SECRET` |
| 前端页面 API 404 | 后端是否运行在 8080，Vite `server.proxy` 是否生效 |
| 登录后刷新或直接访问子路由 404 | 生产 Web 服务器是否配置 SPA 回退；开发环境使用 Vite 即可 |
| 图片地址 404 | 是否从项目根目录启动后端；`uploads/products/seed/` 是否存在；`APP_UPLOAD_DIR` 是否正确 |
| `npm install`/构建出现 `EPERM ... spawn` | 当前执行环境限制了逐级子进程；在普通本机终端重试，或给自动化环境授予必要权限 |
| 上传超过 5 MB 返回 413 | 这是预期行为，单张图片上限为 5 MB |
| 测试后登录不上之前的测试用户 | 测试脚本会创建临时账号，演示前已用 `reset-database.ps1` 清空测试数据 |

## 11. 生产安全建议

- 修改 `.env.example` 中的默认数据库密码和演示账号密码；设置真实随机 JWT 密钥。
- 通过 HTTPS 暴露系统；使用反向代理限制请求体大小和访问频率。
- 只为后端应用账号分配 DML/EXECUTE 权限，继续通过迁移账号执行 DDL。
- 定期备份 `shopping_system` 和 `uploads/`；上传目录不要允许执行脚本。
- 生产环境关闭或限制 Swagger UI/Actuator，按需配置日志轮转。
- 当前图片没有对象存储、CDN 或病毒扫描；公网部署时应增加相应能力。
