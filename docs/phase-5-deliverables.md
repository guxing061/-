# 阶段 5 交付物清单

阶段 5 的目标是完成测试并交付可验收、可启动、可演示的完整系统。交付物对应关系如下：

| 交付物 | 文件/位置 | 内容 |
|---|---|---|
| 启动与部署说明 | [deployment-guide.md](deployment-guide.md)；[README](../README.md) | 环境、初始化、迁移、三端启动、jar 运行、前端构建、Nginx 部署示例、停止、排错和安全建议 |
| 数据库设计说明 | [database-design.md](database-design.md)；[db/baseline/shop_db.sql](../db/baseline/shop_db.sql)；[db/migrations](../db/migrations) | ER 关系、14 张表、视图、触发器、8 个存储过程、状态机、事务和迁移历史 |
| 接口文档 | [api-documentation.md](api-documentation.md)；[openapi.json](openapi.json)；[后端说明](../backend/README.md) | 统一约定、认证、全部接口清单、请求/响应示例、错误码和安全规则 |
| 测试账号 | [test-accounts.md](test-accounts.md) | 预置管理员/买家账号、密码升级说明、临时测试账号规则 |
| 测试报告 | [phase-5-test-report.md](phase-5-test-report.md)；[docs/test-results](test-results) | 环境、6 类测试结果、缺陷与修复、构建、最终数据状态、限制 |
| 演示流程 | [demo-script.md](demo-script.md) | 答辩前准备、游客浏览、买家交易、后台处理、评价、可选扩展和收尾 |
| 自动化测试源码 | [tests/README.md](../tests/README.md)；[tests/api_integration_test.py](../tests/api_integration_test.py)；[tests/permission_security_test.py](../tests/permission_security_test.py)；[frontend/e2e/smoke.mjs](../frontend/e2e/smoke.mjs) | 接口集成、权限安全、浏览器 E2E 测试及运行说明 |
| 数据库验证 | [db/verify/phase2](../db/verify/phase2) | 功能检查 SQL、32 项 MySQL 并发检查 |
| 界面截图 | [docs/phase-4-screenshots](phase-4-screenshots) | 干净演示数据下的商城首页与管理后台看板 |
| 构建产物 | `backend/target/shopping-backend-0.1.0-SNAPSHOT.jar`；`frontend/dist` | 后端可执行 jar；前端生产构建产物（`dist` 不进入版本控制） |

## 最终状态

- 数据库：MySQL 8.0.45，Flyway 版本 9，干净演示数据（4 用户、8 订单、7 商品、7 分类、14 图片）。
- 服务：MySQL、后端、Vite 均已停止；需要时按启动说明启动。
- 测试：后端单元测试 11/11，数据库功能检查通过，真实 MySQL 并发 32/32，接口集成 114/114，权限安全 75/75，浏览器 E2E 10 个步骤通过。
