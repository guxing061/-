<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Picture } from '@element-plus/icons-vue'
import {
  orderApi,
  type OrderDetail,
  type OrderItem,
  type OrderSummary,
  type PageData,
  type QueryParams,
} from '../api'
import {
  formatDateTime,
  formatMoney,
  orderStatusOptions,
  orderStatusTagType,
  payMethodText,
} from '../utils/format'

const route = useRoute()
const router = useRouter()
const pageSize = 6

const loading = ref(false)
const activeStatus = ref('')
const page = ref(1)
const orders = ref<PageData<OrderSummary>>({
  content: [],
  total: 0,
  page: 1,
  size: pageSize,
  totalPages: 0,
})

const payDialogVisible = ref(false)
const payingOrderId = ref<number | null>(null)
const payingOrderNo = ref('')
const payingAmount = ref(0)
const payMethod = ref(1)
const paying = ref(false)

const reviewDialogVisible = ref(false)
const reviewingOrderId = ref<number | null>(null)
const reviewingItem = ref<OrderItem | null>(null)
const reviewForm = reactive({ rating: 5, content: '' })
const submittingReview = ref(false)

async function loadOrders() {
  loading.value = true
  try {
    const params: QueryParams = { page: page.value, size: pageSize }
    if (activeStatus.value) params.status = Number(activeStatus.value)
    orders.value = await orderApi.list(params)
  } catch {
    // The shared axios interceptor displays the error.
  } finally {
    loading.value = false
  }
}

function handleTabChange(name: string | number) {
  activeStatus.value = String(name)
  page.value = 1
  loadOrders()
}

function changePage(value: number) {
  page.value = value
  loadOrders()
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

function openPay(order: { orderId: number; orderNo: string; payAmount: number }) {
  payingOrderId.value = order.orderId
  payingOrderNo.value = order.orderNo
  payingAmount.value = order.payAmount
  payMethod.value = 1
  payDialogVisible.value = true
}

async function confirmPay() {
  if (!payingOrderId.value) return
  paying.value = true
  try {
    await orderApi.pay(payingOrderId.value, payMethod.value)
    ElMessage.success('支付成功')
    payDialogVisible.value = false
    await loadOrders()
  } catch {
    // The shared axios interceptor displays the error; refresh to show a possible timeout close.
    await loadOrders()
  } finally {
    paying.value = false
  }
}

async function handleCancel(order: OrderSummary) {
  const isUnpaid = order.status === 1
  try {
    await ElMessageBox.confirm(
      isUnpaid
        ? '取消后库存和优惠券会返还，确定取消这笔订单吗？'
        : '已支付且未发货的订单可直接模拟退款，退款后库存和优惠券将按规则返还，确定继续吗？',
      isUnpaid ? '取消订单' : '申请退款',
      { type: 'warning', confirmButtonText: isUnpaid ? '取消订单' : '确认退款' },
    )
  } catch {
    return
  }
  try {
    await orderApi.cancel(order.orderId)
    ElMessage.success(isUnpaid ? '订单已取消' : '退款成功')
    await loadOrders()
  } catch {
    // The shared axios interceptor displays the error.
  }
}

async function handleConfirm(order: OrderSummary) {
  try {
    await ElMessageBox.confirm('确认已经收到商品了吗？确认后订单将完成，并可以评价商品。', '确认收货', {
      type: 'info',
      confirmButtonText: '确认收货',
    })
  } catch {
    return
  }
  try {
    await orderApi.confirm(order.orderId)
    ElMessage.success('确认收货成功')
    await loadOrders()
  } catch {
    // The shared axios interceptor displays the error.
  }
}

function openReview(order: OrderSummary, item: OrderItem) {
  reviewingOrderId.value = order.orderId
  reviewingItem.value = item
  reviewForm.rating = 5
  reviewForm.content = ''
  reviewDialogVisible.value = true
}

async function submitReview() {
  if (!reviewingOrderId.value || !reviewingItem.value) return
  if (reviewForm.rating < 1 || reviewForm.rating > 5) {
    ElMessage.warning('请选择 1 到 5 星评分')
    return
  }
  submittingReview.value = true
  try {
    await orderApi.review(reviewingOrderId.value, {
      skuId: reviewingItem.value.skuId,
      rating: reviewForm.rating,
      content: reviewForm.content.trim() || undefined,
    })
    ElMessage.success('评价成功')
    reviewDialogVisible.value = false
    await loadOrders()
  } catch {
    // The shared axios interceptor displays the error.
  } finally {
    submittingReview.value = false
  }
}

function openPayFromDetail(detail: OrderDetail) {
  if (detail.status === 1) openPay(detail)
}

onMounted(async () => {
  await loadOrders()
  const payId = Number(route.query.pay)
  if (payId > 0) {
    const target = orders.value.content.find((order) => order.orderId === payId)
    if (target?.status === 1) {
      openPay(target)
    } else if (!target) {
      try {
        const detail = await orderApi.detail(payId)
        openPayFromDetail(detail)
      } catch {
        // Order may belong to someone else or no longer exist.
      }
    }
    await router.replace({ path: '/orders' })
  }
})
</script>

<template>
  <div class="page-container">
    <div class="page-heading">
      <div>
        <p class="eyebrow">MY ORDERS</p>
        <h1>我的订单</h1>
        <p>查看订单状态，完成模拟支付、申请退款、确认收货和商品评价。</p>
      </div>
    </div>

    <el-tabs v-model="activeStatus" class="status-tabs" @tab-change="handleTabChange">
      <el-tab-pane
        v-for="option in orderStatusOptions"
        :key="String(option.value)"
        :label="option.label"
        :name="String(option.value)"
      />
    </el-tabs>

    <div v-loading="loading" class="orders-body">
      <template v-if="orders.content.length">
        <article v-for="order in orders.content" :key="order.orderId" class="order-card surface-card">
          <header class="order-head">
            <div class="order-ident">
              <span class="order-label">订单号</span>
              <strong>{{ order.orderNo }}</strong>
              <span class="order-time">下单于 {{ formatDateTime(order.createTime) }}</span>
            </div>
            <el-tag :type="orderStatusTagType(order.status)" effect="light" round>
              {{ order.statusText }}
            </el-tag>
          </header>

          <div class="order-items">
            <div v-for="item in order.items" :key="item.itemId" class="order-item">
              <div class="item-cover">
                <img v-if="item.imageUrl" :src="item.imageUrl" :alt="item.productName" />
                <el-icon v-else :size="28"><Picture /></el-icon>
              </div>
              <div class="item-info">
                <strong>{{ item.productName }}</strong>
                <span>{{ item.spec }}</span>
                <small>¥{{ formatMoney(item.price) }} × {{ item.quantity }}</small>
              </div>
              <div class="item-side">
                <div class="item-subtotal">¥{{ formatMoney(item.subtotal) }}</div>
                <el-button
                  v-if="order.status === 4 && !item.reviewed"
                  size="small"
                  link
                  type="primary"
                  @click="openReview(order, item)"
                >
                  评价商品
                </el-button>
                <el-tag v-if="order.status === 4 && item.reviewed" type="success" effect="plain" size="small">
                  已评价
                </el-tag>
              </div>
            </div>
          </div>

          <footer class="order-foot">
            <div class="order-amounts">
              <span>商品合计 ¥{{ formatMoney(order.totalAmount) }}</span>
              <span v-if="order.discount > 0" class="discount">优惠券 - ¥{{ formatMoney(order.discount) }}</span>
              <strong>实付 ¥{{ formatMoney(order.payAmount) }}</strong>
              <span v-if="order.payTime" class="pay-time">支付于 {{ formatDateTime(order.payTime) }}</span>
            </div>
            <div class="order-actions">
              <template v-if="order.status === 1">
                <el-button type="primary" @click="openPay(order)">去支付</el-button>
                <el-button @click="handleCancel(order)">取消订单</el-button>
              </template>
              <el-button v-if="order.status === 2" @click="handleCancel(order)">申请退款</el-button>
              <el-button v-if="order.status === 3" type="primary" @click="handleConfirm(order)">
                确认收货
              </el-button>
              <span v-if="order.status === 1" class="pay-hint">请在 30 分钟内支付</span>
            </div>
          </footer>
        </article>
        <div class="pagination-wrap">
          <el-pagination
            background
            layout="prev, pager, next, total"
            :total="orders.total"
            :page-size="pageSize"
            :current-page="page"
            @current-change="changePage"
          />
        </div>
      </template>
      <div v-else-if="!loading" class="empty-orders surface-card">
        <el-empty description="还没有订单，去挑选喜欢的商品吧" :image-size="110">
          <router-link to="/products"><el-button type="primary">去逛逛</el-button></router-link>
        </el-empty>
      </div>
    </div>

    <el-dialog v-model="payDialogVisible" title="订单支付" width="440px">
      <div class="pay-dialog">
        <p class="pay-line">
          订单号 <strong>{{ payingOrderNo }}</strong>
        </p>
        <p class="pay-amount">
          应付金额 <span>¥{{ formatMoney(payingAmount) }}</span>
        </p>
        <el-radio-group v-model="payMethod" class="pay-methods">
          <el-radio :value="1" border>微信支付</el-radio>
          <el-radio :value="2" border>支付宝</el-radio>
          <el-radio :value="3" border>余额支付</el-radio>
        </el-radio-group>
        <p class="pay-note">演示环境：三种支付方式均为模拟支付，不会产生真实扣款。</p>
      </div>
      <template #footer>
        <el-button @click="payDialogVisible = false">稍后支付</el-button>
        <el-button type="primary" :loading="paying" @click="confirmPay">
          确认支付 ¥{{ formatMoney(payingAmount) }}
        </el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="reviewDialogVisible" title="评价商品" width="500px">
      <div v-if="reviewingItem" class="review-dialog">
        <div class="review-product">
          <strong>{{ reviewingItem.productName }}</strong>
          <span>{{ reviewingItem.spec }}</span>
        </div>
        <div class="review-field">
          <span>商品评分</span>
          <el-rate v-model="reviewForm.rating" :max="5" show-text :texts="['非常差', '较差', '一般', '满意', '非常满意']" />
        </div>
        <el-input
          v-model="reviewForm.content"
          type="textarea"
          :rows="4"
          maxlength="500"
          show-word-limit
          placeholder="说说你的使用感受（选填）"
        />
        <p class="pay-note">每个已完成订单中的每种商品只能评价一次，提交后不可修改或删除。</p>
      </div>
      <template #footer>
        <el-button @click="reviewDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submittingReview" @click="submitReview">提交评价</el-button>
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

.status-tabs {
  margin-bottom: 4px;
}

.status-tabs :deep(.el-tabs__header) {
  margin-bottom: 16px;
}

.status-tabs :deep(.el-tabs__nav-wrap::after) {
  background-color: #e8dccf;
}

.orders-body {
  min-height: 300px;
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.order-card {
  overflow: hidden;
}

.order-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 14px;
  padding: 15px 20px;
  background: #fff9f1;
  border-bottom: 1px solid #efe4d8;
}

.order-ident {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 12px;
  min-width: 0;
}

.order-label {
  color: #ad9582;
  font-size: 11px;
  letter-spacing: 0.08em;
}

.order-ident strong {
  color: #473127;
  font-size: 12px;
  letter-spacing: 0.04em;
  word-break: break-all;
}

.order-time {
  color: #a38b77;
  font-size: 11px;
}

.order-items {
  padding: 0 20px;
}

.order-item {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 14px 0;
  border-bottom: 1px solid #f1e8de;
}

.order-item:last-child {
  border-bottom: 0;
}

.item-cover {
  width: 66px;
  height: 54px;
  flex-shrink: 0;
  display: grid;
  place-items: center;
  overflow: hidden;
  border-radius: 10px;
  background: #f2e4d5;
  color: #b59880;
}

.item-cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.item-info {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.item-info strong {
  color: #443026;
  font-size: 14px;
}

.item-info span,
.item-info small {
  color: #9d8675;
  font-size: 11px;
}

.item-side {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 5px;
  flex-shrink: 0;
}

.item-subtotal {
  color: #4f392b;
  font-size: 14px;
  font-weight: 700;
}

.order-foot {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  padding: 14px 20px;
  background: #fffbf5;
  border-top: 1px solid #efe4d8;
}

.order-amounts {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 6px 14px;
  color: #9b8270;
  font-size: 12px;
}

.order-amounts strong {
  color: var(--accent);
  font-size: 18px;
}

.order-amounts .discount {
  color: #ac573e;
}

.pay-time {
  color: #ac9582;
  font-size: 11px;
}

.order-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.pay-hint {
  color: #b28c6a;
  font-size: 11px;
}

.pagination-wrap {
  display: flex;
  justify-content: center;
  padding-top: 4px;
}

.empty-orders {
  padding: 20px 0 30px;
}

.pay-dialog {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.pay-line {
  margin: 0;
  color: #8e7766;
  font-size: 13px;
}

.pay-line strong {
  color: #4c3528;
  font-weight: 600;
}

.pay-amount {
  margin: 0;
  color: #5c4435;
  font-size: 14px;
}

.pay-amount span {
  margin-left: 8px;
  color: var(--accent);
  font-size: 27px;
  font-weight: 700;
}

.pay-methods {
  display: flex;
  flex-wrap: wrap;
  gap: 10px 0;
}

.pay-note {
  margin: 0;
  color: #a18a77;
  font-size: 12px;
  line-height: 1.7;
}

.review-dialog {
  display: flex;
  flex-direction: column;
  gap: 17px;
}

.review-product {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 11px 13px;
  border-radius: 10px;
  background: #fff8ee;
}

.review-product strong {
  color: #4a3326;
  font-size: 14px;
}

.review-product span {
  color: #9a8371;
  font-size: 12px;
}

.review-field {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
  color: #6d5545;
  font-size: 13px;
}

@media (max-width: 680px) {
  .order-head {
    align-items: flex-start;
    flex-direction: column;
  }

  .order-items {
    padding: 0 15px;
  }

  .order-item {
    align-items: flex-start;
  }

  .order-foot {
    align-items: flex-start;
    flex-direction: column;
    padding: 13px 15px;
  }
}
</style>

