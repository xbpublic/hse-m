<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '../api/http'
import { useAuthStore } from '../stores/auth'
import { CircleCheck, Key, User, UserFilled } from '@element-plus/icons-vue'

const page = reactive({ current: 1, size: 10, total: 0 })
const loading = ref(false)
const rows = ref([])
const dialogVisible = ref(false)
const form = reactive({ username: '', realName: '', password: 'Admin@123456', phone: '', roleCode: 'OPERATOR' })
const authStore = useAuthStore()
const enabledCount = computed(() => rows.value.filter((item) => item.status === 1).length)
const adminCount = computed(() => rows.value.filter((item) => item.roleCode === 'ADMIN').length)
const auditorCount = computed(() => rows.value.filter((item) => item.roleCode === 'AUDITOR').length)

const load = async () => {
  loading.value = true
  try {
    const res = await http.get('/users', { params: { page: page.current, size: page.size } })
    rows.value = res.data.records
    page.total = res.data.total
  } finally {
    loading.value = false
  }
}

const submit = async () => {
  await http.post('/users', form)
  ElMessage.success('新增成功')
  dialogVisible.value = false
  Object.assign(form, { username: '', realName: '', password: 'Admin@123456', phone: '', roleCode: 'OPERATOR' })
  await load()
}

const toggleStatus = async (row) => {
  await http.put(`/users/${row.id}`, {
    realName: row.realName,
    phone: row.phone,
    roleCode: row.roleCode,
    status: row.status === 1 ? 0 : 1
  })
  ElMessage.success('状态已更新')
  await load()
}

onMounted(load)
</script>

<template>
  <div>
    <div class="oa-toolbar">
      <div>
        <h3 class="oa-title">后台用户管理</h3>
        <p class="oa-subtitle">维护系统登录账号、角色分工与启停状态</p>
      </div>
      <el-tag type="success" effect="plain">总计 {{ page.total }} 人</el-tag>
      <el-button v-if="authStore.canManageUsers" type="primary" @click="dialogVisible = true">新增用户</el-button>
    </div>

    <div class="oa-summary-grid">
      <div class="oa-summary-card">
        <div class="oa-summary-label"><el-icon><User /></el-icon>当前页用户</div>
        <div class="oa-summary-value">{{ rows.length }}</div>
        <div class="oa-summary-hint">用于分页管理与快速检索</div>
      </div>
      <div class="oa-summary-card">
        <div class="oa-summary-label"><el-icon><CircleCheck /></el-icon>已启用</div>
        <div class="oa-summary-value">{{ enabledCount }}</div>
        <div class="oa-summary-hint">可正常登录并访问系统</div>
      </div>
      <div class="oa-summary-card">
        <div class="oa-summary-label"><el-icon><Key /></el-icon>管理员</div>
        <div class="oa-summary-value">{{ adminCount }}</div>
        <div class="oa-summary-hint">具备最高权限角色</div>
      </div>
      <div class="oa-summary-card">
        <div class="oa-summary-label"><el-icon><UserFilled /></el-icon>审核员</div>
        <div class="oa-summary-value">{{ auditorCount }}</div>
        <div class="oa-summary-hint">负责预约与证件审核</div>
      </div>
    </div>

    <div class="oa-panel">
      <el-table class="oa-table-animated" :data="rows" v-loading="loading" stripe table-layout="auto">
        <template #empty>
          <el-empty class="oa-empty" description="暂无用户数据" />
        </template>
        <el-table-column prop="id" label="ID" width="80" />
        <el-table-column prop="username" label="账号" />
        <el-table-column prop="realName" label="姓名" />
        <el-table-column prop="phone" label="手机号" />
        <el-table-column prop="roleCode" label="角色" width="120" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="row.status === 1 ? 'success' : 'danger'">{{ row.status === 1 ? '启用' : '禁用' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column v-if="authStore.canManageUsers" label="操作" width="120">
          <template #default="{ row }">
            <el-button type="primary" link @click="toggleStatus(row)">{{ row.status === 1 ? '禁用' : '启用' }}</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination
        style="margin-top: 14px; justify-content: flex-end"
        background
        layout="total, prev, pager, next"
        :total="page.total"
        :page-size="page.size"
        :current-page="page.current"
        @current-change="(v) => { page.current = v; load() }"
      />
    </div>

    <el-dialog v-if="authStore.canManageUsers" v-model="dialogVisible" title="新增用户" width="460px">
      <el-form label-width="86px">
        <el-form-item label="账号"><el-input v-model="form.username" /></el-form-item>
        <el-form-item label="姓名"><el-input v-model="form.realName" /></el-form-item>
        <el-form-item label="手机号"><el-input v-model="form.phone" /></el-form-item>
        <el-form-item label="角色">
          <el-select v-model="form.roleCode" style="width: 100%">
            <el-option label="管理员" value="ADMIN" />
            <el-option label="审核员" value="AUDITOR" />
            <el-option label="运营岗" value="OPERATOR" />
          </el-select>
        </el-form-item>
        <el-form-item label="密码"><el-input v-model="form.password" show-password /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>
