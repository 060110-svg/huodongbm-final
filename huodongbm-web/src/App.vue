<script setup>
import { ref, onMounted, onUnmounted, watch } from 'vue'
import { useUserStore } from './stores/user'
import { useRouter } from 'vue-router'
import AppToast from './components/AppToast.vue'
import ConfirmDialog from './components/ConfirmDialog.vue'
import { confirmRef, confirm } from './utils/confirm'
import { getNotifications, readAllNotifications, readNotification, deleteNotification } from './api/notification'
import { fmtDate } from './utils/format'

const userStore = useUserStore()
const router = useRouter()

function handleLogout() {
  userStore.logout()
  router.push('/login')
}

// ===== 通知中心 =====
const notifications = ref([])
const unread = ref(0)
const panelOpen = ref(false)
let pollTimer = null
let pollDelay = 30000

const TYPE_ICON = { approve: '✅', reject: '❌', start: '🚀', offline: '🚫', register: '📝', system: '📢' }
const iconFor = (t) => TYPE_ICON[t] || '📢'

async function loadNotifications() {
  if (!userStore.isLogin) return
  try {
    const res = await getNotifications()
    notifications.value = res.data.list || []
    unread.value = res.data.unread || 0
    pollDelay = 30000
  } catch (e) {
    // 后端未就绪（启动中/重启）时退避，避免每 30s 在控制台刷代理错误
    pollDelay = Math.min(pollDelay * 2, 120000)
  }
}

function schedulePoll() {
  clearTimeout(pollTimer)
  pollTimer = setTimeout(async () => {
    await loadNotifications()
    if (userStore.isLogin) schedulePoll()
  }, pollDelay)
}

function togglePanel() {
  panelOpen.value = !panelOpen.value
  if (panelOpen.value) loadNotifications()
}

async function handleReadAll() {
  try {
    await readAllNotifications()
    await loadNotifications()
  } catch (e) { /* 忽略 */ }
}

function routeFor(n) {
  switch (n.type) {
    case 'register':
      return { path: '/admin/registrations' }
    case 'approve':
    case 'reject':
      return { path: '/my-registrations' }
    case 'start':
    case 'offline':
      return n.activityId
        ? { name: 'ActivityDetail', params: { id: n.activityId } }
        : { path: '/activities' }
    default:
      return null
  }
}

async function openNotification(n) {
  if (!n.readFlag) {
    try {
      await readNotification(n.id)
      n.readFlag = 1
      unread.value = Math.max(0, unread.value - 1)
    } catch (e) { /* 忽略 */ }
  }
  const route = routeFor(n)
  if (route) {
    panelOpen.value = false
    router.push(route)
  }
}

async function removeNotification(n) {
  const ok = await confirm({ title: '删除通知', message: '确定删除这条通知吗？', okText: '删除' })
  if (!ok) return
  try {
    await deleteNotification(n.id)
    const wasUnread = !n.readFlag
    const i = notifications.value.findIndex((x) => x.id === n.id)
    if (i > -1) notifications.value.splice(i, 1)
    if (wasUnread) unread.value = Math.max(0, unread.value - 1)
  } catch (e) { /* 忽略 */ }
}

onMounted(() => {
  loadNotifications()
  schedulePoll()
})
onUnmounted(() => clearTimeout(pollTimer))
watch(() => userStore.isLogin, (v) => {
  if (v) { pollDelay = 30000; loadNotifications(); schedulePoll() }
  else { notifications.value = []; unread.value = 0; panelOpen.value = false; clearTimeout(pollTimer) }
})
</script>

<template>
  <div class="layout">
    <header v-if="userStore.isLogin" class="header">
      <h1>🎓 <span class="grad-text">校园活动报名系统</span></h1>
      <nav class="nav">
        <router-link v-if="!userStore.isAdmin" to="/home" active-class="active">首页</router-link>
        <router-link v-if="!userStore.isAdmin" to="/activities" active-class="active">活动广场</router-link>
        <router-link v-if="!userStore.isAdmin" to="/my-registrations" active-class="active">我的报名</router-link>
        <template v-if="userStore.isAdmin">
          <router-link to="/dashboard" active-class="active">概览</router-link>
          <router-link to="/admin/activities" active-class="active">活动管理</router-link>
          <router-link to="/admin/registrations" active-class="active">报名管理</router-link>
        </template>
        <router-link to="/profile" active-class="active">👤 个人中心</router-link>
      </nav>
      <div class="user-info">
        <div class="notif-wrap">
          <button class="bell-btn" @click="togglePanel" aria-label="通知">
            🔔<span v-if="unread > 0" class="bell-badge">{{ unread > 99 ? '99+' : unread }}</span>
          </button>
          <div v-if="panelOpen" class="notif-panel">
            <div class="notif-head">
              <strong>📬 通知</strong>
              <button v-if="unread > 0" class="notif-read-all" @click="handleReadAll">全部已读</button>
            </div>
            <div v-if="notifications.length" class="notif-list">
              <div v-for="n in notifications" :key="n.id"
                   class="notif-item"
                   :class="{ unread: !n.readFlag, clickable: !!routeFor(n) }"
                   @click="openNotification(n)">
                <div class="notif-title">{{ iconFor(n.type) }} {{ n.title }}</div>
                <div v-if="n.content" class="notif-content">{{ n.content }}</div>
                <div class="notif-foot">
                  <span class="notif-time">{{ fmtDate(n.createTime) }}</span>
                  <button class="notif-del" @click.stop="removeNotification(n)" aria-label="删除通知">删除</button>
                </div>
              </div>
            </div>
            <div v-else class="notif-empty">暂无通知</div>
          </div>
        </div>
        <span class="user-chip" :class="userStore.isAdmin ? 'admin' : 'student'">
          {{ userStore.isAdmin ? '👨‍💼' : '✨' }} {{ userStore.realName }}
        </span>
        <button class="btn btn-danger" @click="handleLogout">退出</button>
      </div>
    </header>
    <main class="content">
      <router-view />
    </main>
    <AppToast />
    <ConfirmDialog ref="confirmRef" />
  </div>
</template>

<style>
.layout { min-height: 100vh; }
.content { min-height: calc(100vh - 70px); }

/* ===== 通知中心 ===== */
.notif-wrap { position: relative; }
.bell-btn {
  position: relative; border: none; background: #f1f2f6; border-radius: 12px;
  width: 40px; height: 40px; font-size: 18px; cursor: pointer; transition: 0.2s ease;
}
.bell-btn:hover { background: #e2e4ea; transform: translateY(-1px); }
.bell-badge {
  position: absolute; top: -6px; right: -6px; min-width: 18px; height: 18px;
  padding: 0 5px; border-radius: 9px; background: #ff4757; color: #fff;
  font-size: 11px; font-weight: 700; line-height: 18px; text-align: center;
}
.notif-panel {
  position: absolute; right: 0; top: 48px; width: 340px; max-height: 420px;
  background: #fff; border-radius: 16px; box-shadow: 0 12px 40px rgba(0, 0, 0, 0.16);
  border: 1px solid rgba(0, 0, 0, 0.05); z-index: 999; display: flex; flex-direction: column;
  overflow: hidden;
}
.notif-head {
  display: flex; justify-content: space-between; align-items: center;
  padding: 14px 16px; border-bottom: 1px solid #f0f0f5;
}
.notif-read-all {
  border: none; background: none; color: #667eea; font-size: 12px;
  font-weight: 600; cursor: pointer;
}
.notif-list { overflow-y: auto; }
.notif-item { padding: 12px 16px; border-bottom: 1px solid #f7f7fa; }
.notif-item.unread { background: #f5f7ff; }
.notif-title { font-size: 14px; font-weight: 600; color: #1d1d1f; }
.notif-content { font-size: 13px; color: #666; margin-top: 4px; line-height: 1.5; }
.notif-time { font-size: 11px; color: #aaa; margin-top: 6px; }
.notif-empty { padding: 32px 0; text-align: center; color: #aaa; font-size: 13px; }
.notif-item.clickable { cursor: pointer; transition: background 0.15s ease; }
.notif-item.clickable:hover { background: #fafbff; }
.notif-item.unread.clickable:hover { background: #eef1ff; }
.notif-foot { display: flex; justify-content: space-between; align-items: center; margin-top: 6px; }
.notif-foot .notif-time { margin-top: 0; }
.notif-del {
  border: none; background: none; color: #c0c4cc; font-size: 11px;
  cursor: pointer; padding: 2px 8px; border-radius: 6px; transition: 0.15s ease;
}
.notif-del:hover { color: #ff4757; background: #fff0f1; }
</style>