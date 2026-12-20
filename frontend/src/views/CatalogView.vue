<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { Search } from '@element-plus/icons-vue'
import { catalogApi, type CategoryNode, type PageData, type ProductListItem } from '../api'
import { categoryFilterOptions } from '../utils/format'
import ProductCard from '../components/ProductCard.vue'

const route = useRoute()
const size = 12

const categories = ref<CategoryNode[]>([])
const categoryId = ref<number>(Number(route.query.categoryId) > 0 ? Number(route.query.categoryId) : 0)
const keyword = ref(typeof route.query.keyword === 'string' ? route.query.keyword : '')
const sort = ref('default')
const page = ref(1)
const loading = ref(false)
const result = ref<PageData<ProductListItem>>({
  content: [],
  total: 0,
  page: 1,
  size,
  totalPages: 0,
})

const categoryOptions = computed(() => [
  { id: 0, label: '全部分类' },
  ...categoryFilterOptions(categories.value),
])

async function loadCategories() {
  categories.value = await catalogApi.categories()
}

async function loadProducts() {
  loading.value = true
  try {
    result.value = await catalogApi.products({
      categoryId: categoryId.value || undefined,
      keyword: keyword.value.trim() || undefined,
      sort: sort.value,
      page: page.value,
      size,
    })
  } catch {
    // The shared axios interceptor displays the error.
  } finally {
    loading.value = false
  }
}

function applyFilters() {
  page.value = 1
  loadProducts()
}

function changePage(value: number) {
  page.value = value
  loadProducts()
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

onMounted(async () => {
  loadProducts()
  try {
    await loadCategories()
  } catch {
    // The shared axios interceptor displays the error.
  }
})
</script>

<template>
  <div class="page-container">
    <div class="page-heading">
      <div>
        <p class="eyebrow">ALL PRODUCTS</p>
        <h1>全部商品</h1>
        <p>共 {{ result.total }} 件上架好物，按分类、关键词或价格慢慢挑选。</p>
      </div>
    </div>

    <section class="filter-panel">
      <el-select
        v-model="categoryId"
        class="category-select"
        placeholder="选择分类"
        @change="applyFilters"
      >
        <el-option
          v-for="option in categoryOptions"
          :key="option.id"
          :label="option.label"
          :value="option.id"
        />
      </el-select>
      <el-input
        v-model="keyword"
        class="keyword-input"
        placeholder="搜索商品名称或品牌"
        clearable
        :prefix-icon="Search"
        @keyup.enter="applyFilters"
        @clear="applyFilters"
      />
      <el-button type="primary" @click="applyFilters">搜索</el-button>
      <el-select v-model="sort" class="sort-select" @change="applyFilters">
        <el-option label="默认排序" value="default" />
        <el-option label="价格从低到高" value="price_asc" />
        <el-option label="价格从高到低" value="price_desc" />
      </el-select>
    </section>

    <section v-loading="loading" class="catalog-body">
      <div v-if="result.content.length" class="product-grid">
        <ProductCard v-for="product in result.content" :key="product.productId" :product="product" />
      </div>
      <el-empty v-else-if="!loading" description="没有找到符合条件的商品，换个关键词试试吧" />
      <div v-if="result.total > 0" class="pagination-wrap">
        <el-pagination
          background
          layout="prev, pager, next, total"
          :total="result.total"
          :page-size="size"
          :current-page="page"
          @current-change="changePage"
        />
      </div>
    </section>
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

.filter-panel {
  display: flex;
  gap: 12px;
  align-items: center;
  flex-wrap: wrap;
  padding: 16px;
  margin-bottom: 22px;
  background: rgba(255, 252, 246, 0.9);
  border: 1px solid var(--line);
  border-radius: 18px;
}

.category-select {
  width: 190px;
}

.keyword-input {
  flex: 1;
  min-width: 210px;
}

.sort-select {
  width: 160px;
}

.catalog-body {
  min-height: 280px;
}

.product-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 18px;
}

.pagination-wrap {
  display: flex;
  justify-content: center;
  margin-top: 32px;
}

@media (max-width: 1000px) {
  .product-grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

@media (max-width: 760px) {
  .product-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .category-select,
  .sort-select {
    width: 100%;
  }
}

@media (max-width: 500px) {
  .product-grid {
    grid-template-columns: 1fr;
  }
}
</style>
