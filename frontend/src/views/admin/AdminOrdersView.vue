<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  orderApi,
  type AdminOrderSummary,
  type OrderDetail,
  type PageData,
  type QueryParams,
} from '../../api'
import {
  formatDateTime,
  formatMoney,
  orderStatusOptions,
  orderStatusTagType,
  payMethodText,
} from '../../utils/format'

const pageSize = 8
const loading = ref(false)
const statusFilter = ref('')
const orderNo = ref('')
const username = ref('')
const page = ref(1)
const orders = ref<PageData<AdminOrderSummary>>({
  content: [],
  total: 0,
  page: 1,
  size: pageSize,
  totalPages: 0,
})
const statusOptions = orderStatusOptions.filter((option) => option.value !== '')

const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref<OrderDetail | null>(null)
const shipping = ref(false)

async function loadOrders() {
  loading.value = true
  try {
    const params: QueryParams = {
      page: page.value,
      size: pageSize,
      status: statusFilter.value ? Number(statusFilter.value) : undefined,
      orderNo: orderNo.value.trim() || undefined,
      username: username.value.trim() || undefined,
    }
    orders.value = await orderApi.adminList(params)
  } catch {
    // The shared axios interceptor displays the error.
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  loadOrders()
}

function resetFilters() {
  statusFilter.value = ''
  orderNo.value = ''
  username.value = ''
  page.value = 1
  loadOrders()
}

function changePage(value: number) {
  page.value = value
  loadOrders()
}

async function loadDetail(orderId: number) {
  detailLoading.value = true
  try {
    detail.value = await orderApi.adminDetail(orderId)
  } catch {
    // The shared axios interceptor displays the error.
  } finally {
    detailLoading.value = false
  }
}

async function openDetail(order: AdminOrderSummary) {
  detail.value = null
  detailVisible.value = true
  await loadDetail(order.orderId)
}

async function shipOrder(orderId: number) {
  try {
    await ElMessageBox.confirm(
      '确认该订单已经安排发货吗？发货后买家可以确认收货并评价。',
      '订单发货',
      { type: 'info', confirmButtonText: '确认发货' },
    )
  } catch {
    return
  }
  shipping.value = true
  try {
    await orderApi.ship(orderId)
    ElMessage.success('订单已发货')
    await loadOrders()
    if (detailVisible.value && detail.value?.orderId === orderId) {
      await loadDetail(orderId)
    }
  } catch {
    // The shared axios interceptor displays the error.
  } finally {
    shipping.value = false
  }
}

onMounted(() => {
  loadOrders()
})
</script>

<template>
  <div class="admin-page">
    <div class="admin-page-head">
      <div>
        <p class="eyebrow">ORDERS</p>
        <h1>订单管理</h1>
        <p>查看订单详情并为已支付订单发货；管理员不代客退款，买家可自助取消或模拟退款。</p>
      </div>
    </div>

    <div class="filter-bar surface-card">
      <el-select v-model="statusFilter" class="status-select" placeholder="订单状态">
        <el-option label="全部状态" value="" />
        <el-option
          v-for="option in statusOptions"
          :key="String(option.value)"
          :label="option.label"
          :value="String(option.value)"
        />
      </el-select>
      <el-input v-model="orderNo" placeholder="订单号" clearable class="field-input" @keyup.enter="search" />
      <el-input v-model="username" placeholder="买家用户名" clearable class="field-input" @keyup.enter="search" />
      <el-button type="primary" @click="search">查询</el-button>
      <el-button @click="resetFilters">重置</el-button>
    </div>

    <section class="table-panel surface-card">
      <el-table v-loading="loading" :data="orders.content" stripe>
        <el-table-column prop="orderNo" label="订单号" min-width="190" />
        <el-table-column prop="username" label="买家" width="130" />
        <el-table-column prop="receiverName" label="收货人" width="110" />
        <el-table-column label="实付金额" width="120">
          <template #default="{ row }">¥{{ formatMoney(row.payAmount) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="orderStatusTagType(row.status)" effect="light" size="small">
              {{ row.statusText }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="下单时间" width="160">
          <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="支付时间" width="160">
          <template #default="{ row }">{{ formatDateTime(row.payTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="160" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
            <el-button
              v-if="row.status === 2"
              link
              type="primary"
              :loading="shipping"
              @click="shipOrder(row.orderId)"
            >
              发货
            </el-button>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="orders.total > 0" class="pagination-wrap">
        <el-pagination
          background
          layout="prev, pager, next, total"
          :total="orders.total"
          :page-size="pageSize"
          :current-page="page"
          @current-change="changePage"
        />
      </div>
    </section>

    <el-dialog v-model="detailVisible" title="订单详情" width="800px" @closed="detail = null">
      <div v-loading="detailLoading" class="detail-body">
        <template v-if="detail">
          <el-descriptions :column="2" border>
            <el-descriptions-item label="订单号">{{ detail.orderNo }}</el-descriptions-item>
            <el-descriptions-item label="订单状态">
              <el-tag :type="orderStatusTagType(detail.status)" effect="light" size="small">
                {{ detail.statusText }}
              </el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="买家">{{ detail.username }}（ID {{ detail.userId }}）</el-descriptions-item>
            <el-descriptions-item label="下单时间">{{ formatDateTime(detail.createTime) }}</el-descriptions-item>
            <el-descriptions-item label="收货人">
              {{ detail.receiverName }} / {{ detail.receiverPhone }}
            </el-descriptions-item>
            <el-descriptions-item label="支付时间">{{ formatDateTime(detail.payTime) }}</el-descriptions-item>
            <el-descriptions-item label="收货地址" :span="2">
              {{ detail.receiverAddr }}
            </el-descriptions-item>
            <el-descriptions-item label="商品合计">¥{{ formatMoney(detail.totalAmount) }}</el-descriptions-item>
            <el-descriptions-item label="优惠券抵扣">- ¥{{ formatMoney(detail.discount) }}</el-descriptions-item>
            <el-descriptions-item label="实付金额">
              <strong class="strong-price">¥{{ formatMoney(detail.payAmount) }}</strong>
            </el-descriptions-item>
            <el-descriptions-item label="使用优惠券">{{ detail.couponName || '未使用' }}</el-descriptions-item>
            <el-descriptions-item label="支付方式">{{ payMethodText(detail.payment?.payMethod) }}</el-descriptions-item>
            <el-descriptions-item label="支付流水">{{ detail.payment?.payNo || '—' }}</el-descriptions-item>
            <el-descriptions-item label="发货时间">{{ formatDateTime(detail.shipTime) }}</el-descriptions-item>
            <el-descriptions-item label="完成时间">{{ formatDateTime(detail.completeTime) }}</el-descriptions-item>
            <el-descriptions-item v-if="detail.cancelTime" label="取消时间">
              {{ formatDateTime(detail.cancelTime) }}
            </el-descriptions-item>
            <el-descriptions-item v-if="detail.refundTime" label="退款时间">
              {{ formatDateTime(detail.refundTime) }}
            </el-descriptions-item>
          </el-descriptions>
          <el-table :data="detail.items" border class="detail-items">
            <el-table-column prop="productName" label="商品" min-width="180" />
            <el-table-column prop="spec" label="规格" min-width="120" />
            <el-table-column label="成交价" width="110">
              <template #default="{ row }">¥{{ formatMoney(row.price) }}</template>
            </el-table-column>
            <el-table-column prop="quantity" label="数量" width="75" />
            <el-table-column label="小计" width="110">
              <template #default="{ row }">¥{{ formatMoney(row.subtotal) }}</template>
            </el-table-column>
          </el-table>
          <div v-if="detail.status === 2" class="dialog-actions">
            <el-button type="primary" :loading="shipping" @click="shipOrder(detail.orderId)">
              确认发货
            </el-button>
          </div>
        </template>
      </div>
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

.status-select {
  width: 150px;
}

.field-input {
  width: 200px;
}

.table-panel {
  padding: 18px 20px;
}

.pagination-wrap {
  display: flex;
  justify-content: center;
  margin-top: 20px;
}

.detail-body {
  min-height: 200px;
}

.detail-items {
  margin-top: 18px;
}

.strong-price {
  color: var(--accent);
}

.dialog-actions {
  display: flex;
  justify-content: flex-end;
  margin-top: 18px;
}
</style>
