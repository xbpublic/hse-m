<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { EditPen, Lock, Phone, RefreshRight, Refresh, User, Ticket } from '@element-plus/icons-vue'
import QRCode from 'qrcode'
import { useAuthStore } from '../stores/auth'
import http from '../api/http'

const authStore = useAuthStore()
const router = useRouter()

const loading = ref(false)
const identityLoading = ref(false)
const identityQrUrl = ref('')
const identityTicket = reactive({ ticketNo: '', expiresAt: '', refreshAfter: '', reused: false, qrContent: '' })
const profile = reactive({ id: '', username: '', realName: '', phone: '', roleCode: '', status: 1 })
const passwordForm = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })

const roleLabel = computed(() => ({
  ADMIN: '管理员',
  AUDITOR: '审核员',
  OPERATOR: '运营岗',
  ELDER: '老干部'
}[profile.roleCode] || profile.roleCode || '未知'))

const statusLabel = computed(() => profile.status === 1 ? '启用' : '禁用')
const isElder = computed(() => profile.roleCode === 'ELDER')

const load = async () => {
  loading.value = true
  try {
    const data = await authStore.fetchProfile()
    if (data) Object.assign(profile, data)
    if (profile.roleCode === 'ELDER') {
      await loadIdentityCode()
    } else {
      identityQrUrl.value = ''
      Object.assign(identityTicket, { ticketNo: '', expiresAt: '', refreshAfter: '', reused: false, qrContent: '' })
    }
  } finally {
    loading.value = false
  }
}

const loadIdentityCode = async () => {
  if (!isElder.value) return
  identityLoading.value = true
  try {
    const res = await http.get('/user/identity-codes/current')
    const data = res.data || {}
    Object.assign(identityTicket, {
      ticketNo: data.ticketNo || '',
      expiresAt: data.expiresAt || '',
      refreshAfter: data.refreshAfter || '',
      reused: !!data.reused,
      qrContent: data.qrContent || ''
    })
    identityQrUrl.value = data.qrContent
      ? await QRCode.toDataURL(data.qrContent, {
          errorCorrectionLevel: 'M',
          margin: 1,
          width: 240,
          color: {
            dark: '#064e3b',
            light: '#ffffff'
          }
        })
      : ''
  } catch (error) {
    identityQrUrl.value = ''
    ElMessage.error(error.message || '身份码加载失败')
  } finally {
    identityLoading.value = false
  }
}

const saveProfile = async () => {
  loading.value = true
  try {
    await authStore.updateProfile({ realName: profile.realName, phone: profile.phone })
    ElMessage.success('个人资料已更新')
    await load()
  } catch (error) {
    ElMessage.error(error.message || '更新失败')
  } finally {
    loading.value = false
  }
}

const changePassword = async () => {
  if (!passwordForm.oldPassword || !passwordForm.newPassword) {
    ElMessage.warning('请填写完整的密码信息')
    return
  }
  if (passwordForm.newPassword !== passwordForm.confirmPassword) {
    ElMessage.warning('两次输入的新密码不一致')
    return
  }
  loading.value = true
  try {
    await authStore.changePassword({ oldPassword: passwordForm.oldPassword, newPassword: passwordForm.newPassword })
    ElMessage.success('密码修改成功，请重新登录')
    authStore.logout()
    router.push('/login')
  } catch (error) {
    ElMessage.error(error.message || '修改失败')
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div>
    <div class="oa-toolbar">
      <div>
        <h3 class="oa-title">个人中心</h3>
        <p class="oa-subtitle">维护登录账号的基础资料，并可安全修改当前密码</p>
      </div>
      <el-tag type="success" effect="plain">{{ profile.username || '未加载' }}</el-tag>
    </div>

    <div class="profile-grid">
      <div class="oa-panel profile-card">
        <div class="profile-hero">
          <div class="profile-avatar"><el-icon><User /></el-icon></div>
          <div>
            <h4>{{ profile.realName || '管理员' }}</h4>
            <p>{{ profile.username || '账号信息加载中' }}</p>
          </div>
        </div>

        <div class="profile-meta">
          <div><span>角色</span><strong>{{ roleLabel }}</strong></div>
          <div><span>状态</span><strong>{{ statusLabel }}</strong></div>
          <div><span>账号</span><strong>{{ profile.username }}</strong></div>
          <div><span>编号</span><strong>#{{ profile.id }}</strong></div>
        </div>

        <el-divider />

        <el-form label-position="top" :disabled="loading">
          <el-form-item label="姓名">
            <el-input v-model="profile.realName" placeholder="请输入姓名" />
          </el-form-item>
          <el-form-item label="手机号">
            <el-input v-model="profile.phone" placeholder="请输入手机号" />
          </el-form-item>
          <el-button type="primary" :loading="loading" @click="saveProfile">
            <el-icon><EditPen /></el-icon>
            保存资料
          </el-button>
        </el-form>
      </div>

      <div class="oa-panel profile-card">
        <div class="profile-section-title">
          <div>
            <h4>修改密码</h4>
            <p>建议使用高强度密码，并在修改后重新登录</p>
          </div>
          <el-icon class="section-icon"><Lock /></el-icon>
        </div>

        <el-form label-position="top" :disabled="loading">
          <el-form-item label="原密码">
            <el-input v-model="passwordForm.oldPassword" type="password" show-password placeholder="请输入当前密码" />
          </el-form-item>
          <el-form-item label="新密码">
            <el-input v-model="passwordForm.newPassword" type="password" show-password placeholder="请输入新密码" />
          </el-form-item>
          <el-form-item label="确认新密码">
            <el-input v-model="passwordForm.confirmPassword" type="password" show-password placeholder="再次输入新密码" />
          </el-form-item>
          <el-button type="warning" :loading="loading" @click="changePassword">
            <el-icon><Lock /></el-icon>
            安全修改密码
          </el-button>
          <div class="password-tip">
            <el-icon><RefreshRight /></el-icon>
            变更后系统将自动退出，需要重新登录以保证账户安全。
          </div>
        </el-form>
      </div>
    </div>

    <div v-if="isElder" class="oa-panel identity-card">
      <div class="profile-section-title">
        <div>
          <h4>身份码</h4>
          <p>该二维码用于工作人员现场扫码核验，可直接进入当前老人对应的可签到活动</p>
        </div>
        <el-button plain :loading="identityLoading" @click="loadIdentityCode">
          <el-icon><Refresh /></el-icon>
          刷新身份码
        </el-button>
      </div>

      <div class="identity-body">
        <div class="identity-qr-shell">
          <div class="identity-qr">
            <el-skeleton v-if="identityLoading && !identityQrUrl" :rows="5" animated />
            <template v-else>
              <img v-if="identityQrUrl" :src="identityQrUrl" alt="身份码二维码" />
              <div v-else class="identity-empty">
                <el-icon><Ticket /></el-icon>
                <span>暂无可用身份码</span>
              </div>
            </template>
          </div>
          <div class="identity-meta-line">
            <span>票号</span>
            <strong>{{ identityTicket.ticketNo || '加载中' }}</strong>
          </div>
        </div>

        <div class="identity-info">
          <div class="identity-info-item">
            <span>状态</span>
            <strong>{{ identityTicket.reused ? '复用中' : '新生成' }}</strong>
          </div>
          <div class="identity-info-item">
            <span>过期时间</span>
            <strong>{{ identityTicket.expiresAt || '未加载' }}</strong>
          </div>
          <div class="identity-info-item">
            <span>建议刷新时间</span>
            <strong>{{ identityTicket.refreshAfter || '未加载' }}</strong>
          </div>
          <div class="identity-info-item">
            <span>二维码内容</span>
            <strong class="identity-content">{{ identityTicket.qrContent || '未加载' }}</strong>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.profile-grid {
  display: grid;
  grid-template-columns: 1.05fr .95fr;
  gap: 16px;
}

.profile-card {
  padding: 20px;
}

.profile-hero {
  display: flex;
  align-items: center;
  gap: 14px;
}

.profile-avatar {
  width: 56px;
  height: 56px;
  border-radius: 18px;
  background: linear-gradient(135deg, #0f766e, #19a78f);
  color: #fff;
  display: grid;
  place-items: center;
  font-size: 26px;
  box-shadow: 0 10px 24px rgba(15, 118, 110, 0.18);
}

.profile-hero h4,
.profile-section-title h4 {
  margin: 0;
  color: #064e3b;
  font-size: 20px;
}

.profile-hero p,
.profile-section-title p {
  margin: 6px 0 0;
  color: #6a8b81;
  font-size: 13px;
}

.profile-meta {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
  margin-top: 18px;
}

.profile-meta div {
  border: 1px solid #dceee7;
  border-radius: 14px;
  background: #f8fcfa;
  padding: 12px;
}

.profile-meta span {
  display: block;
  color: #7ea39a;
  font-size: 12px;
  margin-bottom: 6px;
}

.profile-meta strong {
  color: #064e3b;
  font-size: 14px;
}

.profile-section-title {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 16px;
}

.section-icon {
  font-size: 22px;
  color: #0f766e;
  margin-top: 4px;
}

.password-tip {
  margin-top: 14px;
  padding: 12px 14px;
  border-radius: 12px;
  background: #fff7e8;
  color: #a16207;
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
}

.identity-card {
  margin-top: 16px;
  padding: 20px;
}

.identity-body {
  display: grid;
  grid-template-columns: 280px 1fr;
  gap: 18px;
  align-items: start;
}

.identity-qr-shell {
  border: 1px solid #dceee7;
  border-radius: 18px;
  background: #f8fcfa;
  padding: 16px;
}

.identity-qr {
  min-height: 240px;
  display: grid;
  place-items: center;
  border-radius: 14px;
  background: #ffffff;
  border: 1px solid #e4f2ec;
  overflow: hidden;
}

.identity-qr img {
  width: 240px;
  height: 240px;
  display: block;
}

.identity-empty {
  min-height: 240px;
  display: grid;
  place-items: center;
  gap: 8px;
  color: #6a8b81;
  font-size: 13px;
}

.identity-empty .el-icon {
  font-size: 28px;
  color: #0f766e;
}

.identity-meta-line {
  margin-top: 12px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.identity-meta-line span,
.identity-info-item span {
  color: #7ea39a;
  font-size: 12px;
}

.identity-meta-line strong,
.identity-info-item strong {
  color: #064e3b;
  font-size: 14px;
  word-break: break-all;
}

.identity-info {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.identity-info-item {
  border: 1px solid #dceee7;
  border-radius: 14px;
  background: #ffffff;
  padding: 14px;
}

.identity-content {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, "Liberation Mono", "Courier New", monospace;
}

@media (max-width: 1120px) {
  .profile-grid {
    grid-template-columns: 1fr;
  }

  .identity-body {
    grid-template-columns: 1fr;
  }

  .identity-info {
    grid-template-columns: 1fr;
  }
}
</style>
