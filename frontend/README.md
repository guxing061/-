# 购物系统前端

## 技术栈

- Vue 3 + TypeScript
- Vite 6
- Element Plus
- Pinia、Vue Router、Axios、ECharts

## 运行

先启动 MySQL 和后端（默认 `http://127.0.0.1:8080`），然后执行：

```powershell
npm install
npm run dev
```

打开 <http://127.0.0.1:5173>。开发环境下：

- `/api/**` 代理到 `http://127.0.0.1:8080/api/**`
- `/uploads/**` 代理到 `http://127.0.0.1:8080/uploads/**`

## 构建与检查

```powershell
npm run typecheck
npm run build
npm run preview
npm run test:e2e
```

`npm run test:e2e` 需要先启动 MySQL、后端和 `npm run dev`，并需要本机安装 Chrome 或 Edge；也可用 `CHROME_PATH` 指定浏览器可执行文件。默认截图输出到 `frontend/e2e/artifacts/`。测试会修改数据库，运行前请重置为干净演示数据。

## 页面入口

- 买家端：`/`、`/products`、`/products/:id`、`/cart`、`/checkout`、`/orders`、`/coupons`、`/profile`
- 登录/注册：`/login`、`/register`
- 管理后台：`/admin`、`/admin/products`、`/admin/categories`、`/admin/coupons`、`/admin/orders`、`/admin/reviews`、`/admin/stock-logs`

除公开商品浏览外，买家功能需要买家或管理员登录；`/admin/**` 还需要管理员角色。登录失效时，API 拦截器会清理本地会话并跳转登录页。

## 源码结构

```text
src/
  api/          Axios 实例、统一 API 封装与类型
  stores/       登录状态、购物车及结算勾选状态
  layouts/      买家端布局、管理后台布局
  components/   商品卡片、图表、地址弹窗
  views/        买家端页面
  views/admin/  管理后台页面
  router/       懒加载路由与登录/管理员守卫
  utils/        金额、时间、状态显示适配
  styles/       全局主题与 Element Plus 变量
```

接口基地址为 `/api`，认证使用 `Authorization: Bearer <token>`，令牌与用户信息保存在浏览器 `localStorage`。所有后端业务响应统一为 `{ success, code, message, data, timestamp }`，请求封装从 `data` 字段取业务数据。
