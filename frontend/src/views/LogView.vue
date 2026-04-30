<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import http from '../api/http'
import { CircleCheck, Warning, Histogram } from '@element-plus/icons-vue'

const loading = ref(false)
const list = ref([])
const page = reactive({ current: 1, size: 10, total: 0 })
const successCount = computed(() => list.value.filter((item) => item.result === 'SUCCESS').length)
const failedCount = computed(() => list.value.filter((item) => item.result !== 'SUCCESS').length)

const load = async () => {
  loading.value = true
  try {
    const res = await http.get('/logs/operations', { params: { page: page.current, size: page.size } })
    list.value = res.data.records
    page.total = res.data.total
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
        <h3 class="oa-title">系统操作日志</h3>
        <p class="oa-subtitle">记录关键操作行为，满足审计追溯要求</p>
      </div>
      <el-tag type="info" effect="plain">共 {{ page.total }} 条</el-tag>
    </div>

    <div class="oa-summary-grid">
      <div class="oa-summary-card">
        <div class="oa-summary-label"><el-icon><Histogram /></el-icon>当前页日志</div>
        <div class="oa-summary-value">{{ list.length }}</div>
        <div class="oa-summary-hint">按模块与动作统一追踪</div>
      </div>
      <div class="oa-summary-card">
        <div class="oa-summary-label"><el-icon><CircleCheck /></el-icon>成功结果</div>
        <div class="oa-summary-value">{{ successCount }}</div>
        <div class="oa-summary-hint">已成功执行的操作条目</div>
      </div>
      <div class="oa-summary-card">
        <div class="oa-summary-label"><el-icon><Warning /></el-icon>异常结果</div>
        <div class="oa-summary-value">{{ failedCount }}</div>
        <div class="oa-summary-hint">建议重点排查与复核</div>
      </div>
      <div class="oa-summary-card">
        <div class="oa-summary-label">审计提示</div>
        <div class="oa-summary-value">24h</div>
        <div class="oa-summary-hint">建议每日回看关键日志</div>
      </div>
    </div>

    <div class="oa-panel">
      <el-table class="oa-table-animated" :data="list" v-loading="loading" border table-layout="auto">
        <template #empty>
          <el-empty class="oa-empty" description="暂无日志记录" />
        </template>
        <el-table-column prop="operatorName" label="操作人" width="120" />
        <el-table-column prop="module" label="模块" width="120" />
        <el-table-column prop="action" label="动作" width="140" />
        <el-table-column prop="result" label="结果" width="100" />
        <el-table-column prop="ip" label="IP" width="140" />
        <el-table-column prop="detail" label="详情" show-overflow-tooltip />
        <el-table-column prop="createdAt" label="时间" width="180" />
      </el-table>
      <el-pagination v-model:current-page="page.current" v-model:page-size="page.size" :total="page.total" layout="prev, pager, next,total" @current-change="load" />
    </div>
  </div>
</template>
