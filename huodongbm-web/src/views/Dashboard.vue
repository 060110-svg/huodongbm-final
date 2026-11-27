<script setup>
import { ref, onMounted, onUnmounted, nextTick } from 'vue'
import { useRouter } from 'vue-router'
import * as echarts from 'echarts'
import { getDashboard } from '../api/auth'
import StatusTag from '../components/StatusTag.vue'
import PillButton from '../components/PillButton.vue'
import { fmtDate } from '../utils/format'

const router = useRouter()
const data = ref(null)
const loading = ref(true)
const errorMsg = ref('')

// 状态分布条形图配色（经色盲安全校验：CVD/正常视觉/对比度全过）
const STATUS_META = [
  { key: 'published', label: '可报名', color: '#4f46e5' },
  { key: 'ongoing', label: '进行中', color: '#059669' },
  { key: 'ended', label: '已结束', color: '#9333ea' },
  { key: 'offline', label: '已下线', color: '#dc2626' },
]
const metaOf = (key) => STATUS_META.find((m) => m.key === key) || { label: key, color: '#999' }

const trendRef = ref(null)
const distRef = ref(null)
let trendChart = null
let distChart = null

function renderCharts() {
  if (!data.value || !trendRef.value || !distRef.value) return
  trendChart?.dispose()
  distChart?.dispose()
  const axisCommon = {
    axisTick: { show: false },
    axisLine: { lineStyle: { color: '#e5e5ea' } },
  }
  const yAxis = {
    type: 'value', minInterval: 1,
    splitLine: { lineStyle: { color: '#f0f0f5' } },
    axisLabel: { color: '#86868b' },
  }
  trendChart = echarts.init(trendRef.value)
  const trend = data.value.registrationTrend || []
  trendChart.setOption({
    grid: { left: 40, right: 20, top: 28, bottom: 30 },
    tooltip: { trigger: 'axis', axisPointer: { type: 'cross', label: { backgroundColor: '#667eea' } } },
    xAxis: { type: 'category', data: trend.map((p) => p.date), axisLabel: { color: '#86868b' }, ...axisCommon },
    yAxis,
    series: [{
      name: '报名人数', type: 'line', data: trend.map((p) => p.count),
      symbolSize: 8, lineStyle: { width: 2, color: '#4f46e5' },
      itemStyle: { color: '#4f46e5' }, areaStyle: { color: 'rgba(79,70,229,0.08)' },
    }],
  })
  distChart = echarts.init(distRef.value)
  const dist = data.value.statusDistribution || []
  distChart.setOption({
    grid: { left: 40, right: 20, top: 28, bottom: 30 },
    tooltip: { trigger: 'item', formatter: (p) => `${p.name}：${p.value} 个` },
    xAxis: { type: 'category', data: dist.map((d) => metaOf(d.status).label), axisLabel: { color: '#666' }, ...axisCommon },
    yAxis,
    series: [{
      name: '活动数', type: 'bar', barWidth: 28,
      data: dist.map((d) => ({ value: d.count, itemStyle: { color: metaOf(d.status).color, borderRadius: [4, 4, 0, 0] } })),
      label: { show: true, position: 'top', color: '#666', fontSize: 12, fontWeight: 600 },
    }],
  })
}

function handleResize() {
  trendChart?.resize()
  distChart?.resize()
}

onMounted(async () => {
  try {
    const res = await getDashboard()
    data.value = res.data
  } catch (e) {
    errorMsg.value = e.message
  } finally {
    loading.value = false
  }
  await nextTick()
  renderCharts()
  window.addEventListener('resize', handleResize)
})

onUnmounted(() => {
  window.removeEventListener('resize', handleResize)
  trendChart?.dispose()
  distChart?.dispose()
})
</script>

<template>
  <div class="container">
    <div v-if="loading" class="view-loading">加载中...</div>
    <div v-else-if="errorMsg" class="alert alert-error">{{ errorMsg }}</div>
    <template v-else>
      <div class="welcome">
        <div class="welcome-content">
          <h2>👨‍💼 你好，{{ data.user.realName }}！</h2>
          <p>欢迎回来，在这里你可以高效管理所有校园活动与报名信息。</p>
        </div>
        <div class="welcome-emoji">🎯</div>
      </div>

      <div class="stats">
        <div class="stat-card">
          <div class="icon-circle">📅</div>
          <div class="number">{{ data.activityCount }}</div>
          <div class="label">活动总数</div>
        </div>
        <div class="stat-card">
          <div class="icon-circle">🚀</div>
          <div class="number">{{ data.publishedCount }}</div>
          <div class="label">已发布活动</div>
        </div>
        <div class="stat-card">
          <div class="icon-circle">🎫</div>
          <div class="number">{{ data.registrationCount }}</div>
          <div class="label">待审核报名</div>
        </div>
        <div class="stat-card">
          <div class="icon-circle">👥</div>
          <div class="number">{{ data.userCount }}</div>
          <div class="label">注册用户数</div>
        </div>
      </div>

      <div class="chart-row">
        <div class="chart-card">
          <div class="chart-title">📈 近 7 日报名趋势</div>
          <div ref="trendRef" class="chart-box" role="img" aria-label="近7日每日报名人数折线图"></div>
        </div>
        <div class="chart-card">
          <div class="chart-title">🧩 活动状态分布</div>
          <div ref="distRef" class="chart-box" role="img" aria-label="四种状态活动数量条形图"></div>
        </div>
      </div>

      <div class="section">
        <div class="section-header">
          <h3>📋 最近发布的活动</h3>
          <PillButton to="/admin/activities" text="管理全部" arrow="right" />
        </div>
        <table v-if="data.recentActivities && data.recentActivities.length">
          <thead>
            <tr>
              <th>ID</th>
              <th>活动标题</th>
              <th>地点</th>
              <th>开始时间</th>
              <th>状态</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="a in data.recentActivities" :key="a.id">
              <td>#{{ a.id }}</td>
              <td style="font-weight: 600;">{{ a.title }}</td>
              <td>{{ a.location || '待定' }}</td>
              <td>{{ fmtDate(a.startTime) }}</td>
              <td><StatusTag :status="a.status" /></td>
              <td>
                <div class="cell-actions">
                  <PillButton text="详情" @click="router.push(`/activities/${a.id}`)" />
                  <PillButton text="编辑" @click="router.push(`/admin/activities/${a.id}/edit`)" />
                </div>
              </td>
            </tr>
          </tbody>
        </table>
        <div v-else class="empty-hint">暂无活动</div>
      </div>
    </template>
  </div>
</template>
<style scoped>
.chart-row { display: grid; grid-template-columns: 1fr 1fr; gap: 24px; margin: 8px 0 28px; }
.chart-card { background: #fff; border-radius: 24px; padding: 22px 24px; box-shadow: var(--card-shadow); }
.chart-title { font-size: 15px; font-weight: 700; color: var(--text-dark); margin-bottom: 10px; }
.chart-box { width: 100%; height: 260px; }
@media (max-width: 900px) { .chart-row { grid-template-columns: 1fr; } }
</style>