<script setup>
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '../stores/auth'

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()
const loading = ref(false)
const form = reactive({ username: 'admin', password: 'Admin@123456' })

const onSubmit = async () => {
  loading.value = true
  try {
    await auth.login(form)
    ElMessage.success('登录成功')
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/dashboard'
    router.push(redirect)
  } catch (error) {
    ElMessage.error(error.message || '登录失败')
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login-page">
    <div class="login-card">
      <div class="login-badge">Swiss Clean · Emerald</div>
      <h1>老干部中心管理系统</h1>
      <p>PC 管理后台 · Vue3 + Spring Boot</p>
      <el-form :model="form" label-position="top">
        <el-form-item label="用户名">
          <el-input v-model="form.username" />
        </el-form-item>
        <el-form-item label="密码">
          <el-input v-model="form.password" show-password />
        </el-form-item>
        <el-button class="submit-btn" type="primary" :loading="loading" @click="onSubmit">进入系统</el-button>
      </el-form>
    </div>
  </div>
</template>

<style scoped>
.login-page {
  min-height: 100vh;
  display: flex;
  justify-content: center;
  align-items: center;
  background: #f5fbf8;
}
.login-card {
  width: 420px;
  border-radius: 16px;
  background: #ffffff;
  padding: 34px;
  border: 1px solid #e1eee9;
  box-shadow: 0 10px 30px rgba(15, 118, 110, 0.08);
}
.login-badge {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: #0f766e;
  border: 1px solid #cbe7df;
  background: #eef8f5;
  border-radius: 999px;
  padding: 4px 10px;
  margin-bottom: 14px;
}
h1 {
  margin: 0;
  color: #064e3b;
  font-size: 28px;
  letter-spacing: .2px;
}
p { color: #6a8b81; margin: 10px 0 24px; }
.submit-btn { width: 100%; height: 42px; margin-top: 8px; }
</style>
