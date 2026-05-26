<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  Check,
  CircleCheck,
  Close,
  DocumentChecked,
  Refresh,
  Search,
  Timer,
  UserFilled,
  Warning
} from '@element-plus/icons-vue'
import http from '../api/http'

const route = useRoute()
const router = useRouter()

const DEFAULT_QUERY = {
  keyword: '',
  verifyStatus: 'PENDING',
  formerUnit: '',
  rankLevel: '',
  submittedStart: '',
  submittedEnd: ''
}

const statusText = {
  PENDING: '待审核',
  APPROVED: '已通过',
  REJECTED: '已驳回',
  UNVERIFIED: '未提交'
}

const accountStatusText = {
  ENABLED: '正常',
  DISABLED: '停用',
  BLACKLISTED: '黑名单'
}

const commonRejectReasons = ['证件不清', '资料缺失', '单位信息不完整']

const loading = ref(false)
const list = ref([])
const selectedRows = ref([])
const tableRef = ref(null)
const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref(null)
const reviewHistory = ref([])
const rejectReason = ref('')
const revealLoading = reactive({})
const revealedMobiles = reactive({})
const revealedIdentity = reactive({})
const metrics = reactive({
  pendingTotal: 0,
  todayNew: 0
})
const query = reactive({ ...DEFAULT_QUERY })
const page = reactive({
  current: 1,
  size: 10,
  total: 0
})

const pendingRows = computed(() => list.value.filter((item) => item.verifyStatus === 'PENDING'))
const selectedPendingRows = computed(() => selectedRows.value.filter((item) => item.verifyStatus === 'PENDING'))
const hasSelection = computed(() => selectedPendingRows.value.length > 0)
const averageWaitText = computed(() => {
  const rows = pendingRows.value.filter((item) => item.createdAt)
  if (!rows.length) return '--'
  const totalMs = rows.reduce((sum, item) => sum + Math.max(waitEndTime(item) - new Date(item.createdAt).getTime(), 0), 0)
  return formatDurationMs(totalMs / rows.length)
})

const today = () => {
  const value = new Date()
  const month = `${value.getMonth() + 1}`.padStart(2, '0')
  const day = `${value.getDate()}`.padStart(2, '0')
  return `${value.getFullYear()}-${month}-${day}`
}

const applyRouteQuery = () => {
  Object.assign(query, { ...DEFAULT_QUERY, ...route.query })
  page.current = Number(route.query.page || 1)
}

const waitEndTime = (row) => {
  if (row.verifyStatus === 'PENDING' || !row.reviewedAt) return Date.now()
  return new Date(row.reviewedAt).getTime()
}

const formatDurationMs = (value) => {
  if (!Number.isFinite(value) || value <= 0) return '刚提交'
  const minutes = Math.floor(value / 60000)
  if (minutes < 60) return `${Math.max(minutes, 1)}分`
  const hours = Math.floor(minutes / 60)
  const remain = minutes % 60
  if (hours < 24) return remain ? `${hours}时${remain}分` : `${hours}时`
  const days = Math.floor(hours / 24)
  const remainHours = hours % 24
  return remainHours ? `${days}天${remainHours}时` : `${days}天`
}

const waitingText = (row) => {
  if (!row.createdAt) return '--'
  return formatDurationMs(Math.max(waitEndTime(row) - new Date(row.createdAt).getTime(), 0))
}

const isWaitingUrgent = (row) => {
  if (!row.createdAt || row.verifyStatus !== 'PENDING') return false
  return Date.now() - new Date(row.createdAt).getTime() >= 12 * 60 * 60 * 1000
}

const formatDateTime = (value) => {
  if (!value) return '--'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return String(value).replace('T', ' ').slice(0, 16)
  const month = `${date.getMonth() + 1}`.padStart(2, '0')
  const day = `${date.getDate()}`.padStart(2, '0')
  const hours = `${date.getHours()}`.padStart(2, '0')
  const minutes = `${date.getMinutes()}`.padStart(2, '0')
  return `${month}-${day} ${hours}:${minutes}`
}

const displayValue = (value) => value || '--'

const documentStatus = (row) => {
  const hasIdCard = Boolean(row?.idCardNo || row?.idCardFrontUrl || row?.idCardBackUrl)
  return hasIdCard ? '完整' : '缺证件'
}

const syncRoute = () => {
  router.replace({
    path: route.path,
    query: {
      ...Object.fromEntries(Object.entries(query).filter(([, value]) => value !== '' && value != null)),
      page: page.current
    }
  })
}

const normalizePagePayload = (payload) => {
  const data = payload?.data || payload || {}
  return {
    records: data.records || [],
    total: Number(data.total || 0),
    page: Number(data.page || page.current),
    size: Number(data.size || data.pageSize || page.size)
  }
}

const fetchCount = async (params) => {
  const res = await http.get('/admin/elder-users', { params: { ...params, page: 1, size: 1 } })
  return normalizePagePayload(res).total
}

const loadMetrics = async () => {
  const day = today()
  const [pendingTotal, todayNew] = await Promise.all([
    fetchCount({ verifyStatus: 'PENDING' }),
    fetchCount({ verifyStatus: 'PENDING', submittedStart: day, submittedEnd: day })
  ])
  metrics.pendingTotal = pendingTotal
  metrics.todayNew = todayNew
}

const load = async () => {
  loading.value = true
  try {
    const params = { ...query, page: page.current, size: page.size }
    const res = await http.get('/admin/elder-users', { params })
    const data = normalizePagePayload(res)
    list.value = data.records
    page.total = data.total
    page.current = data.page
    page.size = data.size
    selectedRows.value = []
    tableRef.value?.clearSelection?.()
    syncRoute()
    await loadMetrics()
  } finally {
    loading.value = false
  }
}

const search = async () => {
  page.current = 1
  await load()
}

const resetQuery = async () => {
  Object.assign(query, DEFAULT_QUERY)
  page.current = 1
  await load()
}

const refresh = async () => {
  await load()
  ElMessage.success('已刷新审核队列')
}

const handleSelectionChange = (rows) => {
  selectedRows.value = rows
}

const selectableRow = (row) => row.verifyStatus === 'PENDING'

const selectPendingOnPage = () => {
  tableRef.value?.clearSelection?.()
  list.value.forEach((row) => {
    if (selectableRow(row)) tableRef.value?.toggleRowSelection?.(row, true)
  })
}

const approve = async (row, reason = '资料完整，审核通过') => {
  await http.patch(`/admin/elder-users/${row.id}/approve`, { reason })
  ElMessage.success('审核已通过')
  detailVisible.value = false
  await load()
}

const reject = async (row, reason) => {
  const finalReason = reason?.trim()
  if (!finalReason) {
    ElMessage.warning('请填写驳回原因')
    return
  }
  await http.patch(`/admin/elder-users/${row.id}/reject`, { reason: finalReason })
  ElMessage.success('已驳回申请')
  detailVisible.value = false
  await load()
}

const askReject = async (row) => {
  const { value } = await ElMessageBox.prompt('请填写驳回原因，原因会进入审核历史。', '驳回申请', {
    confirmButtonText: '驳回',
    cancelButtonText: '取消',
    inputPlaceholder: '例如：证件照片不清晰',
    inputValidator: (value) => Boolean(value?.trim()) || '驳回原因不能为空'
  })
  await reject(row, value)
}

const batchApprove = async () => {
  if (!hasSelection.value) return
  await ElMessageBox.confirm(`确认通过已选择的 ${selectedPendingRows.value.length} 条申请？`, '批量通过', {
    confirmButtonText: '通过',
    cancelButtonText: '取消',
    type: 'success'
  })
  const res = await http.post('/admin/elder-users/batch-approve', {
    ids: selectedPendingRows.value.map((item) => item.id),
    reason: '批量审核通过'
  })
  const data = res?.data || res
  ElMessage.success(`批量通过完成：成功 ${data.successCount ?? 0} 条，跳过 ${data.skippedCount ?? 0} 条`)
  await load()
}

const batchReject = async () => {
  if (!hasSelection.value) return
  const { value } = await ElMessageBox.prompt(`将驳回已选择的 ${selectedPendingRows.value.length} 条申请，请填写原因。`, '批量驳回', {
    confirmButtonText: '驳回',
    cancelButtonText: '取消',
    inputPlaceholder: '例如：资料信息不完整',
    inputValidator: (val) => Boolean(val?.trim()) || '批量驳回原因不能为空'
  })
  const res = await http.post('/admin/elder-users/batch-reject', {
    ids: selectedPendingRows.value.map((item) => item.id),
    reason: value
  })
  const data = res?.data || res
  ElMessage.success(`批量驳回完成：成功 ${data.successCount ?? 0} 条，跳过 ${data.skippedCount ?? 0} 条`)
  await load()
}

const openDetail = async (row) => {
  detailVisible.value = true
  detailLoading.value = true
  rejectReason.value = ''
  detail.value = null
  reviewHistory.value = []
  try {
    const [detailRes, historyRes] = await Promise.all([
      http.get(`/admin/elder-users/${row.id}`),
      http.get(`/admin/elder-users/${row.id}/review-history`)
    ])
    detail.value = detailRes.data
    reviewHistory.value = historyRes.data || []
  } finally {
    detailLoading.value = false
  }
}

const revealMobile = async (row, source = 'review-dialog') => {
  const id = row.id
  revealLoading[`mobile-${id}`] = true
  try {
    const res = await http.get(`/admin/elder-users/${id}/mobile`, { params: { source } })
    revealedMobiles[id] = res.data.mobile
    ElMessage.success('已显示完整手机号')
  } catch (error) {
    ElMessage.error(error?.message || '无权限查看完整手机号')
  } finally {
    revealLoading[`mobile-${id}`] = false
  }
}

const revealIdentity = async (row, source = 'review-dialog') => {
  const id = row.id
  revealLoading[`identity-${id}`] = true
  try {
    const res = await http.get(`/admin/elder-users/${id}/identity-info`, { params: { source } })
    revealedIdentity[id] = res.data
    ElMessage.success('已显示身份信息')
  } catch (error) {
    ElMessage.error(error?.message || '无权限查看身份证信息')
  } finally {
    revealLoading[`identity-${id}`] = false
  }
}

const mobileText = (row) => revealedMobiles[row.id] || row.mobile || '--'
const idCardText = (row) => revealedIdentity[row.id]?.idCardNo || row.idCardNo || '--'

const statusClass = (status) => ({
  PENDING: 'is-warning',
  APPROVED: 'is-success',
  REJECTED: 'is-danger',
  UNVERIFIED: 'is-muted',
  ENABLED: 'is-success',
  DISABLED: 'is-muted',
  BLACKLISTED: 'is-danger'
}[status] || 'is-muted')

const actionText = (value) => ({
  SUBMIT: '提交资料',
  RESUBMIT: '重新提交',
  APPROVE: '审核通过',
  REJECT: '审核驳回',
  STATUS_CHANGE: '状态调整'
}[value] || value || '审核记录')

watch(() => route.query, () => {
  if (route.path !== '/elder-users') return
  applyRouteQuery()
}, { deep: true })

onMounted(async () => {
  applyRouteQuery()
  await load()
})
</script>

<template>
  <section class="review-page">
    <div class="review-ambient review-ambient-a" />
    <div class="review-ambient review-ambient-b" />

    <header class="review-head">
      <div>
        <h2>注册审核</h2>
        <p>待处理的老干部账号申请</p>
      </div>
      <button class="ghost-btn" type="button" @click="refresh">
        <el-icon><Refresh /></el-icon>
        刷新
      </button>
    </header>

    <div class="metric-grid">
      <article class="metric-card tone-orange">
        <span>待审核</span>
        <strong>{{ metrics.pendingTotal }}</strong>
        <em>待处理</em>
      </article>
      <article class="metric-card tone-teal">
        <span>今日新增</span>
        <strong>{{ metrics.todayNew }}</strong>
        <em>今日</em>
      </article>
      <article class="metric-card tone-blue">
        <span>平均等待</span>
        <strong>{{ averageWaitText }}</strong>
        <em>本页</em>
      </article>
      <article class="metric-card tone-slate">
        <span>已选择</span>
        <strong>{{ selectedPendingRows.length }}</strong>
        <em>批量</em>
      </article>
    </div>

    <section class="filter-card">
      <div class="filter-main">
        <label class="filter-input is-search">
          <el-icon><Search /></el-icon>
          <input v-model.trim="query.keyword" placeholder="搜索姓名 / 手机号" @keyup.enter="search">
        </label>
        <label class="filter-input">
          <input v-model.trim="query.formerUnit" placeholder="原单位" @keyup.enter="search">
        </label>
        <label class="filter-input">
          <input v-model.trim="query.rankLevel" placeholder="职级" @keyup.enter="search">
        </label>
        <label class="filter-input">
          <input v-model="query.submittedStart" type="date" aria-label="提交开始时间">
        </label>
        <label class="filter-input">
          <input v-model="query.submittedEnd" type="date" aria-label="提交结束时间">
        </label>
      </div>
      <div class="filter-actions">
        <button class="dark-btn" type="button" @click="search">查询</button>
        <button class="ghost-btn compact" type="button" @click="resetQuery">重置</button>
      </div>
    </section>

    <section class="batch-card" :class="{ 'has-selection': hasSelection }">
      <div class="batch-left">
        <button class="check-box" type="button" :class="{ checked: hasSelection }" @click="selectPendingOnPage">
          <el-icon v-if="hasSelection"><Check /></el-icon>
        </button>
        <strong>已选择 {{ selectedPendingRows.length }} 人</strong>
        <span>勾选多条记录后统一审核，驳回需填写原因</span>
      </div>
      <div class="batch-actions">
        <button class="dark-btn" type="button" :disabled="!hasSelection" @click="batchApprove">批量通过</button>
        <button class="danger-btn" type="button" :disabled="!hasSelection" @click="batchReject">批量驳回</button>
      </div>
    </section>

    <section class="queue-card">
      <el-table
        ref="tableRef"
        v-loading="loading"
        class="review-table"
        :data="list"
        row-key="id"
        :row-class-name="({ row }) => selectedPendingRows.some((item) => item.id === row.id) ? 'is-selected-row' : ''"
        @selection-change="handleSelectionChange"
      >
        <el-table-column type="selection" width="48" :selectable="selectableRow" />
        <el-table-column label="姓名" min-width="96">
          <template #default="{ row }">
            <strong class="person-name">{{ displayValue(row.realName) }}</strong>
          </template>
        </el-table-column>
        <el-table-column label="手机号" min-width="126">
          <template #default="{ row }">{{ mobileText(row) }}</template>
        </el-table-column>
        <el-table-column label="原单位" min-width="148" show-overflow-tooltip>
          <template #default="{ row }">{{ displayValue(row.formerUnit) }}</template>
        </el-table-column>
        <el-table-column label="职级" width="88">
          <template #default="{ row }">{{ displayValue(row.rankLevel) }}</template>
        </el-table-column>
        <el-table-column label="提交时间" width="126">
          <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="等待" width="96">
          <template #default="{ row }">
            <span class="wait-text" :class="{ urgent: isWaitingUrgent(row) }">{{ waitingText(row) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="资料" width="88">
          <template #default="{ row }">
            <span class="mini-pill" :class="documentStatus(row) === '完整' ? 'is-success' : 'is-warning'">{{ documentStatus(row) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="96">
          <template #default="{ row }">
            <span class="mini-pill" :class="statusClass(row.verifyStatus)">{{ statusText[row.verifyStatus] || row.verifyStatus }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="204" fixed="right">
          <template #default="{ row }">
            <div class="row-actions">
              <button class="subtle-action" type="button" @click="openDetail(row)">详情</button>
              <button class="dark-action" type="button" :disabled="row.verifyStatus !== 'PENDING'" @click="approve(row)">通过</button>
              <button class="danger-action" type="button" :disabled="row.verifyStatus !== 'PENDING'" @click="askReject(row)">驳回</button>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <div class="queue-footer">
        <span>共 {{ page.total }} 条，每页 {{ page.size }} 条</span>
        <el-pagination
          v-model:current-page="page.current"
          v-model:page-size="page.size"
          :total="page.total"
          :pager-count="5"
          layout="prev, pager, next"
          background
          @current-change="load"
        />
      </div>
    </section>

    <el-dialog
      v-model="detailVisible"
      class="review-dialog"
      width="724px"
      :show-close="false"
      append-to-body
    >
      <div v-loading="detailLoading" class="detail-modal">
        <template v-if="detail">
          <button class="dialog-close" type="button" @click="detailVisible = false">
            <el-icon><Close /></el-icon>
          </button>
          <header class="dialog-head">
            <h3>注册资料审核</h3>
            <p>查看完整资料后完成通过或驳回，驳回必须填写原因。</p>
          </header>

          <section class="person-panel">
            <div class="person-icon">
              <el-icon><UserFilled /></el-icon>
            </div>
            <div>
              <strong>{{ displayValue(detail.realName) }}</strong>
              <span>{{ displayValue(detail.formerUnit) }} / {{ displayValue(detail.rankLevel) }}</span>
            </div>
            <span class="mini-pill is-warning">{{ statusText[detail.verifyStatus] || detail.verifyStatus }}</span>
          </section>

          <section class="detail-grid">
            <div class="detail-field">
              <span>姓名</span>
              <strong>{{ displayValue(detail.realName) }}</strong>
            </div>
            <div class="detail-field">
              <span>手机号</span>
              <strong>
                {{ mobileText(detail) }}
                <button class="inline-link" type="button" :disabled="revealLoading[`mobile-${detail.id}`]" @click="revealMobile(detail)">
                  查看
                </button>
              </strong>
            </div>
            <div class="detail-field">
              <span>性别</span>
              <strong>{{ displayValue(detail.gender) }}</strong>
            </div>
            <div class="detail-field">
              <span>原单位</span>
              <strong>{{ displayValue(detail.formerUnit) }}</strong>
            </div>
            <div class="detail-field">
              <span>职级</span>
              <strong>{{ displayValue(detail.rankLevel) }}</strong>
            </div>
            <div class="detail-field">
              <span>提交时间</span>
              <strong>{{ formatDateTime(detail.createdAt) }}</strong>
            </div>
            <div class="detail-field">
              <span>资料完整度</span>
              <strong>{{ documentStatus(detail) === '完整' ? '证件、手机号、单位已齐' : '证件信息待补充' }}</strong>
            </div>
            <div class="detail-field">
              <span>等待时长</span>
              <strong>{{ waitingText(detail) }}</strong>
            </div>
            <div class="detail-field">
              <span>证件状态</span>
              <strong>
                {{ idCardText(detail) }}
                <button class="inline-link" type="button" :disabled="revealLoading[`identity-${detail.id}`]" @click="revealIdentity(detail)">
                  查看
                </button>
              </strong>
            </div>
            <div class="detail-field">
              <span>最近操作</span>
              <strong>{{ reviewHistory.length ? actionText(reviewHistory[0].actionType) : '提交资料' }}</strong>
            </div>
          </section>

          <section class="reject-box">
            <label>
              <span>驳回原因</span>
              <textarea v-model.trim="rejectReason" placeholder="选择驳回时填写原因，可使用常用原因快捷标签。" />
            </label>
            <div class="reason-tags">
              <button v-for="reason in commonRejectReasons" :key="reason" type="button" @click="rejectReason = reason">
                {{ reason }}
              </button>
            </div>
          </section>

          <footer class="dialog-actions">
            <button class="ghost-btn compact" type="button" @click="detailVisible = false">取消</button>
            <button class="danger-btn" type="button" :disabled="detail.verifyStatus !== 'PENDING'" @click="reject(detail, rejectReason)">
              驳回申请
            </button>
            <button class="dark-btn" type="button" :disabled="detail.verifyStatus !== 'PENDING'" @click="approve(detail)">
              通过审核
            </button>
          </footer>
        </template>
      </div>
    </el-dialog>
  </section>
</template>

<style scoped>
.review-page {
  position: relative;
  min-height: calc(100vh - 128px);
  overflow: hidden;
}

.review-ambient {
  position: absolute;
  pointer-events: none;
  filter: blur(.1px);
  opacity: .8;
}

.review-ambient-a {
  right: 8%;
  top: -140px;
  width: 320px;
  height: 320px;
  border-radius: 999px;
  background: rgba(189, 235, 226, .26);
}

.review-ambient-b {
  left: 16%;
  bottom: 0;
  width: 500px;
  height: 170px;
  border-radius: 170px;
  background: rgba(221, 232, 239, .42);
}

.review-head,
.metric-grid,
.filter-card,
.batch-card,
.queue-card {
  position: relative;
  z-index: 1;
}

.review-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 20px;
}

.review-head h2 {
  margin: 0;
  color: #18232b;
  font-family: var(--oa-font-serif);
  font-size: 25px;
  font-weight: 700;
  letter-spacing: 0;
  line-height: 1.15;
}

.review-head p {
  margin: 6px 0 0;
  color: #71808a;
  font-size: 13px;
}

.metric-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 18px;
  margin-bottom: 20px;
}

.metric-card {
  position: relative;
  min-height: 82px;
  border: 1px solid #e2e8eb;
  border-radius: 18px;
  background: rgba(255, 255, 255, .86);
  box-shadow: 0 12px 28px rgba(20, 28, 36, .055), inset 0 1px 0 rgba(255, 255, 255, .55);
  padding: 16px 18px;
}

.metric-card span {
  display: block;
  color: #697780;
  font-size: 12.5px;
  line-height: 18px;
}

.metric-card strong {
  display: inline-block;
  margin-top: 2px;
  color: #18232b;
  font-family: var(--oa-font-number);
  font-size: 31px;
  font-weight: 800;
  letter-spacing: 0;
  line-height: 1.15;
}

.metric-card em {
  position: absolute;
  right: 18px;
  top: 17px;
  min-width: 62px;
  height: 28px;
  border-radius: 999px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
  font-style: normal;
  font-weight: 650;
}

.tone-orange strong { color: #d26a1b; }
.tone-teal strong { color: #1c8a7a; }
.tone-blue strong { color: #335f9c; }
.tone-orange em { color: #b96312; background: #fff3e2; }
.tone-teal em { color: #167c6a; background: #e6f5f1; }
.tone-blue em { color: #2f67c8; background: #eaf2ff; }
.tone-slate em { color: #5b656c; background: #eef1f2; }

.filter-card,
.batch-card,
.queue-card {
  border: 1px solid #e2e8eb;
  border-radius: 18px;
  background: rgba(255, 255, 255, .88);
  box-shadow: 0 12px 28px rgba(20, 28, 36, .055), inset 0 1px 0 rgba(255, 255, 255, .55);
}

.filter-card {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  gap: 12px;
  align-items: center;
  padding: 12px 14px;
  margin-bottom: 18px;
}

.filter-main {
  display: grid;
  grid-template-columns: 1.35fr .95fr .72fr .9fr .9fr;
  gap: 10px;
  min-width: 0;
}

.filter-input {
  height: 36px;
  border: 1px solid #dfe7ea;
  border-radius: 9px;
  background: #f5f8f9;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 0 14px;
  color: #7a878f;
}

.filter-input input {
  width: 100%;
  min-width: 0;
  border: 0;
  outline: 0;
  background: transparent;
  color: #25313a;
  font-size: 13px;
}

.filter-input input::placeholder {
  color: #7a878f;
}

.filter-actions,
.batch-actions,
.dialog-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 10px;
}

.dark-btn,
.ghost-btn,
.danger-btn,
.subtle-action,
.dark-action,
.danger-action {
  border: 0;
  cursor: pointer;
  transition: transform .16s ease, box-shadow .16s ease, opacity .16s ease;
}

.dark-btn,
.ghost-btn,
.danger-btn {
  height: 36px;
  border-radius: 10px;
  padding: 0 18px;
  font-size: 13.5px;
  font-weight: 650;
}

.dark-btn {
  color: #fff;
  background: #15232d;
}

.ghost-btn {
  border: 1px solid #dce4e7;
  color: #24313a;
  background: #f2f5f6;
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.ghost-btn.compact {
  padding: 0 15px;
}

.danger-btn {
  border: 1px solid #efd7d7;
  color: #b94343;
  background: #fff0f0;
}

button:disabled {
  cursor: not-allowed;
  opacity: .46;
}

.dark-btn:not(:disabled):hover,
.ghost-btn:not(:disabled):hover,
.danger-btn:not(:disabled):hover,
.subtle-action:not(:disabled):hover,
.dark-action:not(:disabled):hover,
.danger-action:not(:disabled):hover {
  transform: translateY(-1px);
}

.batch-card {
  min-height: 48px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 8px 20px 8px 16px;
  margin-bottom: 20px;
}

.batch-left {
  display: flex;
  align-items: center;
  gap: 13px;
  min-width: 0;
}

.batch-left strong {
  color: #24313a;
  font-size: 14px;
}

.batch-left span {
  color: #75838c;
  font-size: 12.5px;
}

.check-box {
  width: 18px;
  height: 18px;
  border: 1px solid #cbd7dc;
  border-radius: 5px;
  background: #fff;
  color: #fff;
  display: grid;
  place-items: center;
  padding: 0;
}

.check-box.checked {
  border-color: #15232d;
  background: #15232d;
}

.queue-card {
  padding: 12px 14px 16px;
}

.review-table {
  width: 100%;
  border-radius: 14px;
  overflow: hidden;
}

.review-table :deep(.el-table__inner-wrapper::before) {
  display: none;
}

.review-table :deep(.el-table__header-wrapper th.el-table__cell) {
  height: 42px;
  background: #f4f7f8;
  border-bottom: 0;
  color: #697780;
  font-size: 12.5px;
  font-weight: 700;
}

.review-table :deep(.el-table__body-wrapper td.el-table__cell) {
  height: 54px;
  border-bottom-color: #e8eef0;
  color: #61707a;
  font-size: 13.5px;
}

.review-table :deep(.el-table__row.is-selected-row td.el-table__cell) {
  background: #ecf7f4;
  box-shadow: inset 0 1px 0 #cfece5, inset 0 -1px 0 #cfece5;
}

.review-table :deep(.el-table__row:hover td.el-table__cell) {
  background: #f3faf8;
}

.person-name {
  color: #1f2b33;
  font-weight: 700;
}

.wait-text {
  color: #61707a;
  font-weight: 650;
}

.wait-text.urgent {
  color: #b96312;
}

.mini-pill {
  min-width: 54px;
  height: 28px;
  border-radius: 999px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 0 12px;
  font-size: 13px;
  font-weight: 700;
  white-space: nowrap;
}

.mini-pill.is-success { color: #167c6a; background: #e6f5f1; }
.mini-pill.is-warning { color: #b96312; background: #fff3e2; }
.mini-pill.is-danger { color: #b94343; background: #fcedee; }
.mini-pill.is-muted { color: #5b656c; background: #eef1f2; }

.row-actions {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 7px;
  min-width: 172px;
}

.subtle-action,
.dark-action,
.danger-action {
  height: 28px;
  min-width: 50px;
  border-radius: 10px;
  padding: 0 13px;
  font-size: 13px;
  font-weight: 700;
  line-height: 28px;
  white-space: nowrap;
  overflow: visible;
  text-align: center;
}

.subtle-action {
  border: 1px solid #dce4e7;
  color: #24313a;
  background: #f2f5f6;
}

.dark-action {
  color: #fff;
  background: #15232d;
}

.danger-action {
  border: 1px solid #efd7d7;
  color: #b94343;
  background: #fff0f0;
}

.queue-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 18px;
  min-height: 54px;
  padding: 18px 10px 2px;
  color: #7a878f;
  font-size: 12.5px;
}

.queue-footer :deep(.el-pagination) {
  --el-pagination-button-width: 34px;
  --el-pagination-button-height: 30px;
  --el-pagination-border-radius: 8px;
  gap: 6px;
}

.queue-footer :deep(.el-pagination.is-background .el-pager li.is-active) {
  background: #15232d;
}

.review-dialog :deep(.el-dialog) {
  border-radius: 22px;
}

.review-dialog :deep(.el-dialog__header) {
  display: none;
}

.review-dialog :deep(.el-dialog__body) {
  padding: 0;
}

.detail-modal {
  position: relative;
  min-height: 676px;
  padding: 28px 32px 24px;
  color: #17222a;
}

.dialog-close {
  position: absolute;
  right: 28px;
  top: 30px;
  width: 28px;
  height: 28px;
  border: 1px solid #dce5e8;
  border-radius: 999px;
  background: #f2f5f6;
  color: #66737c;
  cursor: pointer;
}

.dialog-head {
  border-bottom: 1px solid #e2e9ec;
  padding-bottom: 16px;
  margin-bottom: 24px;
}

.dialog-head h3 {
  margin: 0;
  font-size: 22px;
  font-weight: 800;
}

.dialog-head p {
  margin: 6px 0 0;
  color: #6e7b84;
  font-size: 13px;
}

.person-panel {
  min-height: 94px;
  border: 1px solid #dce7ea;
  border-radius: 16px;
  background: #f7fafa;
  display: grid;
  grid-template-columns: 48px minmax(0, 1fr) auto;
  align-items: center;
  gap: 20px;
  padding: 18px 22px;
  margin-bottom: 26px;
}

.person-icon {
  width: 48px;
  height: 48px;
  border: 1px solid #cfece5;
  border-radius: 14px;
  background: #e8f6f2;
  color: #1c8a7a;
  display: grid;
  place-items: center;
  font-size: 23px;
}

.person-panel strong,
.person-panel span {
  display: block;
}

.person-panel strong {
  color: #17222a;
  font-size: 21px;
  font-weight: 800;
}

.person-panel span {
  margin-top: 4px;
  color: #63727b;
  font-size: 13.5px;
}

.detail-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px 32px;
}

.detail-field {
  min-height: 40px;
  border: 1px solid #e2e9ec;
  border-radius: 10px;
  background: #f7fafa;
  padding: 6px 14px;
}

.detail-field span,
.detail-field strong {
  display: block;
}

.detail-field span {
  color: #8a969e;
  font-size: 11.5px;
}

.detail-field strong {
  margin-top: 2px;
  color: #26323a;
  font-size: 13.5px;
  font-weight: 700;
}

.inline-link {
  margin-left: 8px;
  border: 0;
  background: transparent;
  color: #1c8a7a;
  cursor: pointer;
  font-size: 12px;
  font-weight: 700;
}

.reject-box {
  min-height: 76px;
  border: 1px solid #dce7ea;
  border-radius: 14px;
  background: #fff;
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  gap: 16px;
  align-items: center;
  margin-top: 24px;
  padding: 12px 16px;
}

.reject-box label span {
  display: block;
  color: #53616a;
  font-size: 13.5px;
  font-weight: 700;
  margin-bottom: 4px;
}

.reject-box textarea {
  width: 100%;
  height: 36px;
  border: 0;
  outline: 0;
  resize: none;
  color: #26323a;
  background: transparent;
  font-size: 12.5px;
}

.reason-tags {
  display: flex;
  gap: 10px;
}

.reason-tags button {
  height: 28px;
  border: 0;
  border-radius: 999px;
  background: #eef1f2;
  color: #5b656c;
  cursor: pointer;
  padding: 0 14px;
  font-size: 12.5px;
  font-weight: 700;
}

.dialog-actions {
  margin-top: 28px;
}

@media (max-width: 1280px) {
  .metric-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .filter-card {
    grid-template-columns: 1fr;
  }

  .filter-main {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
