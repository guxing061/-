<script setup lang="ts">
import { useRouter } from 'vue-router'
import { Picture } from '@element-plus/icons-vue'
import type { ProductListItem } from '../api'
import { formatMoney } from '../utils/format'

const props = defineProps<{ product: ProductListItem }>()
const router = useRouter()
</script>

<template>
  <article class="product-card">
    <router-link :to="`/products/${product.productId}`" class="product-cover">
      <img
        v-if="product.imageUrl"
        :src="product.imageUrl"
        :alt="product.productName"
        loading="lazy"
      />
      <div v-else class="cover-placeholder">
        <el-icon :size="42"><Picture /></el-icon>
        <span>暂无图片</span>
      </div>
      <span v-if="product.brand" class="brand-pill">{{ product.brand }}</span>
    </router-link>
    <div class="product-body">
      <div class="kicker">{{ product.categoryName }}</div>
      <h3>
        <router-link :to="`/products/${product.productId}`">{{ product.productName }}</router-link>
      </h3>
      <p class="desc">{{ product.description || '精选好物，查看详情了解更多。' }}</p>
      <div class="meta">
        <span class="rating">{{ Number(product.rating).toFixed(1) }} <em>★</em></span>
        <span>{{ product.reviewCount }} 条评价</span>
        <span>{{ product.totalStock }} 件库存</span>
      </div>
      <div class="footer">
        <div class="price-wrap">
          <span class="price">¥{{ formatMoney(product.minPrice) }}</span>
          <span v-if="product.maxPrice > product.minPrice" class="range">
            起 / 最高 ¥{{ formatMoney(product.maxPrice) }}
          </span>
        </div>
        <el-button type="primary" round size="small" @click="router.push(`/products/${product.productId}`)">
          查看
        </el-button>
      </div>
    </div>
  </article>
</template>

<style scoped>
.product-card {
  overflow: hidden;
  display: flex;
  flex-direction: column;
  background: var(--card);
  border: 1px solid var(--line);
  border-radius: 18px;
  box-shadow: 0 12px 40px rgba(81, 52, 32, 0.045);
  transition: transform 0.25s ease, box-shadow 0.25s ease;
}

.product-card:hover {
  transform: translateY(-4px);
  box-shadow: 0 20px 46px rgba(81, 52, 32, 0.11);
}

.product-cover {
  position: relative;
  display: block;
  aspect-ratio: 4 / 3;
  overflow: hidden;
  background: linear-gradient(135deg, #f2e5d5, #e9d4bf);
}

.product-cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  transition: transform 0.5s ease;
}

.product-card:hover .product-cover img {
  transform: scale(1.035);
}

.cover-placeholder {
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  color: #b3967d;
  font-size: 13px;
}

.brand-pill {
  position: absolute;
  top: 12px;
  left: 12px;
  padding: 5px 10px;
  border-radius: 999px;
  background: rgba(44, 29, 21, 0.78);
  color: #fff2e1;
  font-size: 11px;
  letter-spacing: 0.05em;
  backdrop-filter: blur(6px);
}

.product-body {
  flex: 1;
  display: flex;
  flex-direction: column;
  padding: 16px 17px 17px;
}

.kicker {
  color: #a78a74;
  font-size: 11px;
  letter-spacing: 0.1em;
}

h3 {
  margin: 6px 0 0;
  color: var(--deep);
  font-size: 17px;
  line-height: 1.4;
}

h3 a:hover {
  color: var(--accent);
}

.desc {
  margin: 7px 0 0;
  color: #8a796c;
  font-size: 12px;
  line-height: 1.65;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  min-height: 40px;
}

.meta {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 10px;
  margin-top: 12px;
  color: #9c8879;
  font-size: 11px;
}

.rating {
  color: #bd7a1e;
  font-weight: 700;
}

.rating em {
  font-style: normal;
}

.footer {
  margin-top: auto;
  padding-top: 14px;
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 10px;
}

.price-wrap {
  display: flex;
  align-items: baseline;
  gap: 5px;
  flex-wrap: wrap;
}

.price {
  font-size: 20px;
}

.range {
  color: #a08a78;
  font-size: 11px;
}
</style>

