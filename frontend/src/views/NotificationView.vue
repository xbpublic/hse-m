<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '../api/http'
import { useAuthStore } from '../stores/auth'
import { Bell, ChatDotRound, Message, SetUp } from '@element-plus/icons-vue'

const loading = ref(false)
const list = ref([])
const showDialog = ref(false)
const page = reactive({ current: 1, size: 10, total: 0 })
const form = reactive({ title: '', content: '', type: 'SYSTEM', targetType: 'ALL' })
const authStore = useAuthStore()
const systemCount = computed(() => list.value.filter((item) => item.type === 'SYSTEM').length)
const reservationCount = computed(() => list.value.filter((item) => item.type === 'RESERVATION').length)
const certificateCount = computed(() => list.value.filter((item) => item.type === 'CERTIFICATE').length)

const load = async () => {
  loading.value = true
  try {
    const res = await http.get('/notifications', { params: { page: page.current, size: page.size } })
    list.value = res.data.records
    page.total = res.data.total
  } finally {
    loading.value = false
  }
}

const save = async () => {
  await http.post('/notifications', form)
  ElMessage.success('发布成功')
  showDialog.value = false
  Object.assign(form, { title: '', content: '', type: 'SYSTEM', targetType: 'ALL' })
  await load()
}

onMounted(load)
</script>

<template>
  <div>
    <div class="oa-toolbar">
      <div>
        <h3 class="oa-title">消息中心</h3>
        <p class="oa-subtitle">统一发布系统公告、预约提醒与证件通知</p>
      </div>
      <el-tag type="success" effect="plain">当前 {{ page.total }} 条</el-tag>
      <el-button v-if="authStore.canOperate" type="primary" @click="showDialog = true">发布消息</el-button>
    </div>

    <div class="oa-summary-grid">
      <div class="oa-summary-card">
        <div class="oa-summary-label"><el-icon><Bell /></el-icon>当前页通知</div>
        <div class="oa-summary-value">{{ list.length }}</div>
        <div class="oa-summary-hint">按标题与类型统一管理</div>
      </div>
      <div class="oa-summary-card">
        <div class="oa-summary-label"><el-icon><SetUp /></el-icon>系统类</div>
        <div class="oa-summary-value">{{ systemCount }}</div>
        <div class="oa-summary-hint">平台公告与系统提示</div>
      </div>
      <div class="oa-summary-card">
        <div class="oa-summary-label"><el-icon><ChatDotRound /></el-icon>预约类</div>
        <div class="oa-summary-value">{{ reservationCount }}</div>
        <div class="oa-summary-hint">预约审核与排期通知</div>
      </div>
      <div class="oa-summary-card">
        <div class="oa-summary-label"><el-icon><Message /></el-icon>证件类</div>
        <div class="oa-summary-value">{{ certificateCount }}</div>
        <div class="oa-summary-hint">办证流程与结果推送</div>
      </div>
    </div>

    <div class="oa-panel">
      <el-table class="oa-table-animated" :data="list" v-loading="loading" border table-layout="auto">
        <template #empty>
          <el-empty class="oa-empty" description="暂无消息通知" />
        </template>
        <el-table-column prop="title" label="标题" min-width="200" />
        <el-table-column prop="type" label="类型" width="100" />
        <el-table-column prop="targetType" label="目标" width="100" />
        <el-table-column prop="publishTime" label="发布时间" width="180" />
        <el-table-column prop="content" label="内容" show-overflow-tooltip />
      </el-table>
      <el-pagination v-model:current-page="page.current" v-model:page-size="page.size" :total="page.total" layout="prev, pager, next,total" @current-change="load" />
    </div>

    <el-dialog v-if="authStore.canOperate" v-model="showDialog" title="发布消息">
      <el-form label-width="90px">
        <el-form-item label="标题"><el-input v-model="form.title" /></el-form-item>
        <el-form-item label="类型">
          <el-select v-model="form.type" style="width:100%">
            <el-option label="系统" value="SYSTEM" />
            <el-option label="预约" value="RESERVATION" />
            <el-option label="证件" value="CERTIFICATE" />
          </el-select>
        </el-form-item>
        <el-form-item label="内容"><el-input v-model="form.content" type="textarea" :rows="4" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="showDialog = false">取消</el-button>
        <el-button type="primary" @click="save">发布</el-button>
      </template>
    </el-dialog>
  </div>
</template>
