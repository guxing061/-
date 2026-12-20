<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Lock, Phone, User } from '@element-plus/icons-vue'
import { useAuthStore } from '../stores/auth'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()

const form = reactive({
  username: '',
  phone: '',
  password: '',
  confirmPassword: '',
})
const loading = ref(false)

function redirectTarget() {
  const value = route.query.redirect
  return typeof value === 'string' && value.startsWith('/') ? value : ''
}

async function submit() {
  if (!form.username.trim()) {
    ElMessage.warning('请输入用户名')
    return
  }
  if (form.username.trim().length < 3) {
    ElMessage.warning('用户名至少需要 3 个字符')
    return
  }
  if (form.phone.trim() && !/^1[3-9]\d{9}$/.test(form.phone.trim())) {
    ElMessage.warning('请输入正确的手机号，或留空')
    return
  }
  if (form.password.length < 6 || form.password.length > 64) {
    ElMessage.warning('密码长度需在 6 到 64 个字符之间')
    return
  }
  if (form.password !== form.confirmPassword) {
    ElMessage.warning('两次输入的密码不一致')
    return
  }
  loading.value = true
  try {
    await auth.register({
      username: form.username.trim(),
      password: form.password,
      phone: form.phone.trim() || undefined,
    })
    ElMessage.success('注册成功，已自动登录')
    await router.push(redirectTarget() || '/')
  } catch {
    // The shared axios interceptor displays the error.
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="register-page">
    <div class="register-card">
      <router-link to="/" class="register-brand">
        <span class="register-mark">拾</span>
        <span>拾光集市<small>SHOPPING STUDIO</small></span>
      </router-link>
      <h1>创建你的账号</h1>
      <p class="register-sub">注册成为买家，开始挑选心仪好物</p>
      <el-form class="register-form" @submit.prevent="submit">
        <el-form-item>
          <el-input
            v-model="form.username"
            size="large"
            placeholder="用户名（3 个字符以上）"
            :prefix-icon="User"
            autocomplete="username"
            maxlength="30"
          />
        </el-form-item>
        <el-form-item>
          <el-input
            v-model="form.phone"
            size="large"
            placeholder="手机号（可选）"
            :prefix-icon="Phone"
            maxlength="11"
          />
        </el-form-item>
        <el-form-item>
          <el-input
            v-model="form.password"
            size="large"
            type="password"
            show-password
            placeholder="密码（6-64 个字符）"
            :prefix-icon="Lock"
            autocomplete="new-password"
          />
        </el-form-item>
        <el-form-item>
          <el-input
            v-model="form.confirmPassword"
            size="large"
            type="password"
            show-password
            placeholder="再次输入密码"
            :prefix-icon="Lock"
            autocomplete="new-password"
          />
        </el-form-item>
        <el-button
          type="primary"
          size="large"
          class="register-submit"
          :loading="loading"
          native-type="submit"
        >
          注册并登录
        </el-button>
      </el-form>
      <div class="register-login">
        已有账号？
        <router-link :to="{ path: '/login', query: redirectTarget() ? { redirect: redirectTarget() } : {} }">
          返回登录
        </router-link>
      </div>
    </div>
  </div>
</template>

<style scoped>
.register-page {
  min-height: 100vh;
  display: grid;
  place-items: center;
  padding: 28px;
  background:
    radial-gradient(circle at 100% 0%, rgba(191, 74, 47, 0.16), transparent 32rem),
    radial-gradient(circle at 0% 100%, rgba(194, 148, 83, 0.2), transparent 30rem),
    #f4eee5;
}

.register-card {
  width: min(470px, 100%);
  padding: 38px 40px 34px;
  background: #fffdf8;
  border: 1px solid #eadccd;
  border-radius: 26px;
  box-shadow: 0 30px 80px rgba(73, 45, 27, 0.15);
}

.register-brand {
  display: inline-flex;
  align-items: center;
  gap: 11px;
  color: var(--deep);
  font-size: 20px;
  font-weight: 800;
  letter-spacing: 0.07em;
}

.register-brand small {
  display: block;
  margin-top: 3px;
  color: #a68e7b;
  font-size: 9px;
  font-weight: 500;
  letter-spacing: 0.2em;
}

.register-mark {
  width: 39px;
  height: 39px;
  display: grid;
  place-items: center;
  border-radius: 13px;
  background: linear-gradient(145deg, #c95739, #8f321f);
  color: #fff6ec;
  font-size: 20px;
}

h1 {
  margin: 28px 0 0;
  color: var(--deep);
  font-size: 28px;
  letter-spacing: 0.04em;
}

.register-sub {
  margin: 9px 0 24px;
  color: #9a8574;
  font-size: 13px;
}

.register-form :deep(.el-form-item) {
  margin-bottom: 16px;
}

.register-submit {
  width: 100%;
  height: 46px;
  margin-top: 4px;
  letter-spacing: 0.08em;
}

.register-login {
  margin-top: 19px;
  text-align: center;
  color: #9a8574;
  font-size: 13px;
}

.register-login a {
  color: var(--accent);
  font-weight: 600;
}

@media (max-width: 520px) {
  .register-card {
    padding: 30px 24px;
  }
}
</style>
