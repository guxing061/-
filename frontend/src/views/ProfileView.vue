<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Delete, Edit, Lock, Plus, UserFilled } from '@element-plus/icons-vue'
import { addressApi, authApi, type Address } from '../api'
import { useAuthStore } from '../stores/auth'
import { useCartStore } from '../stores/cart'
import AddressDialog from '../components/AddressDialog.vue'

const auth = useAuthStore()
const cart = useCartStore()
const router = useRouter()

const addresses = ref<Address[]>([])
const loadingAddresses = ref(false)
const addressDialogVisible = ref(false)
const editingAddress = ref<Address | null>(null)

const phoneDialogVisible = ref(false)
const savingPhone = ref(false)
const phoneForm = reactive({ phone: '' })

const passwordDialogVisible = ref(false)
const savingPassword = ref(false)
const passwordForm = reactive({
  currentPassword: '',
  newPassword: '',
  confirmPassword: '',
})

async function loadAddresses() {
  loadingAddresses.value = true
  try {
    addresses.value = await addressApi.list()
  } catch {
    // The shared axios interceptor displays the error.
  } finally {
    loadingAddresses.value = false
  }
}

function openAddAddress() {
  editingAddress.value = null
  addressDialogVisible.value = true
}

function openEditAddress(address: Address) {
  editingAddress.value = address
  addressDialogVisible.value = true
}

async function setDefaultAddress(address: Address) {
  try {
    await addressApi.setDefault(address.addrId)
    ElMessage.success('默认地址已更新')
    await loadAddresses()
  } catch {
    // The shared axios interceptor displays the error.
  }
}

async function removeAddress(address: Address) {
  try {
    await ElMessageBox.confirm(`确定要删除收货地址「${address.detail}」吗？`, '删除地址', {
      type: 'warning',
    })
  } catch {
    return
  }
  try {
    await addressApi.remove(address.addrId)
    ElMessage.success('地址已删除')
    await loadAddresses()
  } catch {
    // The shared axios interceptor displays the error.
  }
}

function openPhoneDialog() {
  phoneForm.phone = auth.user?.phone ?? ''
  phoneDialogVisible.value = true
}

async function savePhone() {
  const phone = phoneForm.phone.trim()
  if (phone && !/^1[3-9]\d{9}$/.test(phone)) {
    ElMessage.warning('请输入正确的手机号，或留空')
    return
  }
  savingPhone.value = true
  try {
    await authApi.updateProfile({ phone })
    await auth.refreshUser()
    ElMessage.success('手机号已更新')
    phoneDialogVisible.value = false
  } catch {
    // The shared axios interceptor displays the error.
  } finally {
    savingPhone.value = false
  }
}

function openPasswordDialog() {
  passwordForm.currentPassword = ''
  passwordForm.newPassword = ''
  passwordForm.confirmPassword = ''
  passwordDialogVisible.value = true
}

async function savePassword() {
  if (!passwordForm.currentPassword) {
    ElMessage.warning('请输入当前密码')
    return
  }
  if (passwordForm.newPassword.length < 6 || passwordForm.newPassword.length > 64) {
    ElMessage.warning('新密码长度需在 6 到 64 个字符之间')
    return
  }
  if (passwordForm.newPassword !== passwordForm.confirmPassword) {
    ElMessage.warning('两次输入的新密码不一致')
    return
  }
  savingPassword.value = true
  try {
    await authApi.changePassword({
      currentPassword: passwordForm.currentPassword,
      newPassword: passwordForm.newPassword,
    })
    passwordDialogVisible.value = false
    auth.logout()
    cart.clearLocal()
    ElMessage.success('密码修改成功，请重新登录')
    router.push('/login')
  } catch {
    // The shared axios interceptor displays the error.
  } finally {
    savingPassword.value = false
  }
}

onMounted(() => {
  loadAddresses()
})
</script>

<template>
  <div class="page-container">
    <div class="page-heading">
      <div>
        <p class="eyebrow">MY PROFILE</p>
        <h1>个人中心</h1>
        <p>管理账号资料和收货地址，让每一次下单都更顺畅。</p>
      </div>
    </div>

    <div class="profile-layout">
      <section class="account-card surface-card">
        <div class="profile-head">
          <el-avatar :size="72" :icon="UserFilled" class="profile-avatar" />
          <div>
            <h2>{{ auth.user?.username }}</h2>
            <p>{{ auth.user?.role === 1 ? '管理员账号' : '注册买家 · 欢迎回来' }}</p>
          </div>
        </div>
        <el-descriptions :column="1" border class="account-info">
          <el-descriptions-item label="用户名">{{ auth.user?.username || '—' }}</el-descriptions-item>
          <el-descriptions-item label="手机号">{{ auth.user?.phone || '未填写' }}</el-descriptions-item>
          <el-descriptions-item label="账号角色">
            <el-tag :type="auth.user?.role === 1 ? 'danger' : 'success'" effect="light" round>
              {{ auth.user?.role === 1 ? '管理员' : '买家' }}
            </el-tag>
          </el-descriptions-item>
        </el-descriptions>
        <div class="account-actions">
          <el-button :icon="Edit" @click="openPhoneDialog">修改手机号</el-button>
          <el-button :icon="Lock" @click="openPasswordDialog">修改密码</el-button>
        </div>
      </section>

      <section class="address-panel surface-card">
        <div class="address-head">
          <div>
            <h2>收货地址</h2>
            <p>每个账号至少会保留一个默认地址；删除默认地址时会自动提升其他地址。</p>
          </div>
          <el-button type="primary" :icon="Plus" @click="openAddAddress">新增地址</el-button>
        </div>
        <div v-loading="loadingAddresses" class="address-grid">
          <article
            v-for="address in addresses"
            :key="address.addrId"
            class="address-card"
            :class="{ default: address.isDefault }"
          >
            <div class="address-top">
              <strong>{{ address.receiver }}</strong>
              <span>{{ address.phone }}</span>
              <el-tag v-if="address.isDefault" type="danger" effect="light" size="small" round>
                默认
              </el-tag>
            </div>
            <p>{{ address.detail }}</p>
            <div class="address-actions">
              <el-button link type="primary" :icon="Edit" @click="openEditAddress(address)">
                编辑
              </el-button>
              <el-button
                v-if="!address.isDefault"
                link
                type="primary"
                @click="setDefaultAddress(address)"
              >
                设为默认
              </el-button>
              <el-button link type="danger" :icon="Delete" @click="removeAddress(address)">
                删除
              </el-button>
            </div>
          </article>
          <el-empty
            v-if="!loadingAddresses && addresses.length === 0"
            description="还没有收货地址"
            :image-size="80"
            class="address-empty"
          />
        </div>
      </section>
    </div>

    <AddressDialog
      v-model="addressDialogVisible"
      :address="editingAddress"
      @saved="loadAddresses"
    />

    <el-dialog v-model="phoneDialogVisible" title="修改手机号" width="420px">
      <el-form label-width="78px">
        <el-form-item label="手机号">
          <el-input v-model="phoneForm.phone" maxlength="11" placeholder="请输入 11 位手机号，可留空" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="phoneDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="savingPhone" @click="savePhone">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="passwordDialogVisible" title="修改密码" width="440px">
      <el-form label-width="88px">
        <el-form-item label="当前密码" required>
          <el-input
            v-model="passwordForm.currentPassword"
            type="password"
            show-password
            placeholder="请输入当前密码"
          />
        </el-form-item>
        <el-form-item label="新密码" required>
          <el-input
            v-model="passwordForm.newPassword"
            type="password"
            show-password
            placeholder="6-64 个字符"
          />
        </el-form-item>
        <el-form-item label="确认密码" required>
          <el-input
            v-model="passwordForm.confirmPassword"
            type="password"
            show-password
            placeholder="再次输入新密码"
            @keyup.enter="savePassword"
          />
        </el-form-item>
      </el-form>
      <p class="password-note">修改成功后当前登录状态会退出，请使用新密码重新登录。</p>
      <template #footer>
        <el-button @click="passwordDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="savingPassword" @click="savePassword">确认修改</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.eyebrow {
  margin: 0 0 8px;
  color: #b38f70;
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.22em;
}

.profile-layout {
  display: grid;
  grid-template-columns: 330px minmax(0, 1fr);
  gap: 20px;
  align-items: start;
}

.account-card {
  padding: 24px;
}

.profile-head {
  display: flex;
  align-items: center;
  gap: 15px;
  padding-bottom: 20px;
  border-bottom: 1px solid #efe3d6;
}

.profile-avatar {
  flex-shrink: 0;
  background: linear-gradient(145deg, #dcb28e, #b67d58);
  color: #fff8ef;
}

.profile-head h2 {
  margin: 0;
  color: var(--deep);
  font-size: 22px;
  word-break: break-all;
}

.profile-head p {
  margin: 6px 0 0;
  color: #9c8472;
  font-size: 12px;
}

.account-info {
  margin-top: 20px;
}

.account-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 9px;
  margin-top: 20px;
}

.address-panel {
  padding: 24px;
}

.address-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 15px;
  padding-bottom: 18px;
  border-bottom: 1px solid #efe3d6;
}

.address-head h2 {
  margin: 0;
  color: var(--deep);
  font-size: 19px;
}

.address-head p {
  max-width: 500px;
  margin: 7px 0 0;
  color: #9c8472;
  font-size: 12px;
  line-height: 1.7;
}

.address-grid {
  min-height: 120px;
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 13px;
  padding-top: 18px;
}

.address-card {
  padding: 15px;
  border: 1px solid #eadccc;
  border-radius: 14px;
  background: #fffaf3;
  transition: border-color 0.2s ease, box-shadow 0.2s ease;
}

.address-card.default {
  border-color: #d9957f;
  box-shadow: 0 0 0 2px rgba(191, 74, 47, 0.05);
}

.address-top {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  color: #4b3528;
  font-size: 13px;
}

.address-top span {
  color: #9a8271;
  font-size: 12px;
}

.address-card p {
  margin: 9px 0 0;
  min-height: 36px;
  color: #826b59;
  font-size: 12px;
  line-height: 1.65;
  word-break: break-all;
}

.address-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 2px;
  margin-top: 8px;
}

.address-empty {
  grid-column: 1 / -1;
}

.password-note {
  margin: 0;
  color: #a18a77;
  font-size: 12px;
}

@media (max-width: 960px) {
  .profile-layout {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 640px) {
  .address-grid {
    grid-template-columns: 1fr;
  }

  .address-head {
    flex-direction: column;
  }
}
</style>
