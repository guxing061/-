<script setup lang="ts">
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import {
  ChatLineSquare,
  DataAnalysis,
  Goods,
  Histogram,
  List,
  Menu,
  Shop,
  SwitchButton,
  Ticket,
} from '@element-plus/icons-vue'
import { useAuthStore } from '../stores/auth'
import { useCartStore } from '../stores/cart'

const auth = useAuthStore()
const cart = useCartStore()
const route = useRoute()
const router = useRouter()

async function logout() {
  try {
    await ElMessageBox.confirm('确定要退出管理后台吗？', '退出登录', { type: 'warning' })
  } catch {
    return
  }
  auth.logout()
  cart.clearLocal()
  router.push('/login')
}
</script>

<template>
  <div class="admin-shell">
    <aside class="admin-aside">
      <div class="admin-brand">
        <span class="admin-mark">拾</span>
        <div>拾光集市<small>管理后台</small></div>
      </div>
      <el-menu :default-active="route.path" router class="admin-menu">
        <el-menu-item index="/admin">
          <el-icon><DataAnalysis /></el-icon>
          <span>数据看板</span>
        </el-menu-item>
        <el-menu-item index="/admin/products">
          <el-icon><Goods /></el-icon>
          <span>商品管理</span>
        </el-menu-item>
        <el-menu-item index="/admin/categories">
          <el-icon><Menu /></el-icon>
          <span>分类管理</span>
        </el-menu-item>
        <el-menu-item index="/admin/coupons">
          <el-icon><Ticket /></el-icon>
          <span>优惠券</span>
        </el-menu-item>
        <el-menu-item index="/admin/orders">
          <el-icon><List /></el-icon>
          <span>订单管理</span>
        </el-menu-item>
        <el-menu-item index="/admin/reviews">
          <el-icon><ChatLineSquare /></el-icon>
          <span>评价查看</span>
        </el-menu-item>
        <el-menu-item index="/admin/stock-logs">
          <el-icon><Histogram /></el-icon>
          <span>库存流水</span>
        </el-menu-item>
      </el-menu>
      <div class="aside-note">课程设计 · 演示环境</div>
    </aside>

    <section class="admin-main">
      <header class="admin-header">
        <div>
          <div class="admin-title">运营工作台</div>
          <div class="admin-subtitle">商品 · 订单 · 优惠券 · 数据</div>
        </div>
        <div class="admin-actions">
          <span class="admin-user">{{ auth.user?.username }}</span>
          <el-button text @click="router.push('/')">
            <el-icon><Shop /></el-icon>
            返回商城
          </el-button>
          <el-button text @click="logout">
            <el-icon><SwitchButton /></el-icon>
            退出登录
          </el-button>
        </div>
      </header>
      <main class="admin-content">
        <router-view />
      </main>
    </section>
  </div>
</template>

<style scoped>
.admin-shell {
  min-height: 100vh;
  display: flex;
  background: #f4eee5;
}

.admin-aside {
  width: 228px;
  flex-shrink: 0;
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  background: linear-gradient(180deg, #342018, #21140f);
  color: #f7e9d6;
  padding: 24px 12px;
}

.admin-brand {
  display: flex;
  gap: 11px;
  align-items: center;
  padding: 2px 12px 24px;
  font-size: 19px;
  font-weight: 800;
  letter-spacing: 0.08em;
}

.admin-brand small {
  display: block;
  margin-top: 3px;
  color: #bca38d;
  font-size: 11px;
  font-weight: 500;
  letter-spacing: 0.16em;
}

.admin-mark {
  width: 37px;
  height: 37px;
  display: grid;
  place-items: center;
  border-radius: 12px;
  background: #bf4a2f;
  color: #fff5e9;
  font-size: 20px;
}

.admin-menu {
  border: 0;
  background: transparent;
  --el-menu-bg-color: transparent;
  --el-menu-text-color: #d9c5b3;
  --el-menu-hover-bg-color: rgba(255, 247, 236, 0.09);
  --el-menu-active-color: #fff4e8;
}

.admin-menu .el-menu-item {
  height: 48px;
  margin: 5px 0;
  border-radius: 12px;
  font-size: 14px;
}

.admin-menu .el-menu-item.is-active {
  background: rgba(191, 74, 47, 0.85);
}

.aside-note {
  margin-top: auto;
  padding: 18px 12px 0;
  color: #8f7868;
  font-size: 11px;
  letter-spacing: 0.08em;
  text-align: center;
}

.admin-main {
  flex: 1;
  min-width: 0;
}

.admin-header {
  min-height: 78px;
  padding: 16px 30px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  background: rgba(255, 252, 246, 0.78);
  border-bottom: 1px solid #e4d8c9;
  backdrop-filter: blur(12px);
}

.admin-title {
  color: #322119;
  font-size: 21px;
  font-weight: 800;
  letter-spacing: 0.05em;
}

.admin-subtitle {
  margin-top: 4px;
  color: #9b8575;
  font-size: 12px;
}

.admin-actions {
  display: flex;
  align-items: center;
  gap: 4px;
}

.admin-user {
  margin-right: 10px;
  color: #6f5748;
  font-size: 13px;
}

.admin-content {
  padding: 26px 30px 48px;
}

@media (max-width: 960px) {
  .admin-aside {
    width: 190px;
  }

  .admin-header {
    align-items: flex-start;
    flex-direction: column;
  }

  .admin-content {
    padding: 20px 16px 40px;
  }
}
</style>

