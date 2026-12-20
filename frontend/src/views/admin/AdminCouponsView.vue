<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import dayjs from 'dayjs'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Search } from '@element-plus/icons-vue'
import {
  couponApi,
  type AdminCoupon,
  type PageData,
  type QueryParams,
} from '../../api'
import { formatDateTime, formatMoney } from '../../utils/format'

const pageSize = 8
const loading = ref(false)
const keyword = ref('')
const page = ref(1)
const coupons = ref<PageData<AdminCoupon>>({
  content: [],
  total: 0,
  page: 1,
  size: pageSize,
  totalPages: 0,
})

const dialogVisible = ref(false)
const saving = ref(false)
const editingCoupon = ref<AdminCoupon | null>(null)
const form = reactive({
  couponName: '',
  threshold: 0,
  amount: 0,
  totalCount: 10,
  startTime: '',
  endTime: '',
  status: 1,
})

const dialogTitle = computed(() => (editingCoupon.value ? '编辑优惠券' : '新增优惠券'))
const locked = computed(() => (editingCoupon.value?.claimedCount ?? 0) > 0)

async function loadCoupons() {
  loading.value = true
  try {
    const params: QueryParams = {
      page: page.value,
      size: pageSize,
      keyword: keyword.value.trim() || undefined,
    }
    coupons.value = await couponApi.adminList(params)
  } catch {
    // The shared axios interceptor displays the error.
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  loadCoupons()
}

function changePage(value: number) {
  page.value = value
  loadCoupons()
}

function resetForm() {
  form.couponName = ''
  form.threshold = 0
  form.amount = 0
  form.totalCount = 10
  form.startTime = dayjs().format('YYYY-MM-DDTHH:mm:ss')
  form.endTime = dayjs().add(7, 'day').format('YYYY-MM-DDTHH:mm:ss')
  form.status = 1
}

function openCreate() {
  editingCoupon.value = null
  resetForm()
  dialogVisible.value = true
}

function openEdit(row: AdminCoupon) {
  editingCoupon.value = row
  form.couponName = row.couponName
  form.threshold = Number(row.threshold)
  form.amount = Number(row.amount)
  form.totalCount = row.totalCount
  form.startTime = dayjs(row.startTime).format('YYYY-MM-DDTHH:mm:ss')
  form.endTime = dayjs(row.endTime).format('YYYY-MM-DDTHH:mm:ss')
  form.status = row.status
  dialogVisible.value = true
}

function payloadFromForm() {
  const lockedNow = locked.value
  const original = editingCoupon.value
  return {
    couponName: form.couponName.trim(),
    threshold: lockedNow && original ? original.threshold : Number(form.threshold),
    amount: lockedNow && original ? original.amount : Number(form.amount),
    totalCount: lockedNow && original ? original.totalCount : Number(form.totalCount),
    startTime: lockedNow && original ? original.startTime : form.startTime,
    endTime: lockedNow && original ? original.endTime : form.endTime,
    status: Number(form.status),
  }
}

async function saveCoupon() {
  if (!form.couponName.trim()) {
    ElMessage.warning('请输入优惠券名称')
    return
  }
  if (Number(form.threshold) <= 0) {
    ElMessage.warning('使用门槛必须大于 0')
    return
  }
  if (Number(form.amount) <= 0) {
    ElMessage.warning('抵扣金额必须大于 0')
    return
  }
  if (Number(form.amount) > Number(form.threshold)) {
    ElMessage.warning('抵扣金额不能大于使用门槛')
    return
  }
  if (Number(form.totalCount) < 1) {
    ElMessage.warning('发放总量必须大于 0')
    return
  }
  if (!form.startTime || !form.endTime || !dayjs(form.endTime).isAfter(dayjs(form.startTime))) {
    ElMessage.warning('失效时间必须晚于生效时间')
    return
  }
  saving.value = true
  try {
    const payload = payloadFromForm()
    if (editingCoupon.value) {
      await couponApi.update(editingCoupon.value.couponId, payload)
      ElMessage.success('优惠券已更新')
    } else {
      await couponApi.create(payload)
      ElMessage.success('优惠券已新增')
    }
    dialogVisible.value = false
    await loadCoupons()
  } catch {
    // The shared axios interceptor displays the error.
  } finally {
    saving.value = false
  }
}

async function toggleReceiving(row: AdminCoupon) {
  const nextStatus = row.status === 1 ? 0 : 1
  try {
    await ElMessageBox.confirm(
      nextStatus === 0
        ? '停止领取后新用户不能领取该券，已领取且未过期的用户仍可使用。'
        : '恢复领取后用户可以在领券中心重新看到并领取该券。',
      nextStatus === 0 ? '停止领取' : '恢复领取',
      { type: 'warning' },
    )
  } catch {
    return
  }
  try {
    await couponApi.update(row.couponId, {
      couponName: row.couponName,
      threshold: row.threshold,
      amount: row.amount,
      totalCount: row.totalCount,
      startTime: row.startTime,
      endTime: row.endTime,
      status: nextStatus,
    })
    ElMessage.success(nextStatus === 0 ? '已停止领取' : '已恢复领取')
    await loadCoupons()
  } catch {
    // The shared axios interceptor displays the error.
  }
}

async function removeCoupon(row: AdminCoupon) {
  if (row.claimedCount > 0) {
    ElMessage.warning('已被领取的优惠券不能删除')
    return
  }
  try {
    await ElMessageBox.confirm(`确定删除优惠券「${row.couponName}」吗？`, '删除优惠券', {
      type: 'warning',
    })
  } catch {
    return
  }
  try {
    await couponApi.remove(row.couponId)
    ElMessage.success('优惠券已删除')
    await loadCoupons()
  } catch {
    // The shared axios interceptor displays the error.
  }
}

onMounted(() => {
  loadCoupons()
})
</script>

<template>
  <div class="admin-page">
    <div class="admin-page-head">
      <div>
        <p class="eyebrow">COUPONS</p>
        <h1>优惠券管理</h1>
        <p>维护满减券模板；已被领取的优惠券仅可修改名称和领取状态，核心权益锁定。</p>
      </div>
      <el-button type="primary" :icon="Plus" @click="openCreate">新增优惠券</el-button>
    </div>

    <div class="filter-bar surface-card">
      <el-input
        v-model="keyword"
        class="keyword-input"
        placeholder="搜索优惠券名称"
        clearable
        :prefix-icon="Search"
        @keyup.enter="search"
        @clear="search"
      />
      <el-button type="primary" @click="search">查询</el-button>
    </div>

    <section class="table-panel surface-card">
      <el-table v-loading="loading" :data="coupons.content" stripe>
        <el-table-column prop="couponName" label="优惠券名称" min-width="200" />
        <el-table-column label="满减规则" width="170">
          <template #default="{ row }">
            满 ¥{{ formatMoney(row.threshold) }} 减 ¥{{ formatMoney(row.amount) }}
          </template>
        </el-table-column>
        <el-table-column label="发放 / 剩余" width="130">
          <template #default="{ row }">{{ row.totalCount }} / {{ row.remainCount }}</template>
        </el-table-column>
        <el-table-column prop="claimedCount" label="已领取" width="90" />
        <el-table-column label="有效期" min-width="250">
          <template #default="{ row }">
            {{ formatDateTime(row.startTime) }} 至 {{ formatDateTime(row.endTime) }}
          </template>
        </el-table-column>
        <el-table-column label="领取状态" width="110">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'info'" effect="light" size="small">
              {{ row.status === 1 ? '可领取' : '停止领取' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="250" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button link type="primary" @click="toggleReceiving(row)">
              {{ row.status === 1 ? '停止领取' : '恢复领取' }}
            </el-button>
            <el-button link type="danger" :disabled="row.claimedCount > 0" @click="removeCoupon(row)">
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="coupons.total > 0" class="pagination-wrap">
        <el-pagination
          background
          layout="prev, pager, next, total"
          :total="coupons.total"
          :page-size="pageSize"
          :current-page="page"
          @current-change="changePage"
        />
      </div>
    </section>

    <el-dialog v-model="dialogVisible" :title="dialogTitle" width="580px">
      <el-alert
        v-if="locked"
        type="info"
        :closable="false"
        show-icon
        title="已有用户领取该优惠券，仅可修改名称和领取状态；门槛、抵扣金额、发放总量和有效期已锁定。"
        class="locked-alert"
      />
      <el-form label-width="98px" class="coupon-form">
        <el-form-item label="优惠券名称" required>
          <el-input v-model="form.couponName" maxlength="100" placeholder="例如：全场满减券" />
        </el-form-item>
        <el-form-item label="使用门槛" required>
          <el-input-number
            v-model="form.threshold"
            :min="0.01"
            :precision="2"
            :step="10"
            :disabled="locked"
          />
          <span class="form-hint">订单商品小计满该金额可用</span>
        </el-form-item>
        <el-form-item label="抵扣金额" required>
          <el-input-number
            v-model="form.amount"
            :min="0.01"
            :precision="2"
            :step="1"
            :disabled="locked"
          />
          <span class="form-hint">不能大于使用门槛</span>
        </el-form-item>
        <el-form-item label="发放总量" required>
          <el-input-number v-model="form.totalCount" :min="1" :step="1" :disabled="locked" />
          <span class="form-hint">每人每券限领一张</span>
        </el-form-item>
        <el-form-item label="生效时间" required>
          <el-date-picker
            v-model="form.startTime"
            type="datetime"
            value-format="YYYY-MM-DDTHH:mm:ss"
            :disabled="locked"
            placeholder="选择生效时间"
          />
        </el-form-item>
        <el-form-item label="失效时间" required>
          <el-date-picker
            v-model="form.endTime"
            type="datetime"
            value-format="YYYY-MM-DDTHH:mm:ss"
            :disabled="locked"
            placeholder="选择失效时间"
          />
        </el-form-item>
        <el-form-item label="领取状态">
          <el-radio-group v-model="form.status">
            <el-radio :value="1">可领取</el-radio>
            <el-radio :value="0">停止领取</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveCoupon">保存</el-button>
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
  letter-spacing: 0.2em;
}

.admin-page-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 18px;
  margin-bottom: 20px;
}

.admin-page-head h1 {
  margin: 0;
  color: var(--deep);
  font-size: 30px;
  letter-spacing: 0.04em;
}

.admin-page-head p:last-child {
  margin: 8px 0 0;
  color: #938071;
  font-size: 13px;
}

.filter-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: center;
  padding: 14px 16px;
  margin-bottom: 18px;
}

.keyword-input {
  width: 320px;
  max-width: 100%;
}

.table-panel {
  padding: 18px 20px;
}

.pagination-wrap {
  display: flex;
  justify-content: center;
  margin-top: 20px;
}

.locked-alert {
  margin-bottom: 18px;
}

.coupon-form :deep(.el-date-editor) {
  width: 100%;
}

.form-hint {
  margin-left: 12px;
  color: #a18a77;
  font-size: 12px;
}

@media (max-width: 760px) {
  .admin-page-head {
    align-items: flex-start;
    flex-direction: column;
  }
}
</style>
