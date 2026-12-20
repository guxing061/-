<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import dayjs from 'dayjs'
import type { EChartsOption } from 'echarts'
import {
  adminApi,
  type RepurchaseReport,
  type SalesPoint,
  type TopProduct,
} from '../../api'
import { formatMoney } from '../../utils/format'
import EChart from '../../components/EChart.vue'

const loading = ref(false)
const dateRange = ref<[string, string] | null>([
  dayjs().subtract(29, 'day').format('YYYY-MM-DD'),
  dayjs().format('YYYY-MM-DD'),
])
const granularity = ref('day')
const topProducts = ref<TopProduct[]>([])
const repurchase = ref<RepurchaseReport>({
  totalCustomers: 0,
  repeatCustomers: 0,
  repurchaseRate: 0,
})
const sales = ref<SalesPoint[]>([])

const totalSales = computed(() => sales.value.reduce((sum, point) => sum + Number(point.amount), 0))
const topProduct = computed(() => topProducts.value[0] ?? null)

const topOption = computed<EChartsOption>(() => ({
  tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
  grid: { left: 8, right: 24, top: 28, bottom: 30, containLabel: true },
  xAxis: {
    type: 'category',
    data: topProducts.value.map((item) => item.productName),
    axisLabel: {
      color: '#8d7867',
      interval: 0,
      rotate: topProducts.value.length > 5 ? 28 : 0,
      fontSize: 11,
    },
    axisLine: { lineStyle: { color: '#e7dbcd' } },
  },
  yAxis: {
    type: 'value',
    name: '销量（件）',
    nameTextStyle: { color: '#9c8574', fontSize: 11 },
    axisLabel: { color: '#9c8574', fontSize: 11 },
    splitLine: { lineStyle: { color: '#f1e7dc' } },
  },
  series: [
    {
      name: '销量',
      type: 'bar',
      data: topProducts.value.map((item) => item.unitsSold),
      barMaxWidth: 34,
      itemStyle: { color: '#c26043', borderRadius: [8, 8, 0, 0] },
    },
  ],
}))

const salesOption = computed<EChartsOption>(() => ({
  tooltip: { trigger: 'axis' },
  legend: {
    top: 0,
    right: 0,
    textStyle: { color: '#8e7867', fontSize: 11 },
    data: ['每期销售额', '累计销售额'],
  },
  grid: { left: 8, right: 24, top: 38, bottom: 24, containLabel: true },
  xAxis: {
    type: 'category',
    data: sales.value.map((point) => point.period),
    axisLabel: { color: '#8d7867', fontSize: 11, rotate: sales.value.length > 8 ? 28 : 0 },
    axisLine: { lineStyle: { color: '#e7dbcd' } },
  },
  yAxis: [
    {
      type: 'value',
      axisLabel: { color: '#9c8574', fontSize: 11 },
      splitLine: { lineStyle: { color: '#f1e7dc' } },
    },
    {
      type: 'value',
      axisLabel: { color: '#9c8574', fontSize: 11 },
      splitLine: { show: false },
    },
  ],
  series: [
    {
      name: '每期销售额',
      type: 'bar',
      data: sales.value.map((point) => Number(point.amount)),
      barMaxWidth: 26,
      itemStyle: { color: '#deb595', borderRadius: [6, 6, 0, 0] },
      tooltip: { valueFormatter: (value) => `¥${formatMoney(Number(value))}` },
    },
    {
      name: '累计销售额',
      type: 'line',
      yAxisIndex: 1,
      smooth: true,
      symbolSize: 6,
      data: sales.value.map((point) => Number(point.cumulativeAmount)),
      lineStyle: { width: 3, color: '#bf4a2f' },
      itemStyle: { color: '#bf4a2f' },
      tooltip: { valueFormatter: (value) => `¥${formatMoney(Number(value))}` },
    },
  ],
}))

function currentRange(): { startDate: string; endDate: string } {
  if (!dateRange.value) {
    dateRange.value = [
      dayjs().subtract(29, 'day').format('YYYY-MM-DD'),
      dayjs().format('YYYY-MM-DD'),
    ]
  }
  return { startDate: dateRange.value[0], endDate: dateRange.value[1] }
}

async function loadReports() {
  loading.value = true
  const { startDate, endDate } = currentRange()
  try {
    const [top, repurchaseData, salesData] = await Promise.all([
      adminApi.topProducts({ startDate, endDate, limit: 10 }),
      adminApi.repurchase({ startDate, endDate }),
      adminApi.sales({ startDate, endDate, granularity: granularity.value }),
    ])
    topProducts.value = top
    repurchase.value = repurchaseData
    sales.value = salesData
  } catch {
    // The shared axios interceptor displays the error.
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  loadReports()
})
</script>

<template>
  <div class="admin-page">
    <div class="admin-page-head">
      <div>
        <p class="eyebrow">REPORTS</p>
        <h1>数据看板</h1>
        <p>默认统计最近 30 天，统计范围为已支付 / 已发货 / 已完成订单；金额以实付口径计算。</p>
      </div>
    </div>

    <div class="filter-bar surface-card">
      <el-date-picker
        v-model="dateRange"
        type="daterange"
        range-separator="至"
        start-placeholder="开始日期"
        end-placeholder="结束日期"
        value-format="YYYY-MM-DD"
        unlink-panels
      />
      <el-select v-model="granularity" class="granularity-select">
        <el-option label="销售趋势按日" value="day" />
        <el-option label="销售趋势按月" value="month" />
      </el-select>
      <el-button type="primary" :loading="loading" @click="loadReports">应用筛选</el-button>
    </div>

    <div class="kpi-grid">
      <div class="kpi-card surface-card">
        <span class="kpi-label">区间销售额</span>
        <strong class="kpi-value">¥{{ formatMoney(totalSales) }}</strong>
        <span class="kpi-note">有效支付记录金额合计</span>
      </div>
      <div class="kpi-card surface-card">
        <span class="kpi-label">用户复购率</span>
        <strong class="kpi-value">{{ repurchase.repurchaseRate.toFixed(1) }}%</strong>
        <span class="kpi-note">
          重复购买 {{ repurchase.repeatCustomers }} 人 / 有效买家 {{ repurchase.totalCustomers }} 人
        </span>
      </div>
      <div class="kpi-card surface-card">
        <span class="kpi-label">热销冠军</span>
        <strong class="kpi-value product-value">{{ topProduct?.productName || '暂无数据' }}</strong>
        <span class="kpi-note">
          {{ topProduct ? `销量 ${topProduct.unitsSold} 件 · ¥${formatMoney(topProduct.salesAmount)}` : '所选区间暂无热销商品' }}
        </span>
      </div>
      <div class="kpi-card surface-card">
        <span class="kpi-label">有效买家数</span>
        <strong class="kpi-value">{{ repurchase.totalCustomers }}</strong>
        <span class="kpi-note">排除管理员、取消和退款订单</span>
      </div>
    </div>

    <div class="chart-grid">
      <section class="chart-panel surface-card">
        <div class="panel-head">
          <div>
            <p class="eyebrow">TOP PRODUCTS</p>
            <h2>热销商品 Top 10</h2>
          </div>
        </div>
        <EChart v-if="topProducts.length" :option="topOption" height="320px" />
        <el-empty v-else description="所选日期区间暂无销售数据" :image-size="90" />
      </section>
      <section class="chart-panel surface-card">
        <div class="panel-head">
          <div>
            <p class="eyebrow">SALES TREND</p>
            <h2>销售额与累计趋势</h2>
          </div>
        </div>
        <EChart v-if="sales.length" :option="salesOption" height="320px" />
        <el-empty v-else description="所选日期区间暂无支付数据" :image-size="90" />
      </section>
    </div>

    <section class="table-panel surface-card">
      <div class="panel-head">
        <div>
          <p class="eyebrow">DETAILS</p>
          <h2>热销明细</h2>
        </div>
        <span class="muted">按销售件数降序</span>
      </div>
      <el-table :data="topProducts" stripe>
        <el-table-column type="index" label="排名" width="70" />
        <el-table-column prop="productName" label="商品名称" min-width="220" />
        <el-table-column prop="unitsSold" label="销售件数" width="120" />
        <el-table-column label="商品小计销售额" width="170">
          <template #default="{ row }">¥{{ formatMoney(row.salesAmount) }}</template>
        </el-table-column>
      </el-table>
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
  align-items: center;
  gap: 12px;
  padding: 14px 16px;
  margin-bottom: 18px;
}

.granularity-select {
  width: 160px;
}

.kpi-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 15px;
  margin-bottom: 18px;
}

.kpi-card {
  display: flex;
  flex-direction: column;
  gap: 7px;
  padding: 19px 20px;
}

.kpi-label {
  color: #9a8473;
  font-size: 12px;
}

.kpi-value {
  color: var(--deep);
  font-size: 27px;
  line-height: 1.2;
  letter-spacing: 0.01em;
}

.kpi-value.product-value {
  overflow: hidden;
  font-size: 20px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.kpi-note {
  color: #a08b79;
  font-size: 11px;
  line-height: 1.5;
}

.chart-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 18px;
  margin-bottom: 18px;
}

.chart-panel,
.table-panel {
  padding: 20px 22px;
  min-width: 0;
}

.panel-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 8px;
}

.panel-head h2 {
  margin: 6px 0 0;
  color: var(--deep);
  font-size: 19px;
}

.panel-head .muted {
  font-size: 11px;
}

@media (max-width: 1000px) {
  .kpi-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .chart-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 560px) {
  .kpi-grid {
    grid-template-columns: 1fr;
  }
}
</style>
