<script setup>
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { useUserStore } from '../stores/user'
import { login, register, checkUsername } from '../api/auth'

const router = useRouter()
const userStore = useUserStore()

const mode = ref('login')
const username = ref('')
const password = ref('')
const realName = ref('')
const phone = ref('')
const confirmPassword = ref('')
const loading = ref(false)
const errorMsg = ref('')

// 用户名可用性实时检查（仅注册模式）
const usernameTip = ref({ visible: false, type: '', text: '' })
let checkTimer = null
let checkSeq = 0

function clearUsernameTip() {
  usernameTip.value = { visible: false, type: '', text: '' }
}

function onUsernameInput() {
  if (checkTimer) { clearTimeout(checkTimer); checkTimer = null }
  const u = username.value.trim()
  if (!u) { clearUsernameTip(); return }
  if (u.length < 3 || u.length > 50) {
    usernameTip.value = { visible: true, type: 'error', text: '用户名长度需在 3-50 个字符之间' }
    return
  }
  const seq = ++checkSeq
  checkTimer = setTimeout(async () => {
    try {
      const res = await checkUsername(u)
      if (seq !== checkSeq) return
      if (res.data && res.data.available) {
        usernameTip.value = { visible: true, type: 'ok', text: '✅ 该用户名可以使用' }
      } else {
        usernameTip.value = { visible: true, type: 'error', text: '这个用户名已经有人使用，请更改' }
      }
    } catch (e) {
      // 检查失败时静默，不阻断注册流程
    }
  }, 400)
}

function switchMode(m) {
  mode.value = m
  errorMsg.value = ''
  password.value = ''
  confirmPassword.value = ''
  clearUsernameTip()
  if (m === 'register' && username.value.trim()) {
    onUsernameInput()
  }
}

async function handleLogin() {
  errorMsg.value = ''
  if (!username.value.trim() || !password.value) {
    errorMsg.value = '请输入用户名和密码'
    return
  }
  loading.value = true
  try {
    const res = await login(username.value.trim(), password.value)
    userStore.setLogin(res.data.token, res.data.user)
    router.push(userStore.isAdmin ? '/dashboard' : '/home')
  } catch (e) {
    errorMsg.value = e.message
  } finally {
    loading.value = false
  }
}

async function handleRegister() {
  errorMsg.value = ''
  const u = username.value.trim()
  const rn = realName.value.trim()
  if (!u || u.length < 3 || u.length > 50) {
    errorMsg.value = '用户名长度需在 3-50 个字符之间'
    return
  }
  if (usernameTip.value.visible && usernameTip.value.type === 'error') {
    errorMsg.value = '该用户名已被占用，请更改后再注册'
    return
  }
  if (!password.value || password.value.length < 6) {
    errorMsg.value = '密码至少 6 位'
    return
  }
  if (password.value !== confirmPassword.value) {
    errorMsg.value = '两次输入的密码不一致'
    return
  }
  if (!rn) {
    errorMsg.value = '真实姓名不能为空'
    return
  }
  loading.value = true
  try {
    const res = await register({
      username: u,
      password: password.value,
      realName: rn,
      phone: phone.value ? phone.value.trim() : '',
    })
    userStore.setLogin(res.data.token, res.data.user)
    router.push(userStore.isAdmin ? '/dashboard' : '/home')
  } catch (e) {
    errorMsg.value = e.message
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login-page">
    <div class="bg-grid"></div>
    <div class="floating-icons">
      <span class="float-icon">🎓</span>
      <span class="float-icon">📚</span>
      <span class="float-icon">🎯</span>
      <span class="float-icon">✨</span>
      <span class="float-icon">🎉</span>
    </div>

    <div class="login-box">
      <div class="logo">🎓</div>
      <h2>校园活动报名系统</h2>
      <p class="subtitle">加入精彩校园生活，<br />遇见有趣的灵魂 ✨</p>

      <div class="mode-tabs">
        <span :class="{ active: mode === 'login' }" @click="switchMode('login')">登录</span>
        <span :class="{ active: mode === 'register' }" @click="switchMode('register')">注册</span>
      </div>

      <div v-if="errorMsg" class="error-msg">⚠️ {{ errorMsg }}</div>

      <form @submit.prevent="mode === 'login' ? handleLogin() : handleRegister()">
        <div class="form-item">
          <label>👤 用户名</label>
          <input v-model="username" @input="mode === 'register' ? onUsernameInput() : null" type="text" placeholder="3-50 个字符" autocomplete="username" />
          <div v-if="mode === 'register' && usernameTip.visible" class="username-tip" :class="usernameTip.type">{{ usernameTip.text }}</div>
        </div>
        <template v-if="mode === 'register'">
          <div class="form-item">
            <label>📛 真实姓名</label>
            <input v-model="realName" type="text" maxlength="50" placeholder="请输入真实姓名" autocomplete="name" />
          </div>
          <div class="form-item">
            <label>📱 手机号（选填）</label>
            <input v-model="phone" type="text" maxlength="20" placeholder="用于活动联系" autocomplete="tel" />
          </div>
        </template>
        <div class="form-item">
          <label>🔒 密码</label>
          <input v-model="password" type="password" :placeholder="mode === 'register' ? '至少 6 位' : '请输入密码'" autocomplete="current-password" />
        </div>
        <div v-if="mode === 'register'" class="form-item">
          <label>🔒 确认密码</label>
          <input v-model="confirmPassword" type="password" placeholder="再次输入密码" autocomplete="new-password" />
        </div>
        <button type="submit" class="login-btn" :disabled="loading">{{ loading ? (mode === 'login' ? '登 录 中...' : '注 册 中...') : (mode === 'login' ? '开 始 校 园 之 旅' : '注 册 并 登 录') }}</button>
      </form>

      <div class="switch-mode">
        <template v-if="mode === 'login'">还没有账号？<a @click="switchMode('register')">立即注册 →</a></template>
        <template v-else>已有账号？<a @click="switchMode('login')">返回登录 →</a></template>
      </div>

      <div v-if="mode === 'login'" class="tips">
        🍀 测试账号
        <div class="user-types">
          <span class="user-type admin-type">👨‍💼 管理员：<code>admin</code></span>
          <span class="user-type student-type">🎓 学生：<code>student01</code></span>
        </div>
        <div style="margin-top:8px;">密码统一：<code>123456</code></div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.login-page {
  min-height: 100vh;
  background: linear-gradient(135deg, #667eea 0%, #764ba2 50%, #f093fb 100%);
  display: flex;
  align-items: center;
  justify-content: center;
  position: relative;
  overflow: hidden;
}
.bg-grid {
  position: fixed; top: -50%; left: -50%;
  width: 200%; height: 200%;
  background-image:
    radial-gradient(circle at 25% 25%, rgba(255,255,255,0.15) 1px, transparent 1px),
    radial-gradient(circle at 75% 75%, rgba(255,255,255,0.1) 1px, transparent 1px);
  background-size: 40px 40px, 60px 60px;
  animation: drift 25s linear infinite;
}
@keyframes drift {
  0% { transform: translate(0, 0) rotate(0deg); }
  100% { transform: translate(40px, 40px) rotate(360deg); }
}
.floating-icons { position: absolute; inset: 0; pointer-events: none; z-index: 0; }
.float-icon { position: absolute; opacity: 0.25; animation: float-up 8s ease-in-out infinite; font-size: 40px; }
.float-icon:nth-child(1) { top: 10%; left: 10%; animation-delay: 0s; font-size: 50px; }
.float-icon:nth-child(2) { top: 20%; right: 15%; animation-delay: 1.5s; font-size: 45px; }
.float-icon:nth-child(3) { bottom: 25%; left: 20%; animation-delay: 3s; font-size: 55px; }
.float-icon:nth-child(4) { bottom: 10%; right: 10%; animation-delay: 4.5s; font-size: 40px; }
.float-icon:nth-child(5) { top: 50%; left: 5%; animation-delay: 2s; font-size: 35px; }
@keyframes float-up {
  0%, 100% { transform: translateY(0) rotate(0deg); }
  50% { transform: translateY(-20px) rotate(10deg); }
}
.login-box {
  width: 440px;
  background: rgba(255,255,255,0.97);
  padding: 50px 42px;
  border-radius: 32px;
  box-shadow: 0 30px 90px rgba(0,0,0,0.3), 0 0 0 1px rgba(255,255,255,0.2);
  position: relative;
  z-index: 1;
}
.logo {
  width: 80px; height: 80px;
  margin: 0 auto 22px;
  background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
  border-radius: 24px;
  display: flex; align-items: center; justify-content: center;
  font-size: 44px;
  box-shadow: 0 12px 35px rgba(102,126,234,0.45);
  animation: pulse 3s ease-in-out infinite;
}
@keyframes pulse {
  0%, 100% { transform: scale(1); }
  50% { transform: scale(1.05); }
}
.login-box h2 { text-align: center; color: #1d1d1f; font-weight: 800; font-size: 28px; margin-bottom: 6px; letter-spacing: 1px; }
.subtitle { text-align: center; color: #86868b; font-size: 14px; margin-bottom: 38px; line-height: 1.6; }
.form-item { margin-bottom: 24px; }
.form-item label { display: block; color: #333336; font-size: 13px; font-weight: 600; margin-bottom: 10px; }
.form-item input {
  width: 100%;
  padding: 15px 18px;
  border: 2px solid #e5e5ea;
  border-radius: 14px;
  font-size: 15px;
  background: #fafafa;
  outline: none;
  transition: all 0.3s cubic-bezier(0.4, 0, 0.2, 1);
  box-sizing: border-box;
  font-family: inherit;
}
.form-item input:focus {
  border-color: #667eea;
  background: #fff;
  box-shadow: 0 0 0 5px rgba(102,126,234,0.15);
  transform: translateY(-1px);
}
.username-tip {
  margin-top: 8px;
  font-size: 12px;
  font-weight: 600;
  line-height: 1.4;
}
.username-tip.error { color: #ff3b30; }
.username-tip.ok { color: #34c759; }
.login-btn {
  width: 100%;
  padding: 17px;
  border: none;
  border-radius: 16px;
  font-size: 16px;
  font-weight: 700;
  background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
  color: #fff;
  cursor: pointer;
  transition: all 0.3s cubic-bezier(0.4, 0, 0.2, 1);
  margin-top: 10px;
  box-shadow: 0 10px 30px rgba(102,126,234,0.4);
  letter-spacing: 4px;
  font-family: inherit;
}
.login-btn:hover:not(:disabled) { transform: translateY(-3px); box-shadow: 0 15px 40px rgba(102,126,234,0.5); }
.login-btn:active { transform: translateY(0); }
.login-btn:disabled { opacity: 0.7; cursor: not-allowed; }
.mode-tabs { display: flex; gap: 10px; margin-bottom: 22px; }
.mode-tabs span {
  flex: 1; text-align: center; padding: 11px 0; border-radius: 12px;
  background: #f3f4f8; color: #86868b; font-weight: 600; font-size: 14px;
  cursor: pointer; transition: all 0.25s ease;
}
.mode-tabs span.active {
  background: linear-gradient(135deg, #667eea 0%, #764ba2 100%);
  color: #fff; box-shadow: 0 6px 18px rgba(102,126,234,0.35);
}
.switch-mode { margin-top: 18px; text-align: center; font-size: 13px; color: #86868b; }
.switch-mode a { color: #667eea; font-weight: 600; cursor: pointer; margin-left: 4px; }
.switch-mode a:hover { text-decoration: underline; }
.error-msg {
  color: #ff3b30;
  font-size: 14px;
  text-align: center;
  margin-bottom: 20px;
  padding: 12px 16px;
  background: linear-gradient(135deg, #fff5f5, #ffe8e8);
  border-radius: 12px;
  border: 1px solid #ffd1d1;
}
.tips {
  margin-top: 28px;
  padding-top: 22px;
  border-top: 2px dashed #e5e5ea;
  font-size: 12px;
  color: #86868b;
  text-align: center;
  line-height: 2;
}
.tips code {
  background: linear-gradient(135deg, #eef2ff, #f3e8ff);
  padding: 3px 10px;
  border-radius: 6px;
  color: #667eea;
  font-family: inherit;
  font-weight: 600;
  margin: 0 2px;
}
.user-types { margin-top: 10px; display: flex; justify-content: center; gap: 10px; }
.user-type { padding: 6px 14px; border-radius: 20px; font-size: 11px; font-weight: 600; }
.admin-type { background: #fef3c7; color: #92400e; }
.student-type { background: #dbeafe; color: #1e40af; }
</style>