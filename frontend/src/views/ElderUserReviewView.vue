<script setup>
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowDown, ArrowUp, CircleCheck, Clock, Document, Refresh, Ticket, View, Warning } from '@element-plus/icons-vue'
import QRCode from 'qrcode'
import http from '../api/http'
import { downloadResponseFile } from '../utils/download'

const FILTER_STORAGE_KEY = 'elder-user-review-filters'
const DEFAULT_QUERY = {
  keyword: '',
  verifyStatus: 'PENDING',
  accountStatus: '',
  gender: '',
  formerUnit: '',
  rankLevel: '',
  reviewedBy: '',
  submittedStart: '',
  submittedEnd: ''
}

const readStoredFilters = () => {
  try {
    const raw = window.localStorage.getItem(FILTER_STORAGE_KEY)
    if (!raw) return { ...DEFAULT_QUERY }
    return { ...DEFAULT_QUERY, ...JSON.parse(raw) }
  } catch {
    return { ...DEFAULT_QUERY }
  }
}

const persistFilters = (payload) => {
  window.localStorage.setItem(FILTER_STORAGE_KEY, JSON.stringify(payload))
}

const loading = ref(false)
const list = ref([])
const selectedRows = ref([])
const tableRef = ref(null)
const detailLoading = ref(false)
const detailVisible = ref(false)
const detail = ref(null)
const revealedMobiles = reactive({})
const revealedIdentity = reactive({})
const reviewHistory = ref([])
const identityCodeVisible = ref(false)
const identityCodeLoading = ref(false)
const identityQrUrl = ref('')
const identityPreview = reactive({
  userId: null,
  userName: '',
  userMobileMasked: '',
  codeType: '',
  sceneCode: '',
  ticketNo: '',
  qrContent: '',
  expiresAt: '',
  refreshAfter: '',
  reused: false
})
const page = reactive({ current: 1, size: 10, total: 0 })
const query = reactive(readStoredFilters())
const filtersExpanded = ref(false)

const statusText = {
  PENDING: '待审核',
  APPROVED: '已通过',
  REJECTED: '已驳回',
  UNVERIFIED: '未提交'
}

const accountStatusText = {
  ENABLED: '启用',
  DISABLED: '禁用',
  BLACKLISTED: '黑名单'
}

const pendingCount = computed(() => list.value.filter((item) => item.verifyStatus === 'PENDING').length)
const approvedCount = computed(() => list.value.filter((item) => item.verifyStatus === 'APPROVED').length)
const rejectedCount = computed(() => list.value.filter((item) => item.verifyStatus === 'REJECTED').length)
const hasSelection = computed(() => selectedRows.value.length > 0)
const selectionSummary = computed(() => `已选 ${selectedRows.value.length} 条待审核数据`)

const load = async () => {
  loading.value = true
  try {
    persistFilters({ ...query })
    const res = await http.get('/admin/elder-users', { params: { ...query, page: page.current, size: page.size } })
    list.value = res.data.records
    page.total = res.data.total
    await nextTick()
    autoSelectPendingRows()
  } finally {
    loading.value = false
  }
}

const resetQuery = async () => {
  Object.assign(query, DEFAULT_QUERY)
  persistFilters({ ...DEFAULT_QUERY })
  page.current = 1
  await load()
}

const toggleFilters = () => {
  filtersExpanded.value = !filtersExpanded.value
}

const openDetail = async (row) => {
  detailLoading.value = true
  detailVisible.value = true
  try {
    const [detailRes, historyRes] = await Promise.all([
      http.get(`/admin/elder-users/${row.id}`),
      http.get(`/admin/elder-users/${row.id}/review-history`)
    ])
    detail.value = detailRes.data
    reviewHistory.value = historyRes.data
  } finally {
    detailLoading.value = false
  }
}

const resetIdentityPreview = () => {
  identityQrUrl.value = ''
  Object.assign(identityPreview, {
    userId: null,
    userName: '',
    userMobileMasked: '',
    codeType: '',
    sceneCode: '',
    ticketNo: '',
    qrContent: '',
    expiresAt: '',
    refreshAfter: '',
    reused: false
  })
}

const loadIdentityCode = async (row, source = 'dialog') => {
  identityCodeLoading.value = true
  try {
    const res = await http.get(`/admin/elder-users/${row.id}/identity-code`, { params: { source } })
    Object.assign(identityPreview, res.data || {})
    identityQrUrl.value = identityPreview.qrContent
      ? await QRCode.toDataURL(identityPreview.qrContent, {
          errorCorrectionLevel: 'M',
          margin: 1,
          width: 260,
          color: {
            dark: '#123b33',
            light: '#ffffff'
          }
        })
      : ''
  } catch (error) {
    resetIdentityPreview()
    ElMessage.error(error?.response?.data?.message || error?.message || '身份码加载失败')
  } finally {
    identityCodeLoading.value = false
  }
}

const openIdentityCode = async (row) => {
  identityCodeVisible.value = true
  resetIdentityPreview()
  await loadIdentityCode(row, 'review-dialog')
}

const refreshIdentityCode = async () => {
  if (!identityPreview.userId) return
  await loadIdentityCode({ id: identityPreview.userId }, 'review-dialog-refresh')
}

const copyIdentityContent = async () => {
  if (!identityPreview.qrContent) {
    ElMessage.warning('当前还没有可复制的身份码原文')
    return
  }
  try {
    await navigator.clipboard.writeText(identityPreview.qrContent)
    ElMessage.success('身份码原文已复制')
  } catch (error) {
    ElMessage.error(error?.message || '复制失败，请手动选中文本复制')
  }
}

const approve = async (row) => {
  const { value } = await ElMessageBox.prompt('可填写审核备注，留空也可直接通过', '审核通过', {
    inputValue: '基础资料完整'
  })
  await http.patch(`/admin/elder-users/${row.id}/approve`, { reason: value })
  ElMessage.success('审核已通过')
  if (detail.value?.id === row.id) {
    await openDetail(row)
  }
  await load()
}

const batchApprove = async () => {
  const { value } = await ElMessageBox.prompt('可填写批量审核备注，留空也可直接通过', '批量审核通过', {
    inputValue: '批量审核通过'
  })
  const res = await http.post('/admin/elder-users/batch-approve', { ids: selectedRows.value.map((item) => item.id), reason: value })
  ElMessage.success(`批量通过完成：成功 ${res.data.successCount} 条，跳过 ${res.data.skippedCount} 条`)
  await load()
}

const reject = async (row) => {
  const { value } = await ElMessageBox.prompt('请输入驳回原因', '驳回审核', {
    inputPlaceholder: '例如：原单位信息不完整',
    inputValidator: (val) => (val && val.trim() ? true : '驳回原因不能为空')
  })
  await http.patch(`/admin/elder-users/${row.id}/reject`, { reason: value })
  ElMessage.success('已驳回')
  if (detail.value?.id === row.id) {
    await openDetail(row)
  }
  await load()
}

const batchReject = async () => {
  const { value } = await ElMessageBox.prompt('请输入批量驳回原因', '批量驳回', {
    inputPlaceholder: '例如：资料信息不完整',
    inputValidator: (val) => (val && val.trim() ? true : '批量驳回原因不能为空')
  })
  const res = await http.post('/admin/elder-users/batch-reject', { ids: selectedRows.value.map((item) => item.id), reason: value })
  ElMessage.success(`批量驳回完成：成功 ${res.data.successCount} 条，跳过 ${res.data.skippedCount} 条`)
  await load()
}

const updateAccountStatus = async (row, status) => {
  await http.patch(`/admin/elder-users/${row.id}/status`, { accountStatus: status })
  ElMessage.success('账号状态已更新')
  if (detail.value?.id === row.id) {
    await openDetail(row)
  }
  await load()
}

const exportRows = async () => {
  const response = await http.get('/admin/elder-users/export', { params: query, responseType: 'blob' })
  downloadResponseFile(response, 'elder-users-review.csv')
}

const revealMobile = async (id, source) => {
  try {
    const res = await http.get(`/admin/elder-users/${id}/mobile`, { params: { source } })
    revealedMobiles[id] = res.data.mobile
    ElMessage.success('已显示完整手机号')
  } catch (error) {
    ElMessage.error(error?.response?.data?.message || error?.message || '无权限查看完整手机号')
  }
}

const revealIdentityInfo = async (id, source) => {
  try {
    const res = await http.get(`/admin/elder-users/${id}/identity-info`, { params: { source } })
    revealedIdentity[id] = res.data
    ElMessage.success('已显示身份证信息')
  } catch (error) {
    ElMessage.error(error?.response?.data?.message || error?.message || '无权限查看身份证信息')
  }
}

const handleSelectionChange = (rows) => {
  selectedRows.value = rows
}

const selectableRow = (row) => row.verifyStatus === 'PENDING'

const autoSelectPendingRows = () => {
  selectedRows.value = []
  if (!tableRef.value) return
  tableRef.value.clearSelection()
  list.value.forEach((row) => {
    if (selectableRow(row)) {
      tableRef.value.toggleRowSelection(row, true)
    }
  })
}

const tagType = (status) => ({
  PENDING: 'warning',
  APPROVED: 'success',
  REJECTED: 'danger',
  UNVERIFIED: 'info',
  ENABLED: 'success',
  DISABLED: 'danger',
  BLACKLISTED: 'danger'
}[status] || 'info')

const formatTime = (value) => {
  if (!value) return '--'
  return value.replace('T', ' ').slice(0, 16)
}

const canPrepareIdentityCode = (row) => row.verifyStatus === 'APPROVED' && row.accountStatus === 'ENABLED'

const actionText = (value) => ({
  SUBMIT: '提交审核',
  APPROVE: '审核通过',
  REJECT: '审核驳回',
  RESUBMIT: '重新提交',
  STATUS_CHANGE: '状态变更'
}[value] || value)

const displayMobile = (row) => revealedMobiles[row.id] || row.mobile || '--'

const displayDetailMobile = computed(() => {
  if (!detail.value) return '--'
  return revealedMobiles[detail.value.id] || detail.value.mobile || '--'
})

const displayDetailIdCardNo = computed(() => {
  if (!detail.value) return '--'
  return revealedIdentity[detail.value.id]?.idCardNo || detail.value.idCardNo || '--'
})

const displayDetailIdCardFrontUrl = computed(() => {
  if (!detail.value) return '--'
  const revealed = revealedIdentity[detail.value.id]?.idCardFrontUrl
  if (revealed) return revealed
  return formatReservedIdentityStatus(detail.value.idCardFrontUrl)
})

const displayDetailIdCardBackUrl = computed(() => {
  if (!detail.value) return '--'
  const revealed = revealedIdentity[detail.value.id]?.idCardBackUrl
  if (revealed) return revealed
  return formatReservedIdentityStatus(detail.value.idCardBackUrl)
})

const formatReservedIdentityStatus = (value) => {
  if (!value) return '未预留'
  if (value === '已上传，点击查看') return '已预留，需受控查看'
  return '已预留，需受控查看'
}

onMounted(load)
</script>

<template>
  <div>
    <div class="oa-toolbar">
      <div>
        <h3 class="oa-title">老干部审核</h3>
        <p class="oa-subtitle">围绕姓名、手机号、性别、原单位、职级进行轻量审核，敏感字段当前仅作预留</p>
      </div>
      <el-tag type="warning" effect="plain">待审核 {{ pendingCount }} 人</el-tag>
    </div>

    <div class="oa-summary-grid">
      <div class="oa-summary-card">
        <div class="oa-summary-label"><el-icon><Document /></el-icon>本页用户</div>
        <div class="oa-summary-value">{{ list.length }}</div>
        <div class="oa-summary-hint">当前筛选结果中的老干部账号</div>
      </div>
      <div class="oa-summary-card">
        <div class="oa-summary-label"><el-icon><Clock /></el-icon>待审核</div>
        <div class="oa-summary-value">{{ pendingCount }}</div>
        <div class="oa-summary-hint">建议优先处理待审核注册申请</div>
      </div>
      <div class="oa-summary-card">
        <div class="oa-summary-label"><el-icon><CircleCheck /></el-icon>已通过</div>
        <div class="oa-summary-value">{{ approvedCount }}</div>
        <div class="oa-summary-hint">已开放预约与办证能力</div>
      </div>
      <div class="oa-summary-card">
        <div class="oa-summary-label"><el-icon><Warning /></el-icon>已驳回</div>
        <div class="oa-summary-value">{{ rejectedCount }}</div>
        <div class="oa-summary-hint">可根据驳回原因指导用户补正</div>
      </div>
    </div>

    <div class="oa-panel elder-review-panel">
      <div class="filter-header">
        <div>
          <div class="filter-title">筛选条件</div>
          <div class="filter-hint">默认记住上次筛选条件，便于连续审核</div>
        </div>
        <el-button text type="primary" @click="toggleFilters">
          {{ filtersExpanded ? '收起筛选' : '展开筛选' }}
          <el-icon><component :is="filtersExpanded ? ArrowUp : ArrowDown" /></el-icon>
        </el-button>
      </div>
      <div v-show="filtersExpanded" class="elder-filters">
        <el-input v-model="query.keyword" placeholder="综合搜索：姓名/手机号/原单位/职级" clearable @keyup.enter="load" />
        <el-select v-model="query.verifyStatus" placeholder="审核状态" clearable>
          <el-option label="待审核" value="PENDING" />
          <el-option label="已通过" value="APPROVED" />
          <el-option label="已驳回" value="REJECTED" />
          <el-option label="未提交" value="UNVERIFIED" />
        </el-select>
        <el-select v-model="query.accountStatus" placeholder="账号状态" clearable>
          <el-option label="启用" value="ENABLED" />
          <el-option label="禁用" value="DISABLED" />
          <el-option label="黑名单" value="BLACKLISTED" />
        </el-select>
        <el-select v-model="query.gender" placeholder="性别" clearable>
          <el-option label="男 / MALE" value="MALE" />
          <el-option label="女 / FEMALE" value="FEMALE" />
          <el-option label="男" value="男" />
          <el-option label="女" value="女" />
        </el-select>
        <el-input v-model="query.formerUnit" placeholder="原单位" clearable @keyup.enter="load" />
        <el-input v-model="query.rankLevel" placeholder="职级" clearable @keyup.enter="load" />
        <el-input v-model="query.reviewedBy" placeholder="审核人" clearable @keyup.enter="load" />
        <el-date-picker v-model="query.submittedStart" type="date" value-format="YYYY-MM-DD" placeholder="提交开始日期" />
        <el-date-picker v-model="query.submittedEnd" type="date" value-format="YYYY-MM-DD" placeholder="提交结束日期" />
      </div>
      <div class="oa-toolbar">
        <el-button type="primary" @click="load">查询</el-button>
        <el-button plain @click="resetQuery">重置</el-button>
        <el-button plain @click="autoSelectPendingRows">全选待审核</el-button>
        <el-button type="success" plain :disabled="!hasSelection" @click="batchApprove">批量通过</el-button>
        <el-button type="danger" plain :disabled="!hasSelection" @click="batchReject">批量驳回</el-button>
        <el-button plain @click="exportRows">导出CSV</el-button>
        <el-tag v-if="hasSelection" type="success" effect="plain">{{ selectionSummary }}</el-tag>
      </div>

      <el-table ref="tableRef" class="oa-table-animated" :data="list" v-loading="loading" border table-layout="auto" @selection-change="handleSelectionChange">
        <template #empty>
          <el-empty class="oa-empty" description="暂无老干部审核数据" />
        </template>
        <el-table-column type="selection" fixed="left" width="56" :selectable="selectableRow" />
        <el-table-column prop="realName" label="姓名" min-width="110" />
        <el-table-column label="手机号" min-width="170">
          <template #default="{ row }">
            <div class="masked-cell">
              <span>{{ displayMobile(row) }}</span>
              <el-tooltip content="点击查看完整手机号" placement="top">
                <el-icon class="reveal-icon" @click="revealMobile(row.id, 'list')"><View /></el-icon>
              </el-tooltip>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="gender" label="性别" width="90" />
        <el-table-column prop="formerUnit" label="原单位" min-width="180" show-overflow-tooltip />
        <el-table-column prop="rankLevel" label="职级" width="120" />
        <el-table-column label="审核状态" width="110">
          <template #default="{ row }">
            <el-tag :type="tagType(row.verifyStatus)">{{ statusText[row.verifyStatus] || row.verifyStatus }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="账号状态" width="110">
          <template #default="{ row }">
            <el-tag :type="tagType(row.accountStatus)">{{ accountStatusText[row.accountStatus] || row.accountStatus }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="提交时间" width="168">
          <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="审核时间" width="168">
          <template #default="{ row }">{{ formatTime(row.reviewedAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" fixed="right" width="320">
          <template #default="{ row }">
            <el-button type="primary" link @click="openDetail(row)">详情</el-button>
            <el-button type="warning" link :disabled="!canPrepareIdentityCode(row)" @click="openIdentityCode(row)">身份码</el-button>
            <el-button type="success" link :disabled="row.verifyStatus !== 'PENDING'" @click="approve(row)">通过</el-button>
            <el-button type="danger" link :disabled="row.verifyStatus !== 'PENDING'" @click="reject(row)">驳回</el-button>
            <el-dropdown @command="(command) => updateAccountStatus(row, command)">
              <span class="status-action">状态</span>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item command="ENABLED">设为启用</el-dropdown-item>
                  <el-dropdown-item command="DISABLED">设为禁用</el-dropdown-item>
                  <el-dropdown-item command="BLACKLISTED">设为黑名单</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination
        v-model:current-page="page.current"
        v-model:page-size="page.size"
        :total="page.total"
        layout="total, prev, pager, next"
        @current-change="load"
      />
    </div>

    <el-drawer v-model="detailVisible" title="老干部审核详情" size="520px">
      <div v-loading="detailLoading" class="detail-panel">
        <template v-if="detail">
          <div class="detail-grid">
            <div class="detail-item"><span>姓名</span><strong>{{ detail.realName || '--' }}</strong></div>
            <div class="detail-item"><span>手机号</span><strong class="masked-detail"><span>{{ displayDetailMobile }}</span><el-tooltip content="点击查看完整手机号" placement="top"><el-icon class="reveal-icon" @click="revealMobile(detail.id, 'detail')"><View /></el-icon></el-tooltip></strong></div>
            <div class="detail-item"><span>性别</span><strong>{{ detail.gender || '--' }}</strong></div>
            <div class="detail-item"><span>原单位</span><strong>{{ detail.formerUnit || '--' }}</strong></div>
            <div class="detail-item"><span>职级</span><strong>{{ detail.rankLevel || '--' }}</strong></div>
            <div class="detail-item"><span>账号状态</span><strong>{{ accountStatusText[detail.accountStatus] || detail.accountStatus || '--' }}</strong></div>
            <div class="detail-item"><span>审核状态</span><strong>{{ statusText[detail.verifyStatus] || detail.verifyStatus || '--' }}</strong></div>
            <div class="detail-item"><span>提交时间</span><strong>{{ formatTime(detail.createdAt) }}</strong></div>
            <div class="detail-item"><span>审核人</span><strong>{{ detail.reviewedBy || '--' }}</strong></div>
            <div class="detail-item"><span>审核时间</span><strong>{{ formatTime(detail.reviewedAt) }}</strong></div>
            <div class="detail-item detail-item-full"><span>审核意见</span><strong>{{ detail.reviewRemark || '--' }}</strong></div>
            <div class="detail-item detail-item-full"><span>身份证号（选填预留）</span><strong class="masked-detail"><span>{{ displayDetailIdCardNo }}</span><el-tooltip content="点击查看身份证信息" placement="top"><el-icon class="reveal-icon" @click="revealIdentityInfo(detail.id, 'detail-idcard')"><View /></el-icon></el-tooltip></strong></div>
            <div class="detail-item detail-item-full"><span>身份证正面（预留字段）</span><strong>{{ displayDetailIdCardFrontUrl }}</strong></div>
            <div class="detail-item detail-item-full"><span>身份证反面（预留字段）</span><strong>{{ displayDetailIdCardBackUrl }}</strong></div>
          </div>
          <div class="history-block">
            <div class="history-title">审核时间线</div>
            <el-timeline v-if="reviewHistory.length">
              <el-timeline-item v-for="item in reviewHistory" :key="item.id" :timestamp="formatTime(item.createdAt)" placement="top">
                <div class="history-card">
                  <strong>{{ actionText(item.actionType) }}</strong>
                  <p>处理人：{{ item.reviewedBy || '--' }}</p>
                  <p>状态：{{ item.fromVerifyStatus || '--' }} -> {{ item.toVerifyStatus || '--' }}</p>
                  <p>资料快照：{{ item.snapshotRealName || '--' }} / {{ item.snapshotFormerUnit || '--' }} / {{ item.snapshotRankLevel || '--' }}</p>
                  <p>备注：{{ item.reviewRemark || '--' }}</p>
                </div>
              </el-timeline-item>
            </el-timeline>
            <el-empty v-else description="暂无审核历史" />
          </div>
        </template>
      </div>
    </el-drawer>

    <el-dialog v-model="identityCodeVisible" title="老人身份码准备" width="720px">
      <div v-loading="identityCodeLoading" class="identity-dialog">
        <template v-if="identityPreview.ticketNo">
          <div class="identity-preview-grid">
            <div class="identity-qr-panel">
              <div class="identity-qr-box">
                <img v-if="identityQrUrl" :src="identityQrUrl" alt="老人身份码二维码" />
              </div>
              <div class="identity-actions">
                <el-button plain :icon="Refresh" @click="refreshIdentityCode">刷新身份码</el-button>
                <el-button type="primary" :icon="Ticket" @click="copyIdentityContent">复制原文</el-button>
              </div>
            </div>

            <div class="identity-meta-grid">
              <div class="detail-item"><span>老人姓名</span><strong>{{ identityPreview.userName || '--' }}</strong></div>
              <div class="detail-item"><span>手机号</span><strong>{{ identityPreview.userMobileMasked || '--' }}</strong></div>
              <div class="detail-item"><span>票号</span><strong>{{ identityPreview.ticketNo || '--' }}</strong></div>
              <div class="detail-item"><span>状态</span><strong>{{ identityPreview.reused ? '复用中' : '新生成' }}</strong></div>
              <div class="detail-item"><span>过期时间</span><strong>{{ formatTime(identityPreview.expiresAt) }}</strong></div>
              <div class="detail-item"><span>建议刷新时间</span><strong>{{ formatTime(identityPreview.refreshAfter) }}</strong></div>
              <div class="detail-item detail-item-full">
                <span>身份码原文</span>
                <strong class="identity-raw">{{ identityPreview.qrContent || '--' }}</strong>
              </div>
            </div>
          </div>

          <div class="identity-guide">
            <div class="history-title">验收怎么走</div>
            <p>1. 这里展示的就是可真实扫码的老人身份码，默认有效期 120 秒。</p>
            <p>2. 工作人员打开“身份码验收”页，用扫码枪或摄像头直接扫这张码。</p>
            <p>3. 如果超过建议刷新时间，先点“刷新身份码”，再继续验收，避免因为过期导致误判。</p>
          </div>
        </template>
        <el-empty v-else description="仅已通过审核且账号启用的老人可准备身份码" />
      </div>
    </el-dialog>
  </div>
</template>

<style scoped>
.elder-review-panel {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.filter-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.filter-title {
  color: #064e3b;
  font-size: 15px;
  font-weight: 600;
}

.filter-hint {
  color: #6a8b81;
  font-size: 12px;
  margin-top: 4px;
}

.elder-filters {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 180px), 1fr));
  gap: 12px;
  width: 100%;
}

.elder-filters :deep(.el-input),
.elder-filters :deep(.el-select),
.elder-filters :deep(.el-date-editor) {
  width: 100%;
  min-width: 0;
}

.status-action {
  color: #0f766e;
  cursor: pointer;
  font-size: 13px;
}

.masked-cell,
.masked-detail {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.reveal-icon {
  color: #6a8b81;
  cursor: pointer;
}

.detail-panel {
  min-height: 200px;
}

.detail-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.history-block {
  margin-top: 18px;
}

.identity-dialog {
  min-height: 260px;
}

.identity-preview-grid {
  display: grid;
  grid-template-columns: 300px 1fr;
  gap: 16px;
}

.identity-qr-panel {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.identity-qr-box {
  min-height: 292px;
  border: 1px solid #e1eee9;
  border-radius: 16px;
  background: #f7fcfa;
  display: grid;
  place-items: center;
  padding: 16px;
}

.identity-qr-box img {
  width: 260px;
  height: 260px;
  display: block;
  background: #ffffff;
  border-radius: 12px;
}

.identity-actions {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
}

.identity-meta-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.identity-raw {
  font-family: Consolas, "SFMono-Regular", "Courier New", monospace;
  word-break: break-all;
}

.identity-guide {
  margin-top: 18px;
  border: 1px solid #e1eee9;
  border-radius: 14px;
  background: #f7fcfa;
  padding: 14px 16px;
}

.identity-guide p {
  margin: 8px 0 0;
  color: #45665d;
  line-height: 1.6;
}

.history-title {
  margin-bottom: 12px;
  font-size: 15px;
  font-weight: 600;
  color: #064e3b;
}

.history-card {
  border: 1px solid #e1eee9;
  border-radius: 12px;
  background: #f7fcfa;
  padding: 12px;
}

.history-card strong {
  color: #064e3b;
}

.history-card p {
  margin: 6px 0 0;
  color: #45665d;
  line-height: 1.5;
}

.detail-item {
  border: 1px solid #e1eee9;
  border-radius: 12px;
  background: #f7fcfa;
  padding: 12px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.detail-item span {
  color: #6a8b81;
  font-size: 12px;
}

.detail-item strong {
  color: #064e3b;
  line-height: 1.5;
  word-break: break-word;
}

.detail-item-full {
  grid-column: 1 / -1;
}

@media (max-width: 768px) {
  .filter-header {
    flex-direction: column;
    align-items: flex-start;
  }

  .detail-grid,
  .identity-preview-grid,
  .identity-meta-grid {
    grid-template-columns: 1fr;
  }
}
</style>
