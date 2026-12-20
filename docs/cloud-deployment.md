# 云服务器部署说明（脱敏版）

> 本文已去除公网 IP、SSH 私钥路径与实例购买信息，仅保留部署结构与运维思路。

## 1. 部署概览

- 系统：Ubuntu 22.04 LTS
- Web 服务器：Nginx，对外监听 80 端口
- 后端：Spring Boot 3（Java 17），由 systemd 托管，监听 `127.0.0.1:8080`
- 数据库：MySQL 8，监听 `127.0.0.1:3306`，不直接暴露公网
- 部署目录：`/opt/shopping-app`
- 图片文件：`uploads/`，由 Nginx 代理到后端 `/uploads/`

## 2. 目录结构

```text
/opt/shopping-app/
  .env                                 服务器运行配置（应用数据库密码和 JWT 密钥）
  app/shopping-backend.jar             后端可执行 jar
  frontend/dist/                       前端生产构建
  uploads/products/seed/               V9 种子图片
  uploads/                             用户上传图片
  db/baseline/                         V1 基线
  db/migrations/                       V2~V9 Flyway 迁移
  db/shopping_system-v9-clean.sql      干净 V9 数据库完整转储
  docs/                                部署/数据库/接口说明
```

## 3. 服务管理

```bash
# 查看服务状态
systemctl status mysql nginx shopping-backend --no-pager

# 查看后端日志
journalctl -u shopping-backend -f

# 重启后端
systemctl restart shopping-backend.service

# 重新加载 Nginx
nginx -t && systemctl reload nginx
```

## 4. 数据库

- 库名：`shopping_system`，Flyway 版本：9
- 应用使用最小权限账号 `shop_app`，只授予业务表的 `SELECT/INSERT/UPDATE/DELETE` 和存储过程 `EXECUTE`
- 数据库密码保存在服务器 `/opt/shopping-app/.env`，不提交到代码仓库

恢复干净 V9 数据（会清空业务数据）：

```bash
mysql --default-character-set=utf8mb4 -e "DROP DATABASE IF EXISTS shopping_system;"
mysql --default-character-set=utf8mb4 < /opt/shopping-app/db/shopping_system-v9-clean.sql
systemctl restart shopping-backend.service
```

备份建议：

```bash
mkdir -p /opt/shopping-app/backups
mysqldump --single-transaction --routines --triggers --events shopping_system \
  | gzip > /opt/shopping-app/backups/shopping-$(date +%F).sql.gz
tar czf /opt/shopping-app/backups/uploads-$(date +%F).tar.gz -C /opt/shopping-app uploads
```

## 5. 更新流程

后端：

```bash
# 本地重新构建
powershell -NoProfile -ExecutionPolicy Bypass -File scripts\backend\mvn.ps1 package

# 上传 jar 并重启服务（替换为自己的服务器地址与 SSH 配置）
scp backend\target\shopping-backend-0.1.0-SNAPSHOT.jar <SSH_USER>@<SERVER_IP>:/opt/shopping-app/app/shopping-backend.jar
ssh <SSH_USER>@<SERVER_IP> "systemctl restart shopping-backend.service"
```

前端：

```bash
cd frontend
npm run build
```

把新的 `frontend/dist` 上传覆盖服务器 `/opt/shopping-app/frontend/dist` 后，无需重启 Nginx；必要时执行一次 `systemctl reload nginx`。更新图片时，同步覆盖 `/opt/shopping-app/uploads/products/seed/` 并重新导入数据库。

## 6. 安全注意事项

- 演示账号仅用于课程演示，正式部署前请修改管理员密码。
- 建议绑定域名并启用 HTTPS，仅使用 SSH 密钥登录，并限制安全组端口来源。
- 不要将 `.env`、SSH 私钥、服务器账号密码提交到代码仓库。
- 如需关闭服务，请同时停用 `shopping-backend.service` 和公网 80 端口入口。
