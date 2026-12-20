<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Lock, User } from '@element-plus/icons-vue'
import { useAuthStore } from '../stores/auth'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()

const form = reactive({ username: '', password: '' })
const loading = ref(false)

const redirectTarget =
  typeof route.query.redirect === 'string' && route.query.redirect.startsWith('/')
    ? route.query.redirect
    : ''

function fillDemo(username: string, password: string) {
  form.username = username
  form.password = password
}

async function submit() {
  if (!form.username.trim() || !form.password) {
    ElMessage.warning('请输入用户名和密码')
    return
  }
  loading.value = true
  try {
    await auth.login({ username: form.username.trim(), password: form.password })
    ElMessage.success('登录成功')
    await router.push(redirectTarget || (auth.isAdmin ? '/admin' : '/'))
  } catch {
    // The shared axios interceptor displays the error.
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="auth-page">
    <div class="auth-shell">
      <section class="auth-showcase">
        <router-link to="/" class="auth-brand">
          <span class="auth-mark">拾</span>
          <span>拾光集市<small>SHOPPING STUDIO</small></span>
        </router-link>
        <div class="showcase-copy">
          <p class="eyebrow">WELCOME BACK</p>
          <h1>把喜欢的日常，<br />慢慢装进购物车。</h1>
          <p>从挑选好物、领取优惠券，到模拟支付与确认收货，体验完整的购物流程。</p>
        </div>
        <div class="showcase-visual">
          <img :src="'/uploads/products/seed/p2-1.png'" alt="拾光集市商品" />
          <div class="floating-note">
            <strong>今日精选</strong>
            <span>品质好物 · 限时优惠</span>
          </div>
        </div>
      </section>

      <section class="auth-panel">
        <div class="panel-inner">
          <h2>欢迎回来</h2>
          <p class="panel-sub">登录后继续你的购物旅程</p>
          <el-form class="auth-form" @submit.prevent="submit">
            <el-form-item>
              <el-input
                v-model="form.username"
                size="large"
                placeholder="请输入用户名"
                :prefix-icon="User"
                autocomplete="username"
              />
            </el-form-item>
            <el-form-item>
              <el-input
                v-model="form.password"
                size="large"
                type="password"
                show-password
                placeholder="请输入密码"
                :prefix-icon="Lock"
                autocomplete="current-password"
              />
            </el-form-item>
            <el-button
              type="primary"
              size="large"
              class="submit-button"
              :loading="loading"
              native-type="submit"
            >
              登录
            </el-button>
          </el-form>
          <div class="register-line">
            还没有账号？
            <router-link :to="{ path: '/register', query: redirectTarget ? { redirect: redirectTarget } : {} }">
              立即注册
            </router-link>
          </div>
          <div class="demo-area">
            <div class="demo-title">演示账号</div>
            <div class="demo-chips">
              <button type="button" class="demo-chip" @click="fillDemo('zhangsan', '123456')">
                买家 zhangsan / 123456
              </button>
              <button type="button" class="demo-chip" @click="fillDemo('admin', '123456')">
                管理员 admin / 123456
              </button>
            </div>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.auth-page {
  min-height: 100vh;
  display: grid;
  place-items: center;
  padding: 28px;
  background:
    radial-gradient(circle at 0% 0%, rgba(191, 74, 47, 0.2), transparent 36rem),
    radial-gradient(circle at 100% 100%, rgba(194, 148, 83, 0.22), transparent 32rem),
    #f4eee5;
}

.auth-shell {
  width: min(1080px, 100%);
  min-height: 620px;
  display: grid;
  grid-template-columns: 1.1fr 0.9fr;
  overflow: hidden;
  background: #fffaf3;
  border: 1px solid #eadccd;
  border-radius: 28px;
  box-shadow: 0 34px 90px rgba(73, 45, 27, 0.16);
}

.auth-showcase {
  position: relative;
  display: flex;
  flex-direction: column;
  padding: 36px 40px 0;
  overflow: hidden;
  background:
    radial-gradient(circle at 90% 8%, rgba(230, 171, 113, 0.28), transparent 20rem),
    linear-gradient(150deg, #3b2117, #25150f 70%);
  color: #fff6ea;
}

.auth-brand {
  display: inline-flex;
  align-items: center;
  gap: 11px;
  align-self: flex-start;
  color: #fff7ed;
  font-size: 21px;
  font-weight: 800;
  letter-spacing: 0.08em;
}

.auth-brand small {
  display: block;
  margin-top: 3px;
  color: #cfb59e;
  font-size: 9px;
  letter-spacing: 0.2em;
}

.auth-mark {
  width: 40px;
  height: 40px;
  display: grid;
  place-items: center;
  border-radius: 13px;
  background: #bf4a2f;
  color: #fff4e7;
  font-size: 21px;
}

.showcase-copy {
  position: relative;
  z-index: 1;
  margin-top: 64px;
}

.eyebrow {
  margin: 0;
  color: #d6a078;
  font-size: 12px;
  font-weight: 700;
  letter-spacing: 0.28em;
}

.showcase-copy h1 {
  margin: 15px 0 0;
  font-size: clamp(32px, 3.6vw, 50px);
  line-height: 1.28;
  letter-spacing: 0.03em;
}

.showcase-copy p:last-child {
  max-width: 390px;
  margin: 20px 0 0;
  color: #d7c2b1;
  font-size: 14px;
  line-height: 1.9;
}

.showcase-visual {
  position: relative;
  margin: auto -40px 0;
  padding-top: 24px;
}

.showcase-visual img {
  width: 104%;
  max-width: none;
  transform: translateX(-2%) rotate(-3deg);
  border-radius: 20px 20px 0 0;
  box-shadow: 0 -12px 50px rgba(0, 0, 0, 0.25);
}

.floating-note {
  position: absolute;
  top: 50px;
  right: 34px;
  padding: 12px 16px;
  display: flex;
  flex-direction: column;
  gap: 3px;
  border: 1px solid rgba(255, 239, 224, 0.22);
  border-radius: 14px;
  background: rgba(37, 22, 15, 0.78);
  box-shadow: 0 10px 30px rgba(0, 0, 0, 0.18);
  backdrop-filter: blur(10px);
}

.floating-note strong {
  font-size: 14px;
  letter-spacing: 0.08em;
}

.floating-note span {
  color: #d5bca7;
  font-size: 11px;
}

.auth-panel {
  display: grid;
  align-items: center;
  padding: 42px 46px;
  background: #fffdf8;
}

.panel-inner {
  width: 100%;
}

.panel-inner h2 {
  margin: 0;
  color: var(--deep);
  font-size: 30px;
  letter-spacing: 0.04em;
}

.panel-sub {
  margin: 9px 0 28px;
  color: #9a8574;
  font-size: 14px;
}

.auth-form :deep(.el-form-item) {
  margin-bottom: 18px;
}

.auth-form :deep(.el-input__wrapper) {
  padding: 3px 14px;
}

.submit-button {
  width: 100%;
  height: 46px;
  margin-top: 4px;
  font-size: 15px;
  letter-spacing: 0.1em;
}

.register-line {
  margin-top: 20px;
  text-align: center;
  color: #9a8574;
  font-size: 13px;
}

.register-line a {
  color: var(--accent);
  font-weight: 600;
}

.demo-area {
  margin-top: 28px;
  padding-top: 20px;
  border-top: 1px dashed #e6d7c9;
}

.demo-title {
  margin-bottom: 10px;
  color: #ad9582;
  font-size: 12px;
  letter-spacing: 0.08em;
}

.demo-chips {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.demo-chip {
  padding: 9px 12px;
  text-align: left;
  border: 1px solid #eadccc;
  border-radius: 10px;
  background: #fff8ef;
  color: #806957;
  font-size: 12px;
  cursor: pointer;
  transition: border-color 0.2s ease, color 0.2s ease, background 0.2s ease;
}

.demo-chip:hover {
  border-color: #d99079;
  background: #fbede5;
  color: #993b25;
}

@media (max-width: 860px) {
  .auth-shell {
    grid-template-columns: 1fr;
  }

  .auth-showcase {
    display: none;
  }

  .auth-panel {
    padding: 38px 26px;
  }
}
</style>
