<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ArrowRight, Present, ShoppingBag, Star } from '@element-plus/icons-vue'
import { catalogApi, type CategoryNode, type ProductListItem } from '../api'
import ProductCard from '../components/ProductCard.vue'

const categories = ref<CategoryNode[]>([])
const products = ref<ProductListItem[]>([])
const productTotal = ref(0)
const loading = ref(true)

onMounted(async () => {
  try {
    const [categoryList, page] = await Promise.all([
      catalogApi.categories(),
      catalogApi.products({ page: 1, size: 8, sort: 'default' }),
    ])
    categories.value = categoryList
    products.value = page.content
    productTotal.value = page.total
  } catch {
    // The shared axios interceptor displays the error.
  } finally {
    loading.value = false
  }
})
</script>

<template>
  <div class="home-page">
    <section class="hero">
      <div class="hero-inner">
        <div class="hero-copy">
          <p class="hero-eyebrow">CURATED FOR EVERYDAY</p>
          <h1>把平凡日常，<br />过成值得收藏的光景。</h1>
          <p class="hero-text">
            数码、服饰、零食，精选好物在此集合。领取优惠券，享受流畅的购物体验。
          </p>
          <div class="hero-actions">
            <router-link to="/products">
              <el-button type="primary" size="large" round>
                开始逛逛
                <el-icon class="el-icon--right"><ArrowRight /></el-icon>
              </el-button>
            </router-link>
            <router-link to="/coupons">
              <el-button size="large" round plain>领取优惠券</el-button>
            </router-link>
          </div>
          <div class="hero-stats">
            <div><strong>{{ productTotal }}</strong><span>在售好物</span></div>
            <div><strong>{{ categories.length }}</strong><span>商品大类</span></div>
            <div><strong>30 分钟</strong><span>订单支付时限</span></div>
          </div>
        </div>
        <div class="hero-visual">
          <div class="visual-main">
            <img :src="'/uploads/products/seed/p3-1.png'" alt="无线降噪耳机" />
          </div>
          <div class="visual-small">
            <img :src="'/uploads/products/seed/p5-1.png'" alt="印花短袖T恤" />
          </div>
          <div class="visual-note">
            <el-icon><Star /></el-icon>
            <span>每一件，都是认真挑选的日常</span>
          </div>
        </div>
      </div>
    </section>

    <div class="page-container home-content">
      <section class="home-section">
        <div class="home-section-head">
          <div>
            <p class="eyebrow">SHOP BY CATEGORY</p>
            <h2>按分类发现好物</h2>
          </div>
          <router-link to="/products" class="more-link">
            查看全部商品 <el-icon><ArrowRight /></el-icon>
          </router-link>
        </div>
        <div class="category-grid">
          <router-link
            v-for="(category, index) in categories"
            :key="category.id"
            :to="{ path: '/products', query: { categoryId: category.id } }"
            class="category-card"
          >
            <span class="category-index">{{ String(index + 1).padStart(2, '0') }}</span>
            <div>
              <h3>{{ category.name }}</h3>
              <p>{{ category.children.map((child) => child.name).join(' · ') || '精选好物' }}</p>
            </div>
            <el-icon class="category-arrow"><ArrowRight /></el-icon>
          </router-link>
        </div>
      </section>

      <section class="home-section">
        <div class="home-section-head">
          <div>
            <p class="eyebrow">FEATURED GOODS</p>
            <h2>本周精选</h2>
          </div>
          <router-link to="/products" class="more-link">
            更多好物 <el-icon><ArrowRight /></el-icon>
          </router-link>
        </div>
        <div v-loading="loading" class="product-grid">
          <ProductCard v-for="product in products" :key="product.productId" :product="product" />
        </div>
        <el-empty v-if="!loading && products.length === 0" description="暂时没有上架商品" />
      </section>

      <section class="service-strip">
        <div class="service-item">
          <el-icon><ShoppingBag /></el-icon>
          <div><strong>轻松购物</strong><span>购物车合并、优惠券抵扣，一步到位</span></div>
        </div>
        <div class="service-item">
          <el-icon><Present /></el-icon>
          <div><strong>优惠不停</strong><span>领券中心每日可领，满减更划算</span></div>
        </div>
        <div class="service-item">
          <el-icon><Star /></el-icon>
          <div><strong>真实评价</strong><span>完成订单后评价，分享使用感受</span></div>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.hero {
  background:
    radial-gradient(circle at 90% 10%, rgba(220, 151, 92, 0.24), transparent 25rem),
    linear-gradient(135deg, #392216, #21130d 70%);
  color: #fff6ea;
  overflow: hidden;
}

.hero-inner {
  width: min(1180px, 100% - 32px);
  min-height: 510px;
  margin: 0 auto;
  padding: 58px 0 54px;
  display: grid;
  grid-template-columns: 1.05fr 0.95fr;
  gap: 50px;
  align-items: center;
}

.hero-eyebrow,
.eyebrow {
  margin: 0;
  color: #cda079;
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.25em;
}

.hero-copy h1 {
  margin: 20px 0 0;
  font-size: clamp(34px, 4.4vw, 56px);
  line-height: 1.3;
  letter-spacing: 0.04em;
}

.hero-text {
  max-width: 480px;
  margin: 20px 0 0;
  color: #d8c3b0;
  font-size: 15px;
  line-height: 1.9;
}

.hero-actions {
  margin-top: 30px;
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
}

.hero-actions .el-button--primary {
  padding-left: 26px;
  padding-right: 20px;
}

.hero-actions :deep(.el-button.is-plain) {
  --el-button-bg-color: transparent;
  --el-button-border-color: rgba(255, 235, 215, 0.45);
  --el-button-text-color: #ffe8d2;
  --el-button-hover-bg-color: rgba(255, 233, 213, 0.12);
  --el-button-hover-border-color: rgba(255, 235, 215, 0.8);
  --el-button-hover-text-color: #fff7ed;
}

.hero-stats {
  margin-top: 40px;
  display: flex;
  gap: 34px;
}

.hero-stats div {
  display: flex;
  flex-direction: column;
  gap: 5px;
}

.hero-stats strong {
  font-size: 25px;
  letter-spacing: 0.02em;
}

.hero-stats span {
  color: #bfa48f;
  font-size: 12px;
}

.hero-visual {
  position: relative;
  min-height: 380px;
}

.visual-main {
  position: absolute;
  top: 0;
  right: 18px;
  width: 78%;
  overflow: hidden;
  border: 1px solid rgba(255, 238, 220, 0.25);
  border-radius: 22px;
  transform: rotate(3deg);
  box-shadow: 0 30px 70px rgba(0, 0, 0, 0.35);
}

.visual-main img {
  width: 100%;
}

.visual-small {
  position: absolute;
  left: 0;
  bottom: 0;
  width: 44%;
  overflow: hidden;
  border: 4px solid #2b1a12;
  border-radius: 18px;
  transform: rotate(-6deg);
  box-shadow: 0 20px 50px rgba(0, 0, 0, 0.35);
}

.visual-small img {
  width: 100%;
}

.visual-note {
  position: absolute;
  right: 0;
  bottom: 6px;
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 10px 13px;
  border: 1px solid rgba(255, 237, 220, 0.28);
  border-radius: 999px;
  background: rgba(30, 18, 12, 0.78);
  color: #f4ddc9;
  font-size: 11px;
  backdrop-filter: blur(8px);
}

.visual-note .el-icon {
  color: #e8ae5e;
}

.home-content {
  padding-top: 48px;
}

.home-section {
  margin-bottom: 56px;
}

.home-section-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-end;
  gap: 20px;
  margin-bottom: 22px;
}

.home-section-head h2 {
  margin: 9px 0 0;
  color: var(--deep);
  font-size: 28px;
  letter-spacing: 0.04em;
}

.more-link {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  color: #967c68;
  font-size: 13px;
  white-space: nowrap;
}

.more-link:hover {
  color: var(--accent);
}

.category-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;
}

.category-card {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 20px 20px;
  background: var(--card);
  border: 1px solid var(--line);
  border-radius: 18px;
  transition: transform 0.2s ease, box-shadow 0.2s ease;
}

.category-card:hover {
  transform: translateY(-3px);
  box-shadow: 0 16px 35px rgba(81, 52, 32, 0.08);
}

.category-index {
  color: #d3ad8a;
  font-size: 23px;
  font-weight: 800;
  font-style: italic;
  letter-spacing: -0.04em;
}

.category-card h3 {
  margin: 0;
  color: var(--deep);
  font-size: 17px;
}

.category-card p {
  margin: 5px 0 0;
  color: #a18b79;
  font-size: 12px;
}

.category-arrow {
  margin-left: auto;
  color: #c9af97;
}

.product-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 18px;
  min-height: 160px;
}

.service-strip {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 16px;
  padding: 24px 26px;
  background: #fffaf2;
  border: 1px solid var(--line);
  border-radius: 20px;
}

.service-item {
  display: flex;
  align-items: center;
  gap: 13px;
}

.service-item > .el-icon {
  width: 43px;
  height: 43px;
  flex-shrink: 0;
  border-radius: 14px;
  background: #f8e8dd;
  color: var(--accent);
  font-size: 21px;
}

.service-item div {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.service-item strong {
  color: #463126;
  font-size: 14px;
}

.service-item span {
  color: #9c8676;
  font-size: 12px;
}

@media (max-width: 980px) {
  .hero-inner {
    grid-template-columns: 1fr;
    gap: 34px;
    padding-top: 42px;
  }

  .hero-visual {
    min-height: 330px;
    max-width: 520px;
    margin: 0 auto;
    width: 100%;
  }

  .product-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .category-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 680px) {
  .hero-stats {
    gap: 18px;
  }

  .hero-stats strong {
    font-size: 21px;
  }

  .product-grid {
    grid-template-columns: 1fr;
  }

  .service-strip {
    grid-template-columns: 1fr;
  }

  .home-section-head {
    align-items: flex-start;
    flex-direction: column;
  }

  .home-section-head h2 {
    font-size: 24px;
  }
}
</style>
