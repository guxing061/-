<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Delete, Picture, ShoppingCart } from '@element-plus/icons-vue'
import { useCartStore } from '../stores/cart'
import { formatMoney } from '../utils/format'
import type { CartItem } from '../api'

const cart = useCartStore()
const router = useRouter()
const removingId = ref<number | null>(null)

const availableItems = computed(() => cart.items.filter((item) => item.available))
const selectAllChecked = computed(
  () =>
    availableItems.value.length > 0 &&
    availableItems.value.every((item) => cart.selectedIds.includes(item.cartId)),
)

async function changeQuantity(item: CartItem) {
  const value = Number(item.quantity)
  if (!Number.isFinite(value) || value < 1) {
    await cart.loadCart().catch(() => {})
    return
  }
  try {
    await cart.updateItem(item.cartId, value)
  } catch {
    await cart.loadCart().catch(() => {})
  }
}

function toggleAllSelection() {
  cart.selectAll(!selectAllChecked.value)
}

function toggleItemSelection(item: CartItem) {
  cart.toggleSelected(item.cartId, !cart.selectedIds.includes(item.cartId))
}

async function removeItem(item: CartItem) {
  removingId.value = item.cartId
  try {
    await cart.removeItem(item.cartId)
    ElMessage.success('已从购物车移除')
  } catch {
    // The shared axios interceptor displays the error.
  } finally {
    removingId.value = null
  }
}

async function clearCart() {
  try {
    await ElMessageBox.confirm('确定要清空购物车吗？', '清空购物车', { type: 'warning' })
  } catch {
    return
  }
  try {
    await cart.clearCart()
    ElMessage.success('购物车已清空')
  } catch {
    // The shared axios interceptor displays the error.
  }
}

function goCheckout() {
  if (cart.selectedItems.length === 0) {
    ElMessage.warning('请先勾选要结算的商品')
    return
  }
  router.push('/checkout')
}

onMounted(() => {
  cart.loadCart().catch(() => {})
})
</script>

<template>
  <div class="page-container">
    <div class="page-heading">
      <div>
        <p class="eyebrow">MY CART</p>
        <h1>购物车</h1>
        <p>勾选本次要结算的商品，数量会按规格库存进行校验。</p>
      </div>
      <router-link to="/products">
        <el-button round plain>继续逛逛</el-button>
      </router-link>
    </div>

    <div v-loading="!cart.loaded" class="cart-body">
      <template v-if="cart.loaded">
        <div v-if="cart.items.length" class="cart-layout">
          <section class="cart-list surface-card">
            <header class="cart-list-head">
              <el-checkbox
                :model-value="selectAllChecked"
                :indeterminate="cart.selectedIds.length > 0 && !selectAllChecked"
                @change="toggleAllSelection"
              >
                全选可结算商品
              </el-checkbox>
              <span class="list-count">共 {{ cart.items.length }} 种商品</span>
            </header>
            <div class="cart-items">
              <article v-for="item in cart.items" :key="item.cartId" class="cart-item">
                <el-checkbox
                  :model-value="cart.selectedIds.includes(item.cartId)"
                  :disabled="!item.available"
                  @change="toggleItemSelection(item)"
                />
                <router-link :to="`/products/${item.productId}`" class="item-cover">
                  <img v-if="item.imageUrl" :src="item.imageUrl" :alt="item.productName" />
                  <el-icon v-else :size="30"><Picture /></el-icon>
                </router-link>
                <div class="item-main">
                  <router-link :to="`/products/${item.productId}`" class="item-name">
                    {{ item.productName }}
                  </router-link>
                  <div class="item-spec">{{ item.spec }}</div>
                  <div class="item-unit">单价 ¥{{ formatMoney(item.price) }} · 库存 {{ item.stock }}</div>
                  <el-tag v-if="!item.available" type="danger" size="small" effect="light">
                    商品已下架或库存不足
                  </el-tag>
                </div>
                <div class="item-quantity">
                  <el-input-number
                    v-model="item.quantity"
                    size="small"
                    :min="1"
                    :max="Math.max(1, item.stock)"
                    :disabled="!item.available"
                    @change="changeQuantity(item)"
                  />
                </div>
                <div class="item-subtotal">¥{{ formatMoney(item.price * item.quantity) }}</div>
                <el-button
                  text
                  type="danger"
                  :icon="Delete"
                  :loading="removingId === item.cartId"
                  @click="removeItem(item)"
                >
                  移除
                </el-button>
              </article>
            </div>
            <footer class="cart-list-foot">
              <el-button text type="danger" @click="clearCart">清空购物车</el-button>
              <span class="muted">取消、退款或超时的订单会按规则返还库存和优惠券</span>
            </footer>
          </section>

          <aside class="cart-summary surface-card">
            <div class="summary-title">
              <el-icon><ShoppingCart /></el-icon>
              <h2>结算摘要</h2>
            </div>
            <div class="summary-row">
              <span>已选商品</span>
              <strong>{{ cart.selectedQuantity }} 件</strong>
            </div>
            <div class="summary-row">
              <span>商品小计</span>
              <strong>¥{{ formatMoney(cart.selectedTotal) }}</strong>
            </div>
            <div class="summary-total">
              <span>合计</span>
              <strong>¥{{ formatMoney(cart.selectedTotal) }}</strong>
            </div>
            <el-button type="primary" size="large" class="checkout-button" @click="goCheckout">
              去结算
            </el-button>
            <p class="summary-note">
              优惠券将在结算页选择；一单只能使用一张优惠券，满减门槛按商品小计判断。
            </p>
          </aside>
        </div>

        <div v-else class="empty-cart surface-card">
          <el-empty description="购物车还是空的" :image-size="120">
            <router-link to="/products"><el-button type="primary">去挑选商品</el-button></router-link>
          </el-empty>
        </div>
      </template>
    </div>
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

.cart-body {
  min-height: 320px;
}

.cart-layout {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 310px;
  gap: 20px;
  align-items: start;
}

.cart-list {
  overflow: hidden;
}

.cart-list-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  padding: 16px 20px;
  border-bottom: 1px solid #efe4d8;
  background: #fff9f1;
}

.list-count {
  color: #a08a78;
  font-size: 12px;
}

.cart-item {
  display: grid;
  grid-template-columns: auto 88px minmax(0, 1fr) 138px 100px auto;
  gap: 14px;
  align-items: center;
  padding: 18px 20px;
  border-bottom: 1px solid #f0e7dd;
}

.cart-item:last-child {
  border-bottom: 0;
}

.item-cover {
  width: 88px;
  height: 70px;
  display: grid;
  place-items: center;
  overflow: hidden;
  border-radius: 12px;
  background: #f4e7da;
  color: #b79a83;
}

.item-cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.item-main {
  min-width: 0;
}

.item-name {
  display: block;
  overflow: hidden;
  color: #422e23;
  font-size: 15px;
  font-weight: 700;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.item-name:hover {
  color: var(--accent);
}

.item-spec {
  margin-top: 5px;
  color: #8e7766;
  font-size: 12px;
}

.item-unit {
  margin: 5px 0 6px;
  color: #ad9683;
  font-size: 11px;
}

.item-subtotal {
  color: #4b3427;
  font-size: 15px;
  font-weight: 700;
  text-align: right;
  white-space: nowrap;
}

.cart-list-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 13px 20px;
  background: #fffaf3;
  border-top: 1px solid #efe4d8;
  font-size: 11px;
}

.cart-summary {
  position: sticky;
  top: 94px;
  padding: 22px;
}

.summary-title {
  display: flex;
  align-items: center;
  gap: 8px;
  padding-bottom: 15px;
  border-bottom: 1px solid #eee2d5;
  color: var(--accent);
}

.summary-title h2 {
  margin: 0;
  color: var(--deep);
  font-size: 19px;
}

.summary-row {
  display: flex;
  justify-content: space-between;
  margin-top: 15px;
  color: #8a7566;
  font-size: 13px;
}

.summary-row strong {
  color: #5c4536;
  font-weight: 600;
}

.summary-total {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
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

.checkout-button {
  width: 100%;
  height: 46px;
  margin-top: 19px;
  letter-spacing: 0.08em;
}

.summary-note {
  margin: 15px 0 0;
  color: #a18b79;
  font-size: 11px;
  line-height: 1.75;
}

.empty-cart {
  padding: 20px 0 32px;
}

@media (max-width: 1000px) {
  .cart-layout {
    grid-template-columns: 1fr;
  }

  .cart-summary {
    position: static;
  }
}

@media (max-width: 760px) {
  .cart-item {
    grid-template-columns: auto 70px minmax(0, 1fr) auto;
    gap: 10px;
  }

  .cart-item .item-quantity {
    grid-column: 2 / span 2;
    margin-left: 60px;
  }

  .cart-item .item-subtotal {
    grid-column: 4;
    grid-row: 1;
  }

  .cart-item > .el-button {
    grid-column: 2 / span 3;
    justify-self: start;
  }

  .cart-list-foot {
    align-items: flex-start;
    flex-direction: column;
  }
}
</style>
