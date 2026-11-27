<script setup>
import { ref, watch, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getRegistrationList, approveRegistration, rejectRegistration, reauditRegistration, exportRegistrations } from '../api/registration'
import StatusTag from '../components/StatusTag.vue'
import { fmtDate } from '../utils/format'
import { useToast } from '../utils/toast'
import { confirm } from '../utils/confirm'

const route = useRoute()
const router = useRouter()
const toast = useToast()

const list = ref([])
const activities = ref([])
const total = ref(0)
const currentPage = ref(1)
const totalPages = ref(0)
const pageStart = ref(1)
const pageEnd = ref(1)
const keyword = ref(route.query.keyword || '')
const currentActivityId = ref(route.query.activityId ? Number(route.query.activityId) : null)
const statusFilter = ref(route.query.status || '')
const loading = ref(true)
const approvedCount = ref(null)
const checkedCount = ref(null)
const exporting = ref(false)

// 报名状态分类筛选（值与后端 status 字段一致）
const STATUS_OPTIONS = [
  ['', '🎯 全部状态'],
  ['registered', '⏳ 待审核'],
  ['approved', '✅ 已通过'],
  ['rejected', '❌ 已拒绝'],
  ['cancelled', '🚫 已取消'],
]

const rejectVisible = ref(false)
const rejectTarget = ref(null)
const rejectReason = ref('')

async function load() {
  loading.value = true
  try {
    const params = { page: route.query.page || 1 }
    if (route.query.activityId) params.activityId = route.query.activityId
    if (route.query.status) params.status = route.query.status
    if (route.query.keyword) params.keyword = route.query.keyword
    const res = await getRegistrationList(params)
    list.value = res.data.list || []
    activities.value = res.data.activities || []
    total.value = res.data.total ?? 0
    currentPage.value = res.data.currentPage ?? 1
    totalPages.value = res.data.totalPages ?? 0
    pageStart.value = res.data.pageStart ?? 1
    pageEnd.value = res.data.pageEnd ?? 1
    approvedCount.value = res.data.approvedCount ?? null
    checkedCount.value = res.data.checkedCount ?? null
  } catch (e) {
    toast.error(e.message)
  } finally {
    loading.value = false
  }
}
onMounted(load)

// 搜索 / 筛选 / 翻页都通过路由 query 变化触发重载，保证 URL 可分享、可前进后退
watch(() => route.query, (q) => {
  keyword.value = q.keyword || ''
  currentActivityId.value = q.activityId ? Number(q.activityId) : null
  statusFilter.value = q.status || ''
  load()
})

function currentQuery() {
  const query = {}
  if (keyword.value.trim()) query.keyword = keyword.value.trim()
  if (currentActivityId.value) query.activityId = currentActivityId.value
  if (statusFilter.value) query.status = statusFilter.value
  return query
}

function doSearch() {
  // 搜索后回到第 1 页，避免停留在越界页码
  router.push({ path: route.path, query: currentQuery() })
}

function onFilterChange() {
  router.push({ path: route.path, query: currentQuery() })
}

function resetFilters() {
  keyword.value = ''
  currentActivityId.value = null
  statusFilter.value = ''
  router.push(route.path)
}

async function handleExport() {
  exporting.value = true
  try {
    const blob = await exportRegistrations(currentQuery())
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = url
    a.download = '报名名单_' + Date.now() + '.xlsx'
    document.body.appendChild(a)
    a.click()
    document.body.removeChild(a)
    URL.revokeObjectURL(url)
    toast.success('导出成功')
  } catch (e) {
    toast.error(e.message || '导出失败')
  } finally {
    exporting.value = false
  }
}

function goPage(p) {
  if (p < 1 || p > totalPages.value || p === currentPage.value) return
  router.push({ path: route.path, query: { ...route.query, page: p } })
}

const pageNumbers = () => {
  const arr = []
  for (let i = pageStart.value; i <= pageEnd.value; i++) arr.push(i)
  return arr
}

async function handleApprove(r) {
  const ok = await confirm({ title: '通过审核', message: `确定通过「${r.realName || r.username}」对「${r.activityTitle}」的报名吗？`, okText: '通过', okClass: 'success' })
  if (!ok) return
  try {
    await approveRegistration(r.id)
    toast.success('已通过审核')
    load()
  } catch (e) {
    toast.error(e.message)
  }
}

function openReject(r) {
  rejectTarget.value = r
  rejectReason.value = ''
  rejectVisible.value = true
}
async function submitReject() {
  if (!rejectTarget.value) return
  try {
    await rejectRegistration(rejectTarget.value.id, rejectReason.value)
    toast.success('已拒绝报名')
    rejectVisible.value = false
    load()
  } catch (e) {
    toast.error(e.message)
  }
}

async function handleReaudit(r) {
  const ok = await confirm({ title: '重新审核', message: `将「${r.realName || r.username}」的报名重置为待审核状态？`, okText: '重置', okClass: 'primary' })
  if (!ok) return
  try {
    await reauditRegistration(r.id)
    toast.success('已重置为待审核')
    load()
  } catch (e) {
    toast.error(e.message)
  }
}
</script>

<template>
  <div class="container">
    <div class="page-hero hero-blue">
      <div class="page-hero-content">
        <h2>📋 报名管理</h2>
        <p>审核学生的报名申请，管理所有报名记录～</p>
      </div>
    </div>

    <div class="toolbar">
      <div class="search-box">
        <input v-model="keyword" @keyup.enter="doSearch" placeholder="搜索报名用户 / 活动名称..." />
        <button class="btn btn-primary" @click="doSearch">🔍 搜索</button>
        <button v-if="keyword || currentActivityId || statusFilter" class="btn btn-secondary" @click="resetFilters">✕ 重置</button>
      </div>
      <div class="filter-group">
        <select v-model.number="currentActivityId" @change="onFilterChange" aria-label="按活动筛选">
          <option :value="null">🎯 全部活动</option>
          <option v-for="a in activities" :key="a.id" :value="a.id">{{ a.title }}</option>
        </select>
        <select v-model="statusFilter" @change="onFilterChange" aria-label="按报名状态筛选">
          <option v-for="[value, label] in STATUS_OPTIONS" :key="value" :value="value">{{ label }}</option>
        </select>
      </div>
      <button class="btn btn-success" :disabled="exporting" @click="handleExport">{{ exporting ? '导出中...' : '📥 导出 Excel' }}</button>
      <div v-if="currentActivityId && approvedCount !== null" class="checkin-summary">
        📍 已签到 <strong>{{ checkedCount }}</strong> / 已通过 {{ approvedCount }}
      </div>
    </div>

    <div v-if="loading" class="view-loading">加载中...</div>
    <template v-else>
      <table v-if="list.length">
        <thead>
          <tr>
            <th>ID</th>
            <th>报名用户</th>
            <th>活动名称</th>
            <th>报名时间</th>
            <th>状态</th>
            <th>签到</th>
            <th>备注</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="r in list" :key="r.id">
            <td>{{ r.id }}</td>
            <td>
              <div style="font-weight:600;color:#1d1d1f;">{{ r.realName || '-' }}</div>
              <div style="font-size:12px;color:#86868b;">@{{ r.username }}</div>
            </td>
            <td style="font-weight:600;">{{ r.activityTitle }}</td>
            <td>{{ fmtDate(r.registerTime) }}</td>
            <td><StatusTag :status="r.status" /></td>
            <td>
              <span v-if="r.checkinTime" style="color:#11998e;font-weight:600;">✓ {{ fmtDate(r.checkinTime) }}</span>
              <span v-else-if="r.status === 'approved'" style="color:#86868b;">未签到</span>
              <span v-else style="color:#ccc;">—</span>
            </td>
            <td>{{ r.remark || '-' }}</td>
            <td>
              <template v-if="r.status === 'registered'">
                <button class="btn btn-success" style="padding:7px 16px;font-size:12px;margin-right:8px;" @click="handleApprove(r)">✓ 通过</button>
                <button class="btn btn-danger" style="padding:7px 16px;font-size:12px;" @click="openReject(r)">✗ 拒绝</button>
              </template>
              <template v-else-if="r.status === 'approved'">
                <button class="btn btn-danger" style="padding:7px 16px;font-size:12px;margin-right:8px;" @click="openReject(r)">✗ 拒绝</button>
                <button class="btn btn-primary" style="padding:7px 16px;font-size:12px;" @click="handleReaudit(r)">🔄 重新审核</button>
              </template>
              <template v-else-if="r.status === 'rejected'">
                <button class="btn btn-success" style="padding:7px 16px;font-size:12px;margin-right:8px;" @click="handleApprove(r)">✓ 通过</button>
                <button class="btn btn-primary" style="padding:7px 16px;font-size:12px;" @click="handleReaudit(r)">🔄 重新审核</button>
              </template>
              <template v-else>
                <span style="color:#ccc;">—</span>
              </template>
            </td>
          </tr>
        </tbody>
      </table>

      <div v-else class="empty">
        <div class="icon">📭</div>
        <h3>暂无报名记录</h3>
        <p>当有学生报名活动后，这里会显示报名信息～</p>
      </div>

      <div v-if="totalPages > 1" class="pagination">
        <button :class="{ disabled: currentPage === 1 }" :disabled="currentPage === 1" @click="goPage(1)">« 首页</button>
        <button :class="{ disabled: currentPage === 1 }" :disabled="currentPage === 1" @click="goPage(currentPage - 1)">‹ 上一页</button>
        <button v-for="i in pageNumbers()" :key="i" :class="{ current: i === currentPage }" @click="goPage(i)">{{ i }}</button>
        <button :class="{ disabled: currentPage === totalPages }" :disabled="currentPage === totalPages" @click="goPage(currentPage + 1)">下一页 ›</button>
        <button :class="{ disabled: currentPage === totalPages }" :disabled="currentPage === totalPages" @click="goPage(totalPages)">末页 »</button>
        <span class="info">共 {{ total }} 条 · {{ totalPages }} 页</span>
      </div>
    </template>

    <div v-if="rejectVisible" class="modal-mask active" @click.self="rejectVisible=false">
      <div class="modal">
        <h3>❌ 拒绝报名</h3>
        <p style="color:#86868b;margin:10px 0 20px;">拒绝「{{ rejectTarget?.realName || rejectTarget?.username }}」对「{{ rejectTarget?.activityTitle }}」的报名申请</p>
        <label>拒绝原因（选填，将展示在学生的报名记录中）</label>
        <textarea v-model="rejectReason" rows="3" maxlength="255" placeholder="请输入拒绝原因（不超过255字）"></textarea>
        <div class="modal-actions">
          <button class="btn btn-secondary" @click="rejectVisible=false">取消</button>
          <button class="btn btn-danger" @click="submitReject">确认拒绝</button>
        </div>
      </div>
    </div>
  </div>
</template>