<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import http from '../api/http'
import { downloadResponseFile } from '../utils/download'

const loading = ref(false)
const list = ref([])
const page = reactive({ current: 1, size: 10, total: 0 })
const query = reactive({ keyword: '', status: '' })

const successCount = computed(() => list.value.filter((item) => item.loginStatus === 'SUCCESS').length)
const failedCount = computed(() => list.value.filter((item) => item.loginStatus !== 'SUCCESS').length)

const load = async () => {
  loading.value = true
  try {
    const res = await http.get('/login-logs', { params: { ...query, page: page.current, size: page.size } })
    list.value = res.data.records
    page.total = res.data.total
  } finally {
    loading.value = false
  }
}

const exportRows = async () => {
  const response = await http.get('/login-logs/export', { params: query, responseType: 'blob' })
  downloadResponseFile(response, 'login-logs.csv')
}

onMounted(load)
</script>

<template>
  <div>
    <div class="oa-toolbar">
      <div>
        <h3 class="oa-title">登录日志</h3>
        <p class="oa-subtitle">记录账号登录成功与失败情况，辅助审计与安全排查</p>
      </div>
    </div>
    <div class="oa-summary-grid">
      <div class="oa-summary-card"><div class="oa-summary-label">当前页日志</div><div class="oa-summary-value">{{ list.length }}</div><div class="oa-summary-hint">当前分页中的登录记录</div></div>
      <div class="oa-summary-card"><div class="oa-summary-label">成功登录</div><div class="oa-summary-value">{{ successCount }}</div><div class="oa-summary-hint">登录成功记录数量</div></div>
      <div class="oa-summary-card"><div class="oa-summary-label">失败登录</div><div class="oa-summary-value">{{ failedCount }}</div><div class="oa-summary-hint">密码错误、账号禁用等</div></div>
      <div class="oa-summary-card"><div class="oa-summary-label">总条数</div><div class="oa-summary-value">{{ page.total }}</div><div class="oa-summary-hint">登录审计日志累计条数</div></div>
    </div>
    <div class="oa-panel">
      <div class="oa-toolbar">
        <el-input v-model="query.keyword" placeholder="搜索账号/姓名/IP" style="max-width: 260px" clearable @keyup.enter="load" />
        <el-select v-model="query.status" placeholder="按状态筛选" clearable style="width: 160px">
          <el-option label="成功" value="SUCCESS" />
          <el-option label="失败" value="FAILED" />
        </el-select>
        <el-button plain @click="load">查询</el-button>
        <el-button plain @click="exportRows">导出CSV</el-button>
      </div>
      <el-table class="oa-table-animated" :data="list" v-loading="loading" border table-layout="auto">
        <template #empty><el-empty class="oa-empty" description="暂无登录日志" /></template>
        <el-table-column prop="username" label="账号" width="120" />
        <el-table-column prop="realName" label="姓名" width="120" />
        <el-table-column label="状态" width="100"><template #default="{ row }"><el-tag :type="row.loginStatus === 'SUCCESS' ? 'success' : 'danger'">{{ row.loginStatus === 'SUCCESS' ? '成功' : '失败' }}</el-tag></template></el-table-column>
        <el-table-column prop="failureReason" label="失败原因" min-width="180" show-overflow-tooltip />
        <el-table-column prop="ip" label="IP" width="140" />
        <el-table-column prop="createdAt" label="时间" width="180" />
      </el-table>
      <el-pagination :total="page.total" :page-size="page.size" :current-page="page.current" layout="total, prev, pager, next" @current-change="(v)=>{page.current=v;load()}" />
    </div>
  </div>
</template>
