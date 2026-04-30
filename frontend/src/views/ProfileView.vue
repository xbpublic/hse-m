<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { EditPen, Lock, Phone, RefreshRight, User } from '@element-plus/icons-vue'
import { useAuthStore } from '../stores/auth'

const authStore = useAuthStore()
const router = useRouter()

const loading = ref(false)
const profile = reactive({ id: '', username: '', realName: '', phone: '', roleCode: '', status: 1 })
const passwordForm = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })

const roleLabel = computed(() => ({
  ADMIN: '管理员',
  AUDITOR: '审核员',
  OPERATOR: '运营岗'
}[profile.roleCode] || profile.roleCode || '未知'))

const statusLabel = computed(() => profile.status === 1 ? '启用' : '禁用')

const load = async () => {
  loading.value = true
  try {
    const data = await authStore.fetchProfile()
    if (data) Object.assign(profile, data)
  } finally {
    loading.value = false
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

@media (max-width: 1120px) {
  .profile-grid {
    grid-template-columns: 1fr;
  }
}
</style>
