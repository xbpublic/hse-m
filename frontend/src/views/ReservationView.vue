<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '../api/http'
import { useAuthStore } from '../stores/auth'
import { Calendar, CircleCheck, Clock, Warning } from '@element-plus/icons-vue'
import { downloadResponseFile } from '../utils/download'

const loading = ref(false)
const list = ref([])
const venues = ref([])
const selectedRows = ref([])
const reservationTableRef = ref(null)
const reservationScrollRef = ref(null)
const reservationScrollInnerWidth = ref(0)
const page = reactive({ current: 1, size: 10, total: 0 })
const calendarMonth = ref(new Date().toISOString().slice(0, 7))
const calendarRows = ref([])
const query = reactive({
  keyword: '',
  status: '',
  venueId: null,
  phone: '',
  activityName: '',
  reservationDate: '',
  submitDateStart: '',
  submitDateEnd: '',
  startTimeFrom: '',
  startTimeTo: ''
})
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

let tableScrollBodyEl = null
let syncFromTable = false
let syncFromBottom = false

const loadVenues = async () => {
  const res = await http.get('/venues', { params: { page: 1, size: 200 } })
  venues.value = res.data.records
}

const load = async () => {
  loading.value = true
  selectedRows.value = []
  try {
    const res = await http.get('/reservations', { params: { ...query, page: page.current, size: page.size } })
    list.value = res.data.records
    page.total = res.data.total
    await nextTick()
    setupReservationBottomScrollbar()
  } finally {
    loading.value = false
  }
}

const loadCalendar = async () => {
  const res = await http.get('/reservations/calendar', { params: { month: calendarMonth.value, venueId: query.venueId } })
  calendarRows.value = res.data
}

const reject = async (row) => {
  const { value } = await ElMessageBox.prompt('请输入驳回原因', '驳回申请', { inputPlaceholder: '原因' })
  await http.patch(`/reservations/${row.id}/reject`, { reason: value })
  ElMessage.success('已驳回')
  await load()
}

const batchReject = async () => {
  const { value } = await ElMessageBox.prompt('请输入批量驳回原因', '批量驳回', { inputValue: '不符合活动安排条件' })
  const res = await http.post('/reservations/batch-reject', { ids: selectedRows.value.map((item) => item.id), reason: value })
  ElMessage.success(`批量驳回完成：成功 ${res.data.successCount} 条，跳过 ${res.data.skippedCount} 条`)
  await load()
}

const exportRows = async () => {
  const response = await http.get('/reservations/export', { params: query, responseType: 'blob' })
  downloadResponseFile(response, 'reservations.csv')
}

const resetQuery = async () => {
  Object.assign(query, {
    keyword: '',
    status: '',
    venueId: null,
    phone: '',
    activityName: '',
    reservationDate: '',
    submitDateStart: '',
    submitDateEnd: '',
    startTimeFrom: '',
    startTimeTo: ''
  })
  page.current = 1
  await load()
  await loadCalendar()
}

const handleSelectionChange = (rows) => {
  selectedRows.value = rows
}

const onReservationTableScroll = () => {
  if (!reservationScrollRef.value || !tableScrollBodyEl || syncFromBottom) return
  syncFromTable = true
  reservationScrollRef.value.scrollLeft = tableScrollBodyEl.scrollLeft
  syncFromTable = false
}

const onReservationBottomScroll = () => {
  if (!reservationScrollRef.value || !tableScrollBodyEl || syncFromTable) return
  syncFromBottom = true
  tableScrollBodyEl.scrollLeft = reservationScrollRef.value.scrollLeft
  syncFromBottom = false
}

const setupReservationBottomScrollbar = () => {
  const tableEl = reservationTableRef.value?.$el
  if (!tableEl) return

  const nextBodyEl =
    tableEl.querySelector('.el-table__body-wrapper .el-scrollbar__wrap') ||
    tableEl.querySelector('.el-table__body-wrapper') ||
    tableEl.querySelector('.el-scrollbar__wrap')

  if (!nextBodyEl) return

  if (tableScrollBodyEl && tableScrollBodyEl !== nextBodyEl) {
    tableScrollBodyEl.removeEventListener('scroll', onReservationTableScroll)
  }
  tableScrollBodyEl = nextBodyEl
  tableScrollBodyEl.removeEventListener('scroll', onReservationTableScroll)
  tableScrollBodyEl.addEventListener('scroll', onReservationTableScroll, { passive: true })

  const bodyTable = tableEl.querySelector('.el-table__body')
  const headerTable = tableEl.querySelector('.el-table__header')
  const widthCandidates = [
    bodyTable?.scrollWidth || 0,
    headerTable?.scrollWidth || 0,
    tableScrollBodyEl.scrollWidth || 0,
    tableEl.scrollWidth || 0
  ]
  reservationScrollInnerWidth.value = Math.max(...widthCandidates, tableScrollBodyEl.clientWidth)
  if (reservationScrollRef.value) {
    reservationScrollRef.value.scrollLeft = tableScrollBodyEl.scrollLeft
  }
}

onMounted(async () => {
  await loadVenues()
  await load()
  await loadCalendar()
  await nextTick()
  setupReservationBottomScrollbar()
  requestAnimationFrame(setupReservationBottomScrollbar)
  window.addEventListener('resize', setupReservationBottomScrollbar)
})

onBeforeUnmount(() => {
  if (tableScrollBodyEl) {
    tableScrollBodyEl.removeEventListener('scroll', onReservationTableScroll)
  }
  window.removeEventListener('resize', setupReservationBottomScrollbar)
})
</script>

<template>
  <div>
    <div class="oa-toolbar">
      <div>
        <h3 class="oa-title">场地预约审核</h3>
        <p class="oa-subtitle">系统按名额自动通过预约；后台仅保留人工驳回与查询追踪能力</p>
      </div>
      <el-tag type="warning" effect="plain">待审核 {{ pendingCount }} 条</el-tag>
    </div>

    <div class="oa-summary-grid">
      <div class="oa-summary-card">
        <div class="oa-summary-label"><el-icon><Calendar /></el-icon>本页预约量</div>
        <div class="oa-summary-value">{{ list.length }}</div>
        <div class="oa-summary-hint">当前筛选结果中的预约申请</div>
      </div>
      <div class="oa-summary-card">
        <div class="oa-summary-label"><el-icon><Clock /></el-icon>待审核</div>
        <div class="oa-summary-value">{{ pendingCount }}</div>
        <div class="oa-summary-hint">建议优先审核临近开始时间的活动</div>
      </div>
      <div class="oa-summary-card">
        <div class="oa-summary-label"><el-icon><CircleCheck /></el-icon>已通过</div>
        <div class="oa-summary-value">{{ approvedCount }}</div>
        <div class="oa-summary-hint">已进入正式活动名单</div>
      </div>
      <div class="oa-summary-card">
        <div class="oa-summary-label"><el-icon><Warning /></el-icon>已驳回</div>
        <div class="oa-summary-value">{{ rejectedCount }}</div>
        <div class="oa-summary-hint">可按驳回原因回访用户补正</div>
      </div>
    </div>

    <div class="oa-panel reservation-review-panel">
      <div class="reservation-filters">
        <el-input v-model="query.keyword" placeholder="综合搜索：姓名/手机号/活动/场地" clearable @keyup.enter="load" />
        <el-input v-model="query.activityName" placeholder="活动名称" clearable @keyup.enter="load" />
        <el-input v-model="query.phone" placeholder="预约人手机号" clearable @keyup.enter="load" />
        <el-select v-model="query.venueId" placeholder="活动场地" clearable>
          <el-option v-for="item in venues" :key="item.id" :label="item.name" :value="item.id" />
        </el-select>
        <el-select v-model="query.status" placeholder="审核状态" clearable>
          <el-option label="待审核" value="PENDING" />
          <el-option label="已通过" value="APPROVED" />
          <el-option label="已驳回" value="REJECTED" />
        </el-select>
        <el-date-picker v-model="query.reservationDate" type="date" value-format="YYYY-MM-DD" placeholder="活动日期" />
        <el-date-picker v-model="query.submitDateStart" type="date" value-format="YYYY-MM-DD" placeholder="提交开始日期" />
        <el-date-picker v-model="query.submitDateEnd" type="date" value-format="YYYY-MM-DD" placeholder="提交结束日期" />
        <el-time-picker v-model="query.startTimeFrom" value-format="HH:mm:ss" placeholder="活动开始时间 >=" />
        <el-time-picker v-model="query.startTimeTo" value-format="HH:mm:ss" placeholder="活动开始时间 <=" />
      </div>

      <div class="oa-toolbar reservation-actions">
        <div class="filter-hint">支持姓名、手机号、活动、场地、状态、活动日期、提交日期、开始时段自由组合查询</div>
        <div class="action-group">
          <el-button plain @click="load">查询</el-button>
          <el-button plain @click="resetQuery">重置</el-button>
          <el-button v-if="authStore.canAudit" type="danger" plain :disabled="!hasSelection" @click="batchReject">批量驳回</el-button>
          <el-button plain @click="exportRows">导出CSV</el-button>
        </div>
      </div>

      <div class="reservation-table-wrap">
      <el-table ref="reservationTableRef" class="oa-table-animated reservation-table" :data="list" v-loading="loading" border table-layout="fixed" @selection-change="handleSelectionChange">
        <template #empty>
          <el-empty class="oa-empty" description="暂无预约申请" />
        </template>
        <el-table-column type="selection" width="52" :selectable="(row) => row.status !== 'REJECTED'" fixed="left" />
        <el-table-column prop="userName" label="预约人" width="120" />
        <el-table-column prop="userPhone" label="手机号" width="140" />
        <el-table-column prop="activityName" label="活动名称" width="180" show-overflow-tooltip />
        <el-table-column prop="venueName" label="活动场地" width="150" />
        <el-table-column prop="venueLocation" label="活动地点" width="170" show-overflow-tooltip />
        <el-table-column label="已通过/容量" width="120">
          <template #default="{ row }">
            <span>{{ row.approvedParticipants }}/{{ row.venueCapacity }}</span>
          </template>
        </el-table-column>
        <el-table-column label="本场次总申请" width="110">
          <template #default="{ row }">
            <span>{{ (row.approvedParticipants || 0) + (row.pendingParticipants || 0) }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="approvedParticipants" label="已通过人数" width="100" />
        <el-table-column prop="pendingParticipants" label="待审核人数" width="100" />
        <el-table-column prop="approvableCapacity" label="剩余名额" width="100" />
        <el-table-column prop="participants" label="本次预约人数" width="110" />
        <el-table-column prop="startTime" label="开始时间" width="170" />
        <el-table-column prop="endTime" label="结束时间" width="170" />
        <el-table-column prop="submitTime" label="提交时间" width="170" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag :type="row.status === 'APPROVED' ? 'success' : row.status === 'REJECTED' ? 'danger' : 'warning'">{{ statusText[row.status] || row.status }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="rejectReason" label="驳回原因" width="200" show-overflow-tooltip />
        <el-table-column label="操作" width="160" fixed="right">
          <template #default="{ row }">
            <el-button v-if="authStore.canAudit" type="danger" link @click="reject(row)" :disabled="row.status === 'REJECTED'">驳回</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div ref="reservationScrollRef" class="reservation-bottom-scroll" @scroll="onReservationBottomScroll">
        <div class="reservation-bottom-scroll-inner" :style="{ width: `${reservationScrollInnerWidth}px` }"></div>
      </div>
      </div>

      <el-pagination v-model:current-page="page.current" v-model:page-size="page.size" :total="page.total" layout="prev, pager, next, total" @current-change="load" />
    </div>

    <div class="oa-panel" style="margin-top: 16px">
      <div class="oa-toolbar">
        <h3 class="oa-title">月度预约日历视图</h3>
        <el-date-picker v-model="calendarMonth" type="month" value-format="YYYY-MM" placeholder="选择月份" @change="loadCalendar" />
      </div>
      <el-table class="oa-table-animated" :data="calendarRows" border max-height="320" table-layout="auto">
        <template #empty>
          <el-empty class="oa-empty" description="该月份暂无排班数据" />
        </template>
        <el-table-column prop="activityName" label="活动" min-width="150" />
        <el-table-column prop="venueName" label="场地" min-width="140" />
        <el-table-column prop="startTime" label="开始时间" width="170" />
        <el-table-column prop="endTime" label="结束时间" width="170" />
        <el-table-column prop="reservedParticipants" label="已预约人数" width="110" />
        <el-table-column prop="approvedParticipants" label="已通过人数" width="110" />
        <el-table-column label="状态" width="120">
          <template #default="{ row }">
            <el-tag :type="row.status === 'APPROVED' ? 'success' : row.status === 'REJECTED' ? 'danger' : 'warning'">{{ statusText[row.status] || row.status }}</el-tag>
          </template>
        </el-table-column>
      </el-table>
    </div>
  </div>
</template>

<style scoped>
.reservation-filters {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 14px;
}

.reservation-actions {
  align-items: center;
}

.filter-hint {
  color: #6a8b81;
  font-size: 13px;
}

.action-group {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
}

.reservation-table-wrap {
  width: 100%;
  max-width: 100%;
  overflow: hidden;
  margin-bottom: 10px;
}

.reservation-review-panel {
  width: 100%;
  max-width: 100%;
  overflow-x: hidden;
}

.reservation-table {
  width: 100%;
}

.reservation-table :deep(.el-table__fixed-right) {
  right: 0 !important;
}

.reservation-bottom-scroll {
  width: 100%;
  overflow-x: auto;
  overflow-y: hidden;
  height: 14px;
  margin-top: 6px;
}

.reservation-bottom-scroll-inner {
  height: 1px;
}

.reservation-filters > * {
  min-width: 0;
}

.reservation-filters :deep(.el-date-editor.el-input),
.reservation-filters :deep(.el-date-editor.el-input__wrapper),
.reservation-filters :deep(.el-select),
.reservation-filters :deep(.el-input) {
  width: 100%;
}

@media (max-width: 1400px) {
  .reservation-filters {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
}

@media (max-width: 960px) {
  .reservation-filters {
    grid-template-columns: 1fr;
  }

  .reservation-actions {
    flex-direction: column;
    align-items: flex-start;
  }
}
</style>
