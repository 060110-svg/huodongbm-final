<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { useUserStore } from '../stores/user'
import { updateProfile, updatePassword, getUserInfo } from '../api/auth'
import { useToast } from '../utils/toast'
import { confirm } from '../utils/confirm'

const router = useRouter()
const userStore = useUserStore()
const toast = useToast()

const loading = ref(true)
const profileForm = ref({ realName: '', phone: '' })
const profileSubmitting = ref(false)

const pwdForm = ref({ oldPassword: '', newPassword: '', confirmPassword: '' })
const pwdSubmitting = ref(false)

const roleLabel = computed(() => (userStore.isAdmin ? '管理员' : '学生'))
const username = computed(() => userStore.user?.username || '')

onMounted(async () => {
  try {
    const res = await getUserInfo()
    const u = res.data
    profileForm.value.realName = u.realName || ''
    profileForm.value.phone = u.phone || ''
    userStore.setUser(u)
  } catch (e) {
    profileForm.value.realName = userStore.user?.realName || ''
    profileForm.value.phone = userStore.user?.phone || ''
  } finally {
    loading.value = false
  }
})

async function saveProfile() {
  if (!profileForm.value.realName.trim()) {
    toast.error('真实姓名不能为空')
    return
  }
  if (profileForm.value.phone && profileForm.value.phone.length > 20) {
    toast.error('手机号不能超过 20 个字符')
    return
  }
  profileSubmitting.value = true
  try {
    const res = await updateProfile({
      realName: profileForm.value.realName.trim(),
      phone: profileForm.value.phone ? profileForm.value.phone.trim() : '',
    })
    userStore.setUser(res.data)
    toast.success('资料已更新')
  } catch (e) {
    toast.error(e.message)
  } finally {
    profileSubmitting.value = false
  }
}

async function changePassword() {
  if (!pwdForm.value.oldPassword) {
    toast.error('请输入原密码')
    return
  }
  if (!pwdForm.value.newPassword || pwdForm.value.newPassword.length < 6) {
    toast.error('新密码至少 6 位')
    return
  }
  if (pwdForm.value.newPassword !== pwdForm.value.confirmPassword) {
    toast.error('两次输入的新密码不一致')
    return
  }
  const ok = await confirm({ title: '修改密码', message: '密码修改成功后需要重新登录，确定继续吗？', okText: '确认修改' })
  if (!ok) return
  pwdSubmitting.value = true
  try {
    await updatePassword({
      oldPassword: pwdForm.value.oldPassword,
      newPassword: pwdForm.value.newPassword,
    })
    toast.success('密码修改成功，请使用新密码重新登录')
    userStore.logout()
    router.push('/login')
  } catch (e) {
    toast.error(e.message)
  } finally {
    pwdSubmitting.value = false
  }
}
</script>

<template>
  <div class="container-narrow">
    <div v-if="loading" class="view-loading">加载中...</div>
    <template v-else>
      <div class="page-hero hero-primary">
        <div class="page-hero-content">
          <h2>👤 个人中心</h2>
          <p>管理你的账号资料与登录密码～</p>
        </div>
      </div>

      <div class="form-card">
        <h3 style="margin:0 0 18px;">📝 基本资料</h3>
        <div class="form-item">
          <label>用户名</label>
          <input :value="username" disabled />
        </div>
        <div class="form-row">
          <div class="form-item">
            <label>角色</label>
            <input :value="roleLabel" disabled />
          </div>
          <div class="form-item">
            <label>真实姓名<span class="required">*</span></label>
            <input v-model="profileForm.realName" type="text" maxlength="50" placeholder="请输入真实姓名" />
          </div>
        </div>
        <div class="form-item">
          <label>手机号</label>
          <input v-model="profileForm.phone" type="text" maxlength="20" placeholder="选填，用于活动联系" />
        </div>
        <div class="form-actions">
          <button type="button" class="btn btn-primary" :disabled="profileSubmitting" @click="saveProfile">
            {{ profileSubmitting ? '保存中...' : '💾 保存资料' }}
          </button>
        </div>
      </div>

      <div class="form-card" style="margin-top:24px;">
        <h3 style="margin:0 0 18px;">🔒 修改密码</h3>
        <div class="form-item">
          <label>原密码<span class="required">*</span></label>
          <input v-model="pwdForm.oldPassword" type="password" autocomplete="current-password" placeholder="请输入当前密码" />
        </div>
        <div class="form-row">
          <div class="form-item">
            <label>新密码<span class="required">*</span></label>
            <input v-model="pwdForm.newPassword" type="password" autocomplete="new-password" placeholder="至少 6 位" />
          </div>
          <div class="form-item">
            <label>确认新密码<span class="required">*</span></label>
            <input v-model="pwdForm.confirmPassword" type="password" autocomplete="new-password" placeholder="再次输入新密码" />
          </div>
        </div>
        <div class="form-actions">
          <button type="button" class="btn btn-danger" :disabled="pwdSubmitting" @click="changePassword">
            {{ pwdSubmitting ? '提交中...' : '🔑 修改密码' }}
          </button>
        </div>
      </div>
    </template>
  </div>
</template>