<script setup lang="ts">
import { onMounted, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowDown, ShoppingCart, UserFilled } from '@element-plus/icons-vue'
import { useAuthStore } from '../stores/auth'
import { useCartStore } from '../stores/cart'

const auth = useAuthStore()
const cart = useCartStore()
const router = useRouter()

async function handleCommand(command: string) {
  if (command === 'profile') {
    router.push('/profile')
  } else if (command === 'admin') {
    router.push('/admin')
  } else if (command === 'logout') {
    try {
      await ElMessageBox.confirm('确定要退出当前账号吗？', '退出登录', { type: 'warning' })
    } catch {
      return
    }
    auth.logout()
    cart.clearLocal()
    ElMessage.success('已退出登录')
    router.push('/')
  }
}

onMounted(() => {
  if (auth.isLoggedIn) {
    cart.loadCart().catch(() => {})
  }
})

watch(
  () => auth.isLoggedIn,
  (loggedIn) => {
    if (loggedIn) {
      cart.loadCart().catch(() => {})
    } else {
      cart.clearLocal()
    }
  },
)
</script>

<template>
  <div class="default-shell">
    <header class="shop-header">
      <div class="header-inner">
        <router-link to="/" class="brand">
          <span class="brand-mark">拾</span>
          <span class="brand-text">拾光集市<small>SHOPPING STUDIO</small></span>
        </router-link>

        <nav class="main-nav">
          <router-link to="/">首页</router-link>
          <router-link to="/products">全部商品</router-link>
          <router-link v-if="auth.isLoggedIn" to="/coupons">优惠券</router-link>
          <router-link v-if="auth.isLoggedIn" to="/orders">我的订单</router-link>
        </nav>

        <div class="header-actions">
          <router-link to="/cart" class="cart-link">
            <el-badge :value="cart.count" :max="99" :hidden="cart.count === 0">
              <el-button text class="cart-button">
                <el-icon><ShoppingCart /></el-icon>
                <span class="cart-label">购物车</span>
              </el-button>
            </el-badge>
          </router-link>

          <template v-if="auth.isLoggedIn">
            <el-dropdown @command="handleCommand">
              <span class="user-trigger">
                <el-avatar :size="30" :icon="UserFilled" class="user-avatar" />
                <span class="user-name">{{ auth.user?.username }}</span>
                <el-icon><ArrowDown /></el-icon>
              </span>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item command="profile">个人中心</el-dropdown-item>
                  <el-dropdown-item v-if="auth.isAdmin" command="admin">管理后台</el-dropdown-item>
                  <el-dropdown-item divided command="logout">退出登录</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </template>
          <template v-else>
            <router-link to="/login">
              <el-button text>登录</el-button>
            </router-link>
            <router-link to="/register">
              <el-button type="primary" round>注册</el-button>
            </router-link>
          </template>
        </div>
      </div>
    </header>

    <main class="shop-main">
      <router-view />
    </main>

    <footer class="shop-footer">
      <div class="footer-inner">
        <div>
          <strong>拾光集市</strong>
          <p>课程设计演示商城 · 所有支付与退款均为模拟流程</p>
        </div>
        <div class="footer-tags">
          <span>正品好物</span>
          <span>优惠券</span>
          <span>极速发货</span>
          <span>模拟支付</span>
        </div>
      </div>
    </footer>
  </div>
</template>

<style scoped>
.default-shell {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
}

.shop-header {
  position: sticky;
  top: 0;
  z-index: 30;
  background: rgba(255, 252, 246, 0.92);
  backdrop-filter: blur(18px);
  border-bottom: 1px solid rgba(224, 210, 193, 0.8);
}

.header-inner {
  width: min(1180px, 100% - 32px);
  min-height: 74px;
  margin: 0 auto;
  display: flex;
  align-items: center;
  gap: 28px;
}

.brand {
  display: inline-flex;
  align-items: center;
  gap: 11px;
  flex-shrink: 0;
}

.brand-mark {
  width: 40px;
  height: 40px;
  display: grid;
  place-items: center;
  border-radius: 13px;
  background: linear-gradient(145deg, #c95739, #8f321f);
  color: #fff6ec;
  font-weight: 800;
  font-size: 21px;
  box-shadow: 0 7px 20px rgba(143, 50, 31, 0.28);
}

.brand-text {
  display: flex;
  flex-direction: column;
  color: var(--deep);
  font-size: 20px;
  font-weight: 800;
  letter-spacing: 0.08em;
  line-height: 1.15;
}

.brand-text small {
  margin-top: 4px;
  color: #a38a75;
  font-size: 9px;
  font-weight: 600;
  letter-spacing: 0.22em;
}

.main-nav {
  display: flex;
  align-items: center;
  gap: 6px;
  flex: 1;
  min-width: 0;
}

.main-nav a {
  padding: 8px 12px;
  border-radius: 999px;
  color: #6f5b4e;
  font-size: 14px;
  white-space: nowrap;
  transition: color 0.2s ease, background 0.2s ease;
}

.main-nav a:hover,
.main-nav a.router-link-exact-active {
  color: var(--accent);
  background: #fbede7;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

.cart-button {
  color: #594337;
  gap: 6px;
}

.cart-link .el-badge {
  display: inline-flex;
}

.user-trigger {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 4px 8px 4px 4px;
  border-radius: 999px;
  color: #4e3a2f;
  cursor: pointer;
  outline: none;
}

.user-trigger:hover {
  background: #fbede7;
}

.user-avatar {
  background: #e4cdb8;
  color: #6d442d;
}

.user-name {
  max-width: 100px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 14px;
}

.shop-main {
  flex: 1;
  min-height: calc(100vh - 230px);
}

.shop-footer {
  padding: 28px 0 34px;
  border-top: 1px solid rgba(224, 210, 193, 0.8);
  background: rgba(255, 252, 246, 0.6);
}

.footer-inner {
  width: min(1180px, 100% - 32px);
  margin: 0 auto;
  display: flex;
  justify-content: space-between;
  gap: 24px;
  align-items: center;
  color: #897567;
  font-size: 13px;
}

.footer-inner strong {
  color: var(--deep);
  font-size: 17px;
  letter-spacing: 0.08em;
}

.footer-inner p {
  margin: 7px 0 0;
}

.footer-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  justify-content: flex-end;
}

.footer-tags span {
  padding: 5px 10px;
  border: 1px solid #e8dbcc;
  border-radius: 999px;
  background: #fffaf3;
  color: #987e69;
  font-size: 12px;
}

@media (max-width: 900px) {
  .header-inner {
    flex-wrap: wrap;
    gap: 10px 16px;
    padding: 12px 0;
  }

  .main-nav {
    order: 3;
    flex-basis: 100%;
    overflow-x: auto;
  }

  .header-actions {
    margin-left: auto;
  }
}

@media (max-width: 560px) {
  .brand-text {
    font-size: 17px;
  }

  .brand-text small,
  .cart-label {
    display: none;
  }

  .footer-inner {
    align-items: flex-start;
    flex-direction: column;
  }

  .footer-tags {
    justify-content: flex-start;
  }
}
</style>

