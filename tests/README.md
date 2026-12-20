# 阶段 5 测试脚本

这些脚本验证数据库存储过程、后端 API、权限安全和真实浏览器流程。除前端 `test:e2e` 外，脚本只需要 Python 3.10+ 标准库。

> 所有接口测试、并发测试和浏览器测试都会修改数据库。每次运行前先重建干净数据库，结束后再执行一次重建，恢复最终演示状态。

## 共同前置条件

1. 启动 MySQL 并重建干净 V9 数据库：

   ```powershell
   powershell -NoProfile -ExecutionPolicy Bypass -File scripts\mysql\reset-database.ps1 -Force
   ```

2. 启动后端：

   ```powershell
   powershell -NoProfile -ExecutionPolicy Bypass -File scripts\backend\mvn.ps1 spring-boot:run
   ```

3. 浏览器测试还需要启动 Vite 开发服务器：

   ```powershell
   cd frontend
   npm install
   npm run dev
   ```

默认后端地址为 `http://127.0.0.1:8080`，默认前端地址为 `http://127.0.0.1:5173`。可通过环境变量 `API_BASE`、`FRONTEND_URL` 修改。

## 脚本

### 1. 数据库功能检查

在项目根目录执行，用 `root` 和 `.env` 中的密码连接 MySQL：

```powershell
$env:MYSQL_PWD = "<root-password>"
& ".tools\mysql-8.0.45-winx64\bin\mysql.exe" --protocol=TCP --host=127.0.0.1 --port=3307 --user=root --default-character-set=utf8mb4 shopping_system --execute="source db/verify/phase2/functional_checks.sql"
```

覆盖下单、支付、发货、确认、评价、领券、取消、退款、超时、下架、库存流水和快照。需要干净的 V9 数据库。

### 2. 真实 MySQL 并发检查

需要重置后的数据库（特别是 SKU 11 库存为 2、`user_coupon.uc_id=1` 未使用）：

```powershell
java -Dfile.encoding=UTF-8 -cp ".tools\flyway-11.8.2\drivers\mysql-connector-j-8.4.0.jar" `
  "db\verify\phase2\ConcurrencyChecks.java" `
  "jdbc:mysql://127.0.0.1:3307/shopping_system?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai" `
  shop_app "<application-password>"
```

共 32 项并发检查：并发用券、超卖、重复支付、重复退款、支付与取消竞争、发货与退款竞争、最后一张券并发领取。

### 3. 接口集成测试

后端运行时执行：

```powershell
python tests\api_integration_test.py
```

覆盖认证、公开商品、地址、优惠券、购物车、订单支付/发货/确认/取消/退款、评价、后台分类/商品/规格/图片/优惠券、库存流水、报表和异常参数处理，共 114 项检查。

### 4. 权限与安全测试

后端运行时执行：

```powershell
python tests\permission_security_test.py
```

覆盖无 token、非法/篡改 JWT、买家越权访问后台、注册/资料修改提权、跨用户地址/购物车/订单/优惠券访问、CORS、安全响应头、SQL 注入式输入、上传类型/大小/文件头/数量限制等，共 75 项检查。

### 5. 浏览器端到端测试

需要后端、Vite 开发服务器和本机 Chrome 或 Edge。脚本会自动在 Windows 常见安装路径中查找浏览器，也可以设置 `CHROME_PATH`：

```powershell
cd frontend
npm run test:e2e
```

场景包括：首页、搜索、商品详情、未登录购物车跳转登录、买家注册、地址、领券、购物车、带券结算、模拟支付、后台看板及列表、发货、买家确认收货、评价和买家访问 `/admin` 被拦截。每一步截图默认保存在 `frontend/e2e/artifacts/`（已在 `.gitignore` 中）。

## 结果记录

本次阶段 5 的原始运行输出保存在 `docs/test-results/`，汇总见 [阶段 5 测试报告](../docs/phase-5-test-report.md)。
