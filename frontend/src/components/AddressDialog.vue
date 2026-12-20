<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { addressApi, type Address } from '../api'

const props = defineProps<{
  modelValue: boolean
  address?: Address | null
}>()

const emit = defineEmits<{
  (event: 'update:modelValue', value: boolean): void
  (event: 'saved'): void
}>()

const visible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value),
})

const saving = ref(false)
const form = reactive({
  receiver: '',
  phone: '',
  detail: '',
  isDefault: false,
})

watch(
  () => props.modelValue,
  (open) => {
    if (!open) return
    Object.assign(form, {
      receiver: props.address?.receiver ?? '',
      phone: props.address?.phone ?? '',
      detail: props.address?.detail ?? '',
      isDefault: props.address?.isDefault ?? false,
    })
  },
)

async function submit() {
  if (!form.receiver.trim()) {
    ElMessage.warning('请填写收货人')
    return
  }
  if (!/^1[3-9]\d{9}$/.test(form.phone.trim())) {
    ElMessage.warning('请填写正确的手机号')
    return
  }
  if (!form.detail.trim()) {
    ElMessage.warning('请填写详细地址')
    return
  }
  saving.value = true
  try {
    const payload = {
      receiver: form.receiver.trim(),
      phone: form.phone.trim(),
      detail: form.detail.trim(),
      isDefault: form.isDefault,
    }
    if (props.address) {
      await addressApi.update(props.address.addrId, payload)
    } else {
      await addressApi.create(payload)
    }
    ElMessage.success(props.address ? '地址已更新' : '地址已新增')
    visible.value = false
    emit('saved')
  } catch {
    // The shared axios interceptor already displays the server message.
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <el-dialog v-model="visible" :title="address ? '编辑收货地址' : '新增收货地址'" width="520px">
    <el-form label-width="88px" class="address-form">
      <el-form-item label="收货人" required>
        <el-input v-model="form.receiver" maxlength="50" placeholder="请输入收货人姓名" />
      </el-form-item>
      <el-form-item label="手机号" required>
        <el-input v-model="form.phone" maxlength="11" placeholder="请输入 11 位手机号" />
      </el-form-item>
      <el-form-item label="详细地址" required>
        <el-input
          v-model="form.detail"
          type="textarea"
          :rows="3"
          maxlength="200"
          show-word-limit
          placeholder="省、市、区、街道及门牌号"
        />
      </el-form-item>
      <el-form-item label="默认地址">
        <el-switch v-model="form.isDefault" />
        <span class="address-hint">每个账号至少保留一个默认地址</span>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">保存地址</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.address-form {
  padding-top: 6px;
}

.address-hint {
  margin-left: 12px;
  color: #9a8574;
  font-size: 12px;
}
</style>
