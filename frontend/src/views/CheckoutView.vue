<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Location, Plus, Picture } from '@element-plus/icons-vue'
import { addressApi, couponApi, orderApi, type Address, type MyCoupon } from '../api'
import { formatDateTime, formatMoney } from '../utils/format'
import { useCartStore } from '../stores/cart'
import AddressDialog from '../components/AddressDialog.vue'

const cart = useCartStore()
const router = useRouter()

const loading = ref(true)
const submitting = ref(false)
const addresses = ref<Address[]>([])
const myCoupons = ref<MyCoupon[]>([])
const selectedAddressId = ref<number | null>(null)
const selectedCouponId = ref(0)
const addressDialogVisible = ref(false)

const subtotal = computed(() => cart.selectedTotal)
const eligibleCoupons = computed(() =>
  myCoupons.value.filter((coupon) => coupon.status === 0 && coupon.threshold <= subtotal.value),
)
const selectedCoupon = computed(
  () => myCoupons.value.find((coupon) => coupon.ucId === selectedCouponId.value) ?? null,
)
const discount = computed(() => selectedCoupon.value?.amount ?? 0)
const payable = computed(() => Math.max(0, subtotal.value - discount.value))

async function loadData() {
  loading.value = true
  try {
    await cart.loadCart()
    const [addressList, couponList] = await Promise.all([addressApi.list(), couponApi.my()])
    addresses.value = addressList
    myCoupons.value = couponList
    if (!addresses.value.some((address) => address.addrId === selectedAddressId.value)) {
      const preferred = addresses.value.find((address) => address.isDefault) ?? addresses.value[0]
      selectedAddressId.value = preferred?.addrId ?? null
    }
  } catch {
    // The shared axios interceptor displays the error.
  } finally {
    loading.value = false
  }
}

async function refreshAddresses() {
  try {
    addresses.value = await addressApi.list()
    if (!addresses.value.some((address) => address.addrId === selectedAddressId.value)) {
      const preferred = addresses.value.find((address) => address.isDefault) ?? addresses.value[0]
      selectedAddressId.value = preferred?.addrId ?? null
    }
  } catch {
    // The shared axios interceptor displays the error.
  }
}

async function submitOrder() {
  if (!selectedAddressId.value) {
    ElMessage.warning('请选择收货地址')
    return
  }
  if (cart.selectedItems.length === 0) {
    ElMessage.warning('请先在购物车勾选要结算的商品')
    return
  }
  if (
    selectedCoupon.value &&
    (selectedCoupon.value.status !== 0 || selectedCoupon.value.threshold > subtotal.value)
  ) {
    ElMessage.warning('所选优惠券不满足当前订单的使用条件')
    return
  }
  submitting.value = true
  try {
    const result = await orderApi.place({
      addressId: selectedAddressId.value,
      ucId: selectedCouponId.value || null,
      items: cart.selectedItems.map((item) => ({ skuId: item.skuId, quantity: item.quantity })),
    })
    ElMessage.success('订单提交成功')
    cart.clearSelection()
    await cart.loadCart().catch(() => {})
    await router.push({ path: '/orders', query: { pay: String(result.orderId) } })
  } catch {
    // The shared axios interceptor displays the error.
  } finally {
    submitting.value = false
  }
}

onMounted(() => {
  loadData()
})
</script>

<template>
  <div class="page-container">
    <div class="page-heading">
      <div>
        <p class="eyebrow">CHECKOUT</p>
        <h1>确认订单</h1>
        <p>核对收货地址、商品清单和优惠券，提交后请在 30 分钟内完成模拟支付。</p>
      </div>
    </div>

    <div v-loading="loading" class="checkout-body">
      <div v-if="!loading && cart.selectedItems.length === 0" class="empty-checkout surface-card">
        <el-empty description="还没有勾选要结算的商品" :image-size="110">
          <el-button type="primary" @click="router.push('/cart')">返回购物车勾选</el-button>
        </el-empty>
      </div>

      <div v-else-if="!loading" class="checkout-layout">
        <div class="checkout-main">
          <section class="checkout-card surface-card">
            <div class="checkout-card-head">
              <div class="card-title">
                <el-icon><Location /></el-icon>
                <h2>收货地址</h2>
              </div>
              <el-button text type="primary" :icon="Plus" @click="addressDialogVisible = true">
                新增地址
              </el-button>
            </div>
            <div v-if="addresses.length" class="address-options">
              <label
                v-for="address in addresses"
                :key="address.addrId"
                class="address-option"
                :class="{ active: selectedAddressId === address.addrId }"
              >
                <input v-model="selectedAddressId" type="radio" :value="address.addrId" />
                <span class="address-radio"></span>
                <div class="address-content">
                  <div class="address-top">
                    <strong>{{ address.receiver }}</strong>
                    <span>{{ address.phone }}</span>
                    <el-tag v-if="address.isDefault" type="danger" size="small" effect="light" round>
                      默认
                    </el-tag>
                  </div>
                  <p>{{ address.detail }}</p>
                </div>
              </label>
            </div>
            <el-empty v-else description="还没有收货地址，请先新增" :image-size="70" />
          </section>

          <section class="checkout-card surface-card">
            <div class="checkout-card-head">
              <div class="card-title">
                <el-icon><Picture /></el-icon>
                <h2>商品清单</h2>
              </div>
              <span class="muted">已选 {{ cart.selectedQuantity }} 件</span>
            </div>
            <div class="checkout-items">
              <article v-for="item in cart.selectedItems" :key="item.cartId" class="checkout-item">
                <div class="item-cover">
                  <img v-if="item.imageUrl" :src="item.imageUrl" :alt="item.productName" />
                  <el-icon v-else :size="28"><Picture /></el-icon>
                </div>
                <div class="item-info">
                  <strong>{{ item.productName }}</strong>
                  <span>{{ item.spec }}</span>
                </div>
                <div class="item-price">¥{{ formatMoney(item.price) }} × {{ item.quantity }}</div>
                <div class="item-subtotal">¥{{ formatMoney(item.subtotal) }}</div>
              </article>
            </div>
          </section>

          <section class="checkout-card surface-card">
            <div class="checkout-card-head">
              <div class="card-title">
                <el-icon><Location /></el-icon>
                <h2>优惠券</h2>
              </div>
              <span class="muted">满减门槛按商品小计计算</span>
            </div>
            <el-select v-model="selectedCouponId" class="coupon-select" placeholder="选择优惠券">
              <el-option :value="0" label="不使用优惠券" />
              <el-option
                v-for="coupon in eligibleCoupons"
                :key="coupon.ucId"
                :value="coupon.ucId"
                :label="`${coupon.couponName}（可减 ¥${formatMoney(coupon.amount)}）`"
              />
            </el-select>
            <p v-if="eligibleCoupons.length === 0" class="coupon-empty">
              当前订单金额暂无可用优惠券，可前往领券中心领取。
            </p>
            <p v-else class="coupon-tip">
              已按当前商品小计筛出可用券；每个订单只能使用一张优惠券，不叠加。
            </p>
            <div v-if="selectedCoupon" class="coupon-chosen">
              <span>{{ selectedCoupon.couponName }}</span>
              <span>有效期至 {{ formatDateTime(selectedCoupon.endTime) }}</span>
            </div>
          </section>
        </div>

        <aside class="checkout-summary surface-card">
          <h2>订单金额</h2>
          <div class="summary-row">
            <span>商品小计</span>
            <strong>¥{{ formatMoney(subtotal) }}</strong>
          </div>
          <div class="summary-row">
            <span>优惠券抵扣</span>
            <strong class="discount">- ¥{{ formatMoney(discount) }}</strong>
          </div>
          <div class="summary-total">
            <span>应付金额</span>
            <strong>¥{{ formatMoney(payable) }}</strong>
          </div>
          <el-button
            type="primary"
            size="large"
            class="submit-button"
            :loading="submitting"
            :disabled="cart.selectedItems.length === 0"
            @click="submitOrder"
          >
            提交订单
          </el-button>
          <p class="summary-note">
            这是课程设计演示系统，不会产生真实扣款。提交成功后可在订单列表中完成模拟支付。
          </p>
        </aside>
      </div>
    </div>

    <AddressDialog v-model="addressDialogVisible" :address="null" @saved="refreshAddresses" />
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

.checkout-body {
  min-height: 340px;
}

.checkout-layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 310px;
  gap: 20px;
  align-items: start;
}

.checkout-main {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.checkout-card {
  padding: 20px 22px;
}

.checkout-card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 15px;
}

.card-title {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--accent);
}

.card-title h2 {
  margin: 0;
  color: var(--deep);
  font-size: 18px;
}

.address-options {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 11px;
}

.address-option {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 13px;
  border: 1px solid #eadccc;
  border-radius: 13px;
  background: #fffaf3;
  cursor: pointer;
  transition: border-color 0.2s ease, background 0.2s ease;
}

.address-option.active {
  border-color: #c96c52;
  background: #fbede6;
  box-shadow: 0 0 0 2px rgba(191, 74, 47, 0.07);
}

.address-option input {
  position: absolute;
  opacity: 0;
}

.address-radio {
  width: 16px;
  height: 16px;
  flex-shrink: 0;
  margin-top: 2px;
  border: 1.5px solid #c9b4a0;
  border-radius: 50%;
  background: #fff;
}

.address-option.active .address-radio {
  border: 5px solid #bf4a2f;
}

.address-content {
  min-width: 0;
}

.address-top {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  color: #4e382b;
  font-size: 13px;
}

.address-top span {
  color: #998271;
  font-size: 12px;
}

.address-content p {
  margin: 7px 0 0;
  color: #8c7564;
  font-size: 12px;
  line-height: 1.65;
}

.checkout-items {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.checkout-item {
  display: flex;
  align-items: center;
  gap: 13px;
  padding: 11px;
  border-radius: 12px;
  background: #fff9f1;
}

.item-cover {
  width: 64px;
  height: 52px;
  flex-shrink: 0;
  display: grid;
  place-items: center;
  overflow: hidden;
  border-radius: 9px;
  background: #f1e2d2;
  color: #b2947c;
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
  overflow: hidden;
  color: #443026;
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.item-info span {
  color: #a08a78;
  font-size: 11px;
}

.item-price {
  color: #9b8371;
  font-size: 12px;
  white-space: nowrap;
}

.item-subtotal {
  min-width: 78px;
  color: #4d3628;
  font-size: 14px;
  font-weight: 700;
  text-align: right;
  white-space: nowrap;
}

.coupon-select {
  width: 100%;
}

.coupon-tip,
.coupon-empty {
  margin: 11px 0 0;
  color: #a18a77;
  font-size: 12px;
}

.coupon-chosen {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  gap: 8px;
  margin-top: 13px;
  padding: 10px 12px;
  border-radius: 10px;
  background: #fbede5;
  color: #a3543d;
  font-size: 12px;
}

.checkout-summary {
  position: sticky;
  top: 94px;
  padding: 22px;
}

.checkout-summary h2 {
  margin: 0 0 6px;
  color: var(--deep);
  font-size: 19px;
}

.summary-row {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  margin-top: 15px;
  color: #8a7566;
  font-size: 13px;
}

.summary-row strong {
  color: #5c4536;
}

.summary-row .discount {
  color: #ad563d;
}

.summary-total {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
  gap: 12px;
  margin-top: 19px;
  padding-top: 17px;
  border-top: 1px dashed #e6d6c7;
  color: #6a5140;
  font-size: 14px;
}

.summary-total strong {
  color: var(--accent);
  font-size: 27px;
}

.submit-button {
  width: 100%;
  height: 46px;
  margin-top: 20px;
  letter-spacing: 0.08em;
}

.summary-note {
  margin: 15px 0 0;
  color: #a18b79;
  font-size: 11px;
  line-height: 1.75;
}

.empty-checkout {
  padding: 20px 0 30px;
}

@media (max-width: 960px) {
  .checkout-layout {
    grid-template-columns: 1fr;
  }

  .checkout-summary {
    position: static;
  }
}

@media (max-width: 680px) {
  .address-options {
    grid-template-columns: 1fr;
  }

  .checkout-card {
    padding: 17px;
  }

  .checkout-item {
    flex-wrap: wrap;
  }

  .item-info {
    flex-basis: calc(100% - 80px);
  }

  .item-price {
    margin-left: 77px;
  }
}
</style>
