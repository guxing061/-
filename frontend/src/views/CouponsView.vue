<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { couponApi, type AvailableCoupon, type MyCoupon } from '../api'
import {
  couponStatusTagType,
  couponStatusText,
  formatDateTime,
  formatMoney,
} from '../utils/format'

const activeTab = ref('center')
const loading = ref(false)
const claimingId = ref<number | null>(null)
const available = ref<AvailableCoupon[]>([])
const myCoupons = ref<MyCoupon[]>([])

async function loadAll() {
  loading.value = true
  try {
    const [availableList, mine] = await Promise.all([couponApi.available(), couponApi.my()])
    available.value = availableList
    myCoupons.value = mine
  } catch {
    // The shared axios interceptor displays the error.
  } finally {
    loading.value = false
  }
}

async function claim(coupon: AvailableCoupon) {
  if (coupon.claimed) return
  claimingId.value = coupon.couponId
  try {
    await couponApi.claim(coupon.couponId)
    ElMessage.success('领取成功')
    await loadAll()
  } catch {
    // The shared axios interceptor displays the error.
  } finally {
    claimingId.value = null
  }
}

onMounted(() => {
  loadAll()
})
</script>

<template>
  <div class="page-container">
    <div class="page-heading">
      <div>
        <p class="eyebrow">COUPONS</p>
        <h1>优惠券</h1>
        <p>领券中心自行领取，每人每券限领一张；下单时满足门槛即可使用。</p>
      </div>
    </div>

    <div class="coupon-rule">
      <span>一单一张，不叠加</span>
      <span>按商品小计判断门槛</span>
      <span>已领未过期仍可使用</span>
      <span>取消 / 退款后按规则返还</span>
    </div>

    <el-tabs v-model="activeTab" class="coupon-tabs">
      <el-tab-pane label="领券中心" name="center">
        <div v-loading="loading" class="coupon-body">
          <div v-if="available.length" class="coupon-grid">
            <article
              v-for="coupon in available"
              :key="coupon.couponId"
              class="coupon-card"
              :class="{ claimed: coupon.claimed }"
            >
              <div class="coupon-value">
                <div><span>¥</span><strong>{{ formatMoney(coupon.amount) }}</strong></div>
                <small>满 {{ formatMoney(coupon.threshold) }} 可用</small>
              </div>
              <div class="coupon-info">
                <div class="coupon-title-row">
                  <h3>{{ coupon.couponName }}</h3>
                  <el-tag v-if="coupon.claimed" type="info" effect="light" round size="small">已领取</el-tag>
                </div>
                <p>{{ formatDateTime(coupon.startTime) }} 至 {{ formatDateTime(coupon.endTime) }}</p>
                <p class="coupon-stock">剩余 {{ coupon.remainCount }} / {{ coupon.totalCount }} 张</p>
              </div>
              <div class="coupon-action">
                <el-button
                  type="primary"
                  round
                  :disabled="coupon.claimed"
                  :loading="claimingId === coupon.couponId"
                  @click="claim(coupon)"
                >
                  {{ coupon.claimed ? '已领取' : '立即领取' }}
                </el-button>
              </div>
            </article>
          </div>
          <el-empty v-else-if="!loading" description="当前没有可领取的优惠券" :image-size="100" />
        </div>
      </el-tab-pane>

      <el-tab-pane label="我的优惠券" name="my">
        <div v-loading="loading" class="coupon-body">
          <div v-if="myCoupons.length" class="coupon-grid">
            <article v-for="coupon in myCoupons" :key="coupon.ucId" class="coupon-card mine">
              <div class="coupon-value">
                <div><span>¥</span><strong>{{ formatMoney(coupon.amount) }}</strong></div>
                <small>满 {{ formatMoney(coupon.threshold) }} 可用</small>
              </div>
              <div class="coupon-info">
                <div class="coupon-title-row">
                  <h3>{{ coupon.couponName }}</h3>
                  <el-tag :type="couponStatusTagType(coupon.status)" effect="light" round size="small">
                    {{ couponStatusText(coupon.status) }}
                  </el-tag>
                </div>
                <p>有效期至 {{ formatDateTime(coupon.endTime) }}</p>
                <p class="coupon-stock">领取于 {{ formatDateTime(coupon.getTime) }}</p>
              </div>
              <div class="coupon-action">
                <router-link v-if="coupon.status === 0" to="/products">
                  <el-button type="primary" round plain>去使用</el-button>
                </router-link>
                <span v-else class="coupon-state-text">
                  {{ coupon.status === 1 ? '已抵扣' : '已失效' }}
                </span>
              </div>
            </article>
          </div>
          <el-empty v-else-if="!loading" description="还没有优惠券，去领券中心看看吧" :image-size="100" />
        </div>
      </el-tab-pane>
    </el-tabs>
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

.coupon-rule {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 18px;
}

.coupon-rule span {
  padding: 6px 12px;
  border: 1px solid #ecdfd1;
  border-radius: 999px;
  background: #fff9f2;
  color: #9a806d;
  font-size: 11px;
}

.coupon-body {
  min-height: 240px;
}

.coupon-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}

.coupon-card {
  position: relative;
  display: grid;
  grid-template-columns: 112px minmax(0, 1fr) auto;
  align-items: stretch;
  min-height: 126px;
  overflow: hidden;
  background: var(--card);
  border: 1px solid var(--line);
  border-radius: 18px;
  box-shadow: 0 12px 38px rgba(81, 52, 32, 0.045);
}

.coupon-card::before,
.coupon-card::after {
  content: '';
  position: absolute;
  left: 104px;
  width: 16px;
  height: 16px;
  border-radius: 50%;
  background: var(--paper);
  border: 1px solid var(--line);
  z-index: 1;
}

.coupon-card::before {
  top: -9px;
}

.coupon-card::after {
  bottom: -9px;
}

.coupon-value {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  padding: 17px 10px;
  background: linear-gradient(150deg, #f9e7dc, #fff3e8);
  color: var(--accent);
  border-right: 1px dashed #e8d5c4;
}

.coupon-value div {
  display: flex;
  align-items: baseline;
  gap: 2px;
}

.coupon-value span {
  font-size: 14px;
  font-weight: 700;
}

.coupon-value strong {
  font-size: 31px;
  line-height: 1;
}

.coupon-value small {
  color: #a46f53;
  font-size: 10px;
}

.coupon-info {
  min-width: 0;
  padding: 17px 14px;
}

.coupon-title-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 7px;
}

.coupon-info h3 {
  margin: 0;
  color: #463025;
  font-size: 15px;
  line-height: 1.45;
}

.coupon-info p {
  margin: 8px 0 0;
  color: #9a8372;
  font-size: 11px;
  line-height: 1.55;
}

.coupon-info .coupon-stock {
  color: #bb7c5f;
}

.coupon-action {
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 12px 16px 12px 4px;
}

.coupon-state-text {
  color: #a8917e;
  font-size: 12px;
}

.coupon-card.claimed {
  filter: saturate(0.72);
  opacity: 0.8;
}

@media (max-width: 900px) {
  .coupon-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 520px) {
  .coupon-card {
    grid-template-columns: 92px minmax(0, 1fr);
  }

  .coupon-card::before,
  .coupon-card::after {
    left: 84px;
  }

  .coupon-action {
    grid-column: 2;
    justify-content: flex-start;
    padding: 0 14px 16px;
  }
}
</style>

