<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { adminApi, type PageData, type StockLog } from '../../api'
import { formatDateTime, stockChangeText } from '../../utils/format'

const pageSize = 10
const loading = ref(false)
const changeType = ref('')
const page = ref(1)
const logs = ref<PageData<StockLog>>({
  content: [],
  total: 0,
  page: 1,
  size: pageSize,
  totalPages: 0,
})

async function loadLogs() {
  loading.value = true
  try {
    logs.value = await adminApi.stockLogs({
      page: page.value,
      size: pageSize,
      changeType: changeType.value ? Number(changeType.value) : undefined,
    })
  } catch {
    // The shared axios interceptor displays the error.
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  loadLogs()
}

function changePage(value: number) {
  page.value = value
  loadLogs()
}

onMounted(() => {
  loadLogs()
})
</script>

<template>
  <div class="admin-page">
    <div class="admin-page-head">
      <div>
        <p class="eyebrow">STOCK LOGS</p>
        <h1>库存流水</h1>
        <p>只读查看规格库存的扣减与回补记录；订单关联的流水会显示订单号。</p>
      </div>
    </div>

    <div class="filter-bar surface-card">
      <el-select v-model="changeType" class="type-select" @change="search">
        <el-option label="全部类型" value="" />
        <el-option label="扣减" value="1" />
        <el-option label="回补 / 补货" value="2" />
      </el-select>
      <el-button type="primary" @click="search">查询</el-button>
    </div>

    <section class="table-panel surface-card">
      <el-table v-loading="loading" :data="logs.content" stripe>
        <el-table-column prop="logId" label="流水号" width="90" />
        <el-table-column prop="productName" label="商品" min-width="170" />
        <el-table-column prop="spec" label="规格" width="150" />
        <el-table-column label="变化数量" width="110">
          <template #default="{ row }">
            <strong :class="row.changeCount > 0 ? 'positive' : 'negative'">
              {{ row.changeCount > 0 ? '+' : '' }}{{ row.changeCount }}
            </strong>
          </template>
        </el-table-column>
        <el-table-column label="类型" width="120">
          <template #default="{ row }">
            <el-tag :type="row.changeType === 1 ? 'warning' : 'success'" effect="light" size="small">
              {{ stockChangeText(row.changeType) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="关联订单" width="190">
          <template #default="{ row }">
            {{ row.orderNo || (row.orderId ? `订单 #${row.orderId}` : '—') }}
          </template>
        </el-table-column>
        <el-table-column label="时间" width="170">
          <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
        </el-table-column>
      </el-table>
      <div v-if="logs.total > 0" class="pagination-wrap">
        <el-pagination
          background
          layout="prev, pager, next, total"
          :total="logs.total"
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

.filter-bar {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: center;
  padding: 14px 16px;
  margin-bottom: 18px;
}

.type-select {
  width: 170px;
}

.table-panel {
  padding: 18px 20px;
}

.positive {
  color: #4e8a5e;
}

.negative {
  color: #bd4d3b;
}

.pagination-wrap {
  display: flex;
  justify-content: center;
  margin-top: 20px;
}
</style>
