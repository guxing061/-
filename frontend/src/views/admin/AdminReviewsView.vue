<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { adminApi, type AdminReview, type PageData } from '../../api'
import { formatDateTime } from '../../utils/format'

const pageSize = 10
const loading = ref(false)
const page = ref(1)
const reviews = ref<PageData<AdminReview>>({
  content: [],
  total: 0,
  page: 1,
  size: pageSize,
  totalPages: 0,
})

async function loadReviews() {
  loading.value = true
  try {
    reviews.value = await adminApi.reviews({ page: page.value, size: pageSize })
  } catch {
    // The shared axios interceptor displays the error.
  } finally {
    loading.value = false
  }
}

function changePage(value: number) {
  page.value = value
  loadReviews()
}

onMounted(() => {
  loadReviews()
})
</script>

<template>
  <div class="admin-page">
    <div class="admin-page-head">
      <div>
        <p class="eyebrow">REVIEWS</p>
        <h1>评价查看</h1>
        <p>管理员仅可查看评价内容，不提供修改、删除或审核操作。</p>
      </div>
    </div>

    <section class="table-panel surface-card">
      <el-table v-loading="loading" :data="reviews.content" stripe>
        <el-table-column prop="orderNo" label="订单号" min-width="180" />
        <el-table-column prop="username" label="买家" width="120" />
        <el-table-column prop="productName" label="商品" min-width="170" />
        <el-table-column prop="skuSpec" label="规格" width="140" />
        <el-table-column label="评分" width="170">
          <template #default="{ row }">
            <el-rate :model-value="row.rating" disabled size="small" />
          </template>
        </el-table-column>
        <el-table-column label="评价内容" min-width="240">
          <template #default="{ row }">
            <span v-if="row.content">{{ row.content }}</span>
            <span v-else class="muted">未填写文字评价</span>
          </template>
        </el-table-column>
        <el-table-column label="评价时间" width="170">
          <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
        </el-table-column>
      </el-table>
      <div v-if="reviews.total > 0" class="pagination-wrap">
        <el-pagination
          background
          layout="prev, pager, next, total"
          :total="reviews.total"
          :page-size="pageSize"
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

.table-panel {
  padding: 18px 20px;
}

.pagination-wrap {
  display: flex;
  justify-content: center;
  margin-top: 20px;
}
</style>

