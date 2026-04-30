<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '../api/http'
import { useAuthStore } from '../stores/auth'
import { CircleCheck, Clock, DocumentChecked, Warning } from '@element-plus/icons-vue'
import { downloadResponseFile } from '../utils/download'

const loading = ref(false)
const list = ref([])
const selectedRows = ref([])
const page = reactive({ current: 1, size: 10, total: 0 })
const query = reactive({ keyword: '', status: '' })
const authStore = useAuthStore()

const statusText = {
  PENDING: '待审核',
  APPROVED: '已通过',
  REJECTED: '已驳回'
}

const pendingCount = computed(() => list.value.filter((item) => item.status === 'PENDING').length)
const approvedCount = computed(() => list.value.filter((item) => item.status === 'APPROVED').length)
const rejectedCount = computed(() => list.value.filter((item) => item.status === 'REJECTED').length)
const hasSelection = computed(() => selectedRows.value.length > 0)

const loadList = async () => {
  loading.value = true
  try {
    const res = await http.get('/certificates/applications', { params: { ...query, page: page.current, size: page.size } })
    list.value = res.data.records
    page.total = res.data.total
  } finally {
    loading.value = false
  }
}

const approve = async (row) => {
  await http.patch(`/certificates/applications/${row.id}/approve`)
  ElMessage.success('已通过')
  await loadList()
}

const reject = async (row) => {
  const { value } = await ElMessageBox.prompt('请输入驳回原因', '驳回申请', { inputValue: '材料不完整' })
  await http.patch(`/certificates/applications/${row.id}/reject`, { reason: value })
  ElMessage.success('已驳回')
  await loadList()
}

const batchApprove = async () => {
  await http.post('/certificates/applications/batch-approve', { ids: selectedRows.value.map((item) => item.id) })
  ElMessage.success('批量通过完成')
  await loadList()
}

const batchReject = async () => {
  const { value } = await ElMessageBox.prompt('请输入批量驳回原因', '批量驳回', { inputValue: '材料不完整' })
  await http.post('/certificates/applications/batch-reject', { ids: selectedRows.value.map((item) => item.id), reason: value })
  ElMessage.success('批量驳回完成')
  await loadList()
}

const exportRows = async () => {
  const response = await http.get('/certificates/applications/export', { params: query, responseType: 'blob' })
  downloadResponseFile(response, 'certificate-applications.csv')
}

const handleSelectionChange = (rows) => {
  selectedRows.value = rows
}

onMounted(loadList)
</script>

<template>
  <div>
    <div class="oa-toolbar">
      <div>
        <h3 class="oa-title">证件申办审核</h3>
        <p class="oa-subtitle">处理证件申请单据，形成完整审核留痕</p>
      </div>
      <el-tag type="warning" effect="plain">待审核 {{ pendingCount }} 条</el-tag>
    </div>

    <div class="oa-summary-grid">
      <div class="oa-summary-card">
        <div class="oa-summary-label"><el-icon><DocumentChecked /></el-icon>本页申请量</div>
        <div class="oa-summary-value">{{ list.length }}</div>
        <div class="oa-summary-hint">当前页证件申请记录</div>
      </div>
      <div class="oa-summary-card">
        <div class="oa-summary-label"><el-icon><Clock /></el-icon>待审核</div>
        <div class="oa-summary-value">{{ pendingCount }}</div>
        <div class="oa-summary-hint">需要审核岗优先处理</div>
      </div>
      <div class="oa-summary-card">
        <div class="oa-summary-label"><el-icon><CircleCheck /></el-icon>已通过</div>
        <div class="oa-summary-value">{{ approvedCount }}</div>
        <div class="oa-summary-hint">审核完成，可进入办结流程</div>
      </div>
      <div class="oa-summary-card">
        <div class="oa-summary-label"><el-icon><Warning /></el-icon>已驳回</div>
        <div class="oa-summary-value">{{ rejectedCount }}</div>
        <div class="oa-summary-hint">建议跟进原因并指导补正</div>
      </div>
    </div>

    <div class="oa-panel">
      <div class="oa-toolbar">
        <el-input v-model="query.keyword" placeholder="搜索申请内容/申请人" style="max-width: 260px" clearable @keyup.enter="loadList" />
        <el-select v-model="query.status" placeholder="按状态筛选" clearable style="width: 160px">
          <el-option label="待审核" value="PENDING" />
          <el-option label="已通过" value="APPROVED" />
          <el-option label="已驳回" value="REJECTED" />
        </el-select>
        <el-button plain @click="loadList">查询</el-button>
        <el-button v-if="authStore.canAudit" type="success" plain :disabled="!hasSelection" @click="batchApprove">批量通过</el-button>
        <el-button v-if="authStore.canAudit" type="danger" plain :disabled="!hasSelection" @click="batchReject">批量驳回</el-button>
        <el-button plain @click="exportRows">导出CSV</el-button>
      </div>
      <el-table class="oa-table-animated" :data="list" v-loading="loading" border table-layout="auto" @selection-change="handleSelectionChange">
        <template #empty>
          <el-empty class="oa-empty" description="暂无证件申请" />
        </template>
        <el-table-column type="selection" width="48" :selectable="(row) => row.status === 'PENDING'" />
        <el-table-column prop="id" label="申请ID" width="90" />
        <el-table-column label="申请人" min-width="130">
          <template #default="scope">
            {{ scope.row.userName || `用户#${scope.row.userId}` }}
          </template>
        </el-table-column>
        <el-table-column prop="certificateTypeId" label="证件类型" width="100" />
        <el-table-column prop="applyContent" label="申请内容" min-width="200" show-overflow-tooltip />
        <el-table-column prop="materials" label="材料说明" min-width="180" show-overflow-tooltip />
        <el-table-column label="状态" width="120">
          <template #default="scope">
            <el-tag :type="scope.row.status === 'APPROVED' ? 'success' : scope.row.status === 'REJECTED' ? 'danger' : 'warning'">
              {{ statusText[scope.row.status] || scope.row.status }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="170">
          <template #default="scope">
            <el-button
              v-if="authStore.canAudit"
              type="success"
              link
              @click="approve(scope.row)"
              :disabled="scope.row.status !== 'PENDING'"
            >通过</el-button>
            <el-button
              v-if="authStore.canAudit"
              type="danger"
              link
              @click="reject(scope.row)"
              :disabled="scope.row.status !== 'PENDING'"
            >驳回</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination v-model:current-page="page.current" v-model:page-size="page.size" :total="page.total" layout="prev, pager, next,total" @current-change="loadList" />
    </div>
  </div>
</template>
