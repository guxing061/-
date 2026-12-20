<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ArrowLeft, Picture, ShoppingCart } from '@element-plus/icons-vue'
import { catalogApi, type ProductDetail, type Sku } from '../api'
import { formatDateTime, formatMoney } from '../utils/format'
import { useAuthStore } from '../stores/auth'
import { useCartStore } from '../stores/cart'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const cart = useCartStore()

const product = ref<ProductDetail | null>(null)
const loading = ref(true)
const adding = ref(false)
const selectedSkuId = ref<number | null>(null)
const quantity = ref(1)

const selectedSku = computed<Sku | undefined>(() =>
  product.value?.skus.find((sku) => sku.skuId === selectedSkuId.value),
)
const maxQuantity = computed(() => Math.max(1, selectedSku.value?.stock ?? 1))
const displayPrice = computed(
  () => selectedSku.value?.price ?? product.value?.skus[0]?.price ?? 0,
)

async function load(id: number) {
  loading.value = true
  product.value = null
  try {
    const detail = await catalogApi.product(id)
    product.value = detail
    const firstAvailable = detail.skus.find((sku) => sku.stock > 0) ?? detail.skus[0]
    selectedSkuId.value = firstAvailable?.skuId ?? null
    quantity.value = 1
  } catch {
    product.value = null
  } finally {
    loading.value = false
  }
}

function selectSku(sku: Sku) {
  if (sku.stock <= 0) return
  selectedSkuId.value = sku.skuId
  quantity.value = 1
}

async function addToCart() {
  if (!product.value || !selectedSku.value) return
  if (!auth.isLoggedIn) {
    ElMessage.warning('请先登录后再加入购物车')
    await router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  if (selectedSku.value.stock <= 0) {
    ElMessage.warning('该规格暂时缺货')
    return
  }
  if (quantity.value < 1 || quantity.value > selectedSku.value.stock) {
    ElMessage.warning('购买数量不能超过库存')
    return
  }
  adding.value = true
  try {
    await cart.addItem(selectedSku.value.skuId, quantity.value)
    ElMessage.success('已加入购物车')
  } catch {
    // The shared axios interceptor displays the error.
  } finally {
    adding.value = false
  }
}

onMounted(() => {
  load(Number(route.params.id))
})

watch(
  () => route.params.id,
  (id) => {
    if (id) load(Number(id))
  },
)
</script>

<template>
  <div class="page-container">
    <router-link to="/products" class="back-link">
      <el-icon><ArrowLeft /></el-icon>
      返回商品列表
    </router-link>

    <div v-loading="loading" class="detail-wrap">
      <template v-if="product">
        <div class="detail-layout">
          <section class="gallery">
            <div v-if="product.images.length" class="carousel-box">
              <el-carousel height="470px" :interval="5000" indicator-position="outside">
                <el-carousel-item v-for="image in product.images" :key="image.imageId">
                  <img :src="image.imageUrl" :alt="product.productName" class="main-image" />
                </el-carousel-item>
              </el-carousel>
            </div>
            <div v-else class="image-placeholder">
              <el-icon :size="54"><Picture /></el-icon>
              <span>暂无商品图片</span>
            </div>
          </section>

          <section class="info-panel">
            <div class="product-tags">
              <el-tag type="danger" effect="light" round>{{ product.categoryName }}</el-tag>
              <el-tag v-if="product.brand" effect="plain" round>{{ product.brand }}</el-tag>
            </div>
            <h1>{{ product.productName }}</h1>
            <div class="rating-line">
              <el-rate :model-value="Number(product.rating)" disabled allow-half />
              <span class="rating-number">{{ Number(product.rating).toFixed(1) }}</span>
              <span class="muted">{{ product.reviewCount }} 条用户评价</span>
            </div>
            <p class="description">{{ product.description || '精选好物，欢迎查看商品详情。' }}</p>

            <div class="price-panel">
              <div>
                <span class="price-label">当前售价</span>
                <span class="price big-price">¥{{ formatMoney(displayPrice) }}</span>
              </div>
              <span class="stock-label" :class="{ empty: (selectedSku?.stock ?? 0) <= 0 }">
                {{ (selectedSku?.stock ?? 0) > 0 ? `库存 ${selectedSku?.stock} 件` : '暂时缺货' }}
              </span>
            </div>

            <div class="option-block">
              <div class="option-title">选择规格</div>
              <div class="sku-list">
                <button
                  v-for="sku in product.skus"
                  :key="sku.skuId"
                  type="button"
                  class="sku-option"
                  :class="{ active: selectedSkuId === sku.skuId, disabled: sku.stock <= 0 }"
                  :disabled="sku.stock <= 0"
                  @click="selectSku(sku)"
                >
                  <span>{{ sku.spec }}</span>
                  <small>¥{{ formatMoney(sku.price) }} · 库存 {{ sku.stock }}</small>
                </button>
              </div>
            </div>

            <div class="quantity-row">
              <span class="option-title">购买数量</span>
              <el-input-number
                v-model="quantity"
                :min="1"
                :max="maxQuantity"
                :disabled="!selectedSku || selectedSku.stock <= 0"
              />
              <span class="muted">单次购买不超过库存</span>
            </div>

            <div class="action-row">
              <el-button
                type="primary"
                size="large"
                :loading="adding"
                :disabled="!selectedSku || selectedSku.stock <= 0"
                @click="addToCart"
              >
                <el-icon><ShoppingCart /></el-icon>
                加入购物车
              </el-button>
              <router-link to="/cart">
                <el-button size="large">去购物车</el-button>
              </router-link>
            </div>

            <div class="service-note">
              <span>模拟支付</span>
              <span>30 分钟支付时限</span>
              <span>支持优惠券</span>
              <span>售后模拟退款</span>
            </div>
          </section>
        </div>

        <section class="reviews-card surface-card">
          <div class="reviews-head">
            <div>
              <p class="eyebrow">CUSTOMER VOICES</p>
              <h2>用户评价</h2>
            </div>
            <div class="reviews-summary">
              <strong>{{ Number(product.rating).toFixed(1) }}</strong>
              <span>/ 5.0 · {{ product.reviewCount }} 条评价</span>
            </div>
          </div>
          <div v-if="product.reviews.length" class="review-list">
            <article v-for="review in product.reviews" :key="review.reviewId" class="review-item">
              <div class="review-avatar">{{ review.username.slice(0, 1).toUpperCase() }}</div>
              <div class="review-main">
                <div class="review-top">
                  <strong>{{ review.username }}</strong>
                  <el-rate :model-value="review.rating" disabled size="small" />
                  <span class="review-time">{{ formatDateTime(review.createTime) }}</span>
                </div>
                <div class="review-spec">{{ review.skuSpec }}</div>
                <p>{{ review.content || '用户没有填写文字评价，但留下了星星评分。' }}</p>
              </div>
            </article>
          </div>
          <el-empty v-else description="还没有用户评价，期待你的分享" :image-size="90" />
        </section>
      </template>
      <el-empty v-else-if="!loading" description="商品不存在或已下架">
        <router-link to="/products"><el-button type="primary">返回商品列表</el-button></router-link>
      </el-empty>
    </div>
  </div>
</template>

<style scoped>
.back-link {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  margin-bottom: 18px;
  color: #927b69;
  font-size: 13px;
}

.back-link:hover {
  color: var(--accent);
}

.detail-wrap {
  min-height: 300px;
}

.detail-layout {
  display: grid;
  grid-template-columns: minmax(0, 1.05fr) minmax(0, 0.95fr);
  gap: 30px;
  align-items: start;
}

.gallery,
.info-panel {
  background: var(--card);
  border: 1px solid var(--line);
  border-radius: 22px;
  box-shadow: 0 14px 45px rgba(81, 52, 32, 0.05);
}

.gallery {
  overflow: hidden;
  padding: 12px;
}

.carousel-box :deep(.el-carousel__container) {
  border-radius: 16px;
  overflow: hidden;
}

.main-image {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.image-placeholder {
  height: 470px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  border-radius: 16px;
  background: linear-gradient(135deg, #f2e5d5, #e6d0b8);
  color: #a98b74;
  font-size: 13px;
}

.info-panel {
  padding: 28px;
}

.product-tags {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

.info-panel h1 {
  margin: 14px 0 0;
  color: var(--deep);
  font-size: clamp(25px, 2.6vw, 34px);
  line-height: 1.35;
  letter-spacing: 0.03em;
}

.rating-line {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-top: 12px;
  font-size: 12px;
}

.rating-number {
  color: #b7781c;
  font-size: 15px;
  font-weight: 700;
}

.description {
  margin: 16px 0 0;
  color: #806d5e;
  font-size: 13px;
  line-height: 1.85;
}

.price-panel {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  margin-top: 22px;
  padding: 17px 18px;
  border-radius: 15px;
  background: linear-gradient(135deg, #fbede3, #fff7ed);
  border: 1px solid #f1dfcc;
}

.price-label {
  display: block;
  color: #9f7d66;
  font-size: 11px;
  letter-spacing: 0.1em;
}

.big-price {
  display: block;
  margin-top: 4px;
  font-size: 30px;
  line-height: 1.1;
}

.stock-label {
  color: #788a5f;
  font-size: 12px;
}

.stock-label.empty {
  color: #bd5846;
}

.option-block {
  margin-top: 23px;
}

.option-title {
  margin-bottom: 10px;
  color: #5e4737;
  font-size: 13px;
  font-weight: 700;
}

.sku-list {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.sku-option {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
  min-width: 158px;
  padding: 11px 13px;
  text-align: left;
  border: 1px solid #e9dbcd;
  border-radius: 12px;
  background: #fffaf3;
  color: #584235;
  font-size: 13px;
  cursor: pointer;
  transition: border-color 0.2s ease, background 0.2s ease, box-shadow 0.2s ease;
}

.sku-option small {
  color: #a08a78;
  font-size: 11px;
}

.sku-option:hover:not(:disabled),
.sku-option.active {
  border-color: #c76345;
  background: #fbebe3;
  box-shadow: 0 0 0 2px rgba(191, 74, 47, 0.08);
}

.sku-option.active {
  color: #8d3722;
  font-weight: 700;
}

.sku-option.disabled {
  opacity: 0.5;
  cursor: not-allowed;
  text-decoration: line-through;
}

.quantity-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  margin-top: 23px;
}

.quantity-row .option-title {
  margin: 0;
}

.quantity-row .muted {
  font-size: 12px;
}

.action-row {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin-top: 24px;
}

.action-row .el-button {
  min-width: 144px;
}

.service-note {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 15px;
  margin-top: 24px;
  padding-top: 17px;
  border-top: 1px dashed #eadccc;
  color: #9a8270;
  font-size: 11px;
}

.service-note span::before {
  content: '·';
  margin-right: 5px;
  color: #c66a4e;
}

.reviews-card {
  margin-top: 28px;
  padding: 26px 28px;
}

.reviews-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-end;
  gap: 20px;
  padding-bottom: 18px;
  border-bottom: 1px solid #eee2d5;
}

.eyebrow {
  margin: 0;
  color: #b38f70;
  font-size: 10px;
  font-weight: 700;
  letter-spacing: 0.22em;
}

.reviews-head h2 {
  margin: 7px 0 0;
  color: var(--deep);
  font-size: 22px;
}

.reviews-summary {
  display: flex;
  align-items: baseline;
  gap: 7px;
  color: #9a8472;
  font-size: 12px;
}

.reviews-summary strong {
  color: #af6b1d;
  font-size: 22px;
}

.review-list {
  display: flex;
  flex-direction: column;
}

.review-item {
  display: flex;
  gap: 13px;
  padding: 18px 0;
  border-bottom: 1px solid #f1e8de;
}

.review-item:last-child {
  border-bottom: 0;
}

.review-avatar {
  width: 38px;
  height: 38px;
  flex-shrink: 0;
  display: grid;
  place-items: center;
  border-radius: 50%;
  background: #f0dfd0;
  color: #8b5137;
  font-weight: 700;
}

.review-main {
  flex: 1;
  min-width: 0;
}

.review-top {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  color: #604a3c;
  font-size: 13px;
}

.review-time {
  margin-left: auto;
  color: #ad9785;
  font-size: 11px;
}

.review-spec {
  margin-top: 5px;
  color: #a28b79;
  font-size: 11px;
}

.review-main p {
  margin: 8px 0 0;
  color: #705b4c;
  font-size: 13px;
  line-height: 1.75;
}

@media (max-width: 900px) {
  .detail-layout {
    grid-template-columns: 1fr;
  }

  .carousel-box :deep(.el-carousel__container) {
    height: 360px !important;
  }

  .info-panel {
    padding: 22px;
  }
}

@media (max-width: 560px) {
  .reviews-card {
    padding: 20px;
  }

  .reviews-head {
    align-items: flex-start;
    flex-direction: column;
  }

  .review-time {
    width: 100%;
    margin-left: 0;
  }
}
</style>
