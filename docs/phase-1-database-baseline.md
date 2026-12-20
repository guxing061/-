# 阶段 1：数据库环境与基线验证

- 日期：2026-12-16
- 状态：完成
- 范围：数据库环境、原始 SQL 基线导入与验证、运行账号、迁移规范。未编写业务页面或业务接口。

## 1. 环境调整

原计划使用 Docker 运行 MySQL 8.0.29。实际执行时遇到两个问题：

1. Docker Desktop 无法启动。日志显示 Windows 的“虚拟机平台”功能未启用，Docker 引擎在启动后立即停止。
2. 官方已撤下 MySQL 8.0.29 的安装包；该版本存在 InnoDB 增加列后数据被错误解释的严重问题，官方建议升级到 8.0.30 或更高版本。

经确认后改用免安装版 MySQL。最终版本为 MySQL 8.0.45，仍属于 8.0 系列，兼容原 SQL 使用的视图、触发器、存储过程、JSON 和窗口函数。

## 2. 已搭建的数据库环境

| 项目 | 值 |
|---|---|
| MySQL 版本 | 8.0.45 Community Server |
| 安装位置 | `.tools/mysql-8.0.45-winx64` |
| 数据目录 | `var/mysql/data` |
| 配置文件 | `var/mysql/my.ini`（由脚本生成） |
| 错误日志 | `var/mysql/log/mysqld.err` |
| 监听地址 | `127.0.0.1:3307` |
| 字符集 | `utf8mb4` / `utf8mb4_general_ci` |
| 时区 | `+08:00` |
| 数据库名 | `shopping_system` |

MySQL 压缩包来源：

- `https://cdn.mysql.com/Downloads/MySQL-8.0/mysql-8.0.45-winx64.zip`
- 大小：244,914,394 字节
- MD5：`b9f487276578ab1d1675b30952a5220f`（与官方 `.md5` 文件一致）
- ZIP SHA-256：`3de8effe49cd427942ade672d5f8b3517751e1df52a915b038790a9e093cb150`

MySQL 的 `.tools`、`var` 目录和真实凭据 `.env` 已加入 `.gitignore`。`.env.example` 提供本机开发用的默认值。

## 3. 运行方式

在项目根目录使用 Windows PowerShell 执行。脚本需要绕过本机执行策略限制：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\mysql\start.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\mysql\stop.ps1
```

重新加载原始基线（会删除并重建 `shopping_system`，只能用于开发环境）：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\mysql\load-baseline.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\mysql\load-baseline.ps1 -Force
```

完整重新初始化需要先停止 MySQL，再删除 `var\mysql`，然后执行：

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\mysql\init.ps1
```

`init.ps1` 会初始化数据目录、设置 root 密码、导入原始基线、创建应用账号并执行 Flyway 迁移。数据库连接凭据在 `.env` 中，初始值也记录在 `.env.example`。

脚本文件：

- `scripts/mysql/common.ps1`：读取 `.env`、解析路径、启动/停止和进程检测。
- `scripts/mysql/init.ps1`：首次初始化。
- `scripts/mysql/start.ps1` / `stop.ps1`：启动和停止。
- `scripts/mysql/load-baseline.ps1`：重新加载原始基线。
- `scripts/mysql/configure-app-user.ps1`：创建/更新应用账号和权限。
- `scripts/mysql/migrate.ps1`：调用 Flyway 应用或查看数据库迁移。
- `scripts/mysql/reset-database.ps1`：删除重建数据库并重新应用全部迁移。

说明：本次验证通过 Windows PowerShell 5.1 执行通过。若通过自动化工具调用脚本，请确保执行期间启动的 `mysqld` 进程没有被工具会话提前回收。

## 4. 基线导入结果

原始 `shop_db.sql` 已复制为不可变基线 `db/baseline/shop_db.sql`，原文件仍保留在项目根目录。

- 原始文件 SHA-256：`41af9a89e8de19c946bde0013ae8762b02c12c4a5fc7a5abcd0fd5886ef70667`
- 导入位置：`shopping_system`
- 导入方式：`scripts/mysql/load-baseline.ps1`，由 `init.ps1` 自动调用

对象清单：

| 对象类型 | 数量 |
|---|---:|
| 业务表 | 13 |
| 视图 | 2 |
| 触发器 | 2 |
| 存储过程 | 5 |

初始数据量：

| 表 | 行数 | 表 | 行数 |
|---|---:|---|---:|
| `user` | 3 | `coupon` | 3 |
| `address` | 3 | `user_coupon` | 4 |
| `category` | 6 | `orders` | 6 |
| `product` | 7 | `order_item` | 9 |
| `sku` | 11 | `payment` | 5 |
| `cart_item` | 3 | `review` | 3 |
| `stock_log` | 2 |  |  |

验证脚本：

- `db/verify/01-inventory.sql`：只读对象清单和行数检查。
- `db/verify/02-baseline-behavior.sql`：会修改数据的基线行为检查，运行后必须重新加载基线。
- `db/verify/03-app-user-smoke.sql`：用应用账号验证查询、视图和存储过程执行权限。

## 5. 基线行为验证

以下结果基于 2026-12-16 的原始基线和演示数据，均已实际运行：

| 检查 | 实际结果 |
|---|---|
| S0 历史订单使用的券状态 | 订单 1 使用 `uc_id=2`、订单 3 使用 `uc_id=4`，对应 `user_coupon.status` 仍为 0（未使用），数据不一致 |
| S1 正常用券下单 | 成功，应付 6748.00 元；SKU 1 库存 50→49，SKU 4 库存 100→99，券 1 变为已使用 |
| S2 JSON 中重复 SKU | 两个 `sku_id=10` 各买 1 件，库存充足但返回“并发下单导致库存不足”，订单失败，库存未变 |
| S3 库存流水关联 | 先手动补货 5 件产生一条 `order_id=NULL` 的流水，再下单 1 件；两条流水（+5 和 -1）都被关联到新订单，补货流水被误认领 |
| S4 下架商品下单 | 将商品 2 下架后，直接调用存储过程仍成功下单，未校验商品上架状态 |
| S5 库存不足回滚 | 购买 10 件库存为 2 的 SKU，返回库存不足；库存仍为 2，订单数不变 |
| S6 过期优惠券 | 使用已过期的券 3 下单被拒绝，库存和订单均无变化 |
| S7 取消订单 | 库存恢复；优惠券状态仍为 1（未返还）；取消产生的回补流水 `order_id` 为空 |
| S8 重复评价 | 对已完成订单 2 的 SKU 5 再次插入评价成功，同一订单同一商品评价数变为 2 |
| S9 正常支付/发货/确认收货 | 订单状态依次变为 2→3→4，生成支付记录，流程正常 |

结论：

- 原有的 13 表、2 视图、2 触发器、5 存储过程均能在 MySQL 8.0.45 导入并执行。
- S1、S5、S6、S9 验证了原 SQL 的主要正常流程和库存不足回滚可以工作。
- S2、S3、S4、S7、S8 以及 S0 复现了阶段 0 中预判的问题，必须在阶段 2 修复。

其余未在本阶段通过并发脚本复现的问题（同一张券并发核销、支付与取消竞争、未支付订单长期占用库存、退款和图片能力缺失等）已按阶段 0 的修复范围记录，阶段 2 需要通过并发测试覆盖。

## 6. 应用账号与权限

- 管理员/迁移账号：`root`，仅本机使用，用于建库和后续迁移。
- 应用账号：`shop_app`，已创建 `@127.0.0.1` 和 `@localhost` 两个主机条目。
- 应用账号权限：仅 `shopping_system.*` 上的 `SELECT`、`INSERT`、`UPDATE`、`DELETE`、`EXECUTE`。
- 已实际验证：应用账号可读取业务表、视图和调用存储过程；执行 `CREATE TABLE` 被拒绝。
- 账号密码在 `.env` 中维护；`.env` 不进入版本控制。

## 7. 版本化数据库变更

- 阶段 1 确定了使用 Flyway 管理数据库变更并建立了迁移目录与规范；当时尚未接入执行器。
- 阶段 2 已接入 Flyway 11.8.2 CLI，原始基线作为版本 1；截至阶段 4，迁移链为 V2~V9，执行入口为 `scripts/mysql/migrate.ps1`。
- 迁移规则、当前版本链和常用命令见 `db/migrations/README.md`，阶段 2 的变更与验证结果见阶段 2 文档。

## 8. 当前状态与下一步

- 阶段 1 结束时曾重新加载干净基线，当时数据状态为原始演示数据（订单 6 条、已用券 0 条、库存流水 2 条）；阶段 2 已在此基线上应用修复和演示数据扩充，最新状态见阶段 2 文档。
- 阶段 1 结束时数据库处于停止状态；需要时执行 `scripts/mysql/start.ps1`。
- 阶段 2 将从数据库修复开始：处理事务和并发一致性、下架校验、库存流水、优惠券返还、评价唯一约束、种子数据，以及阶段 0 约定的商品图片和退款扩展。

## 9. 参考

- MySQL 8.0.29 发布说明（说明该版本已撤下并要求升级）：<https://dev.mysql.com/doc/relnotes/mysql/8.0/en/news-8-0-29.html>
- MySQL 8.0.45 Windows ZIP 下载地址：<https://cdn.mysql.com/Downloads/MySQL-8.0/mysql-8.0.45-winx64.zip>

## 10. 后续阶段补充

- 阶段 4 新增 `V9__category_leaf_and_demo_images.sql`，当前数据库版本为 9，商品图片种子数据 14 条。
- 阶段 4 已完成全部业务接口与 Vue 3 前端，状态见 `docs/phase-4-frontend-integration.md`。
