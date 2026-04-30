<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import http from '../api/http'

const loading = ref(false)
const templateLoading = ref(false)
const timetableLoading = ref(false)
const occurrenceLoading = ref(false)

const templates = ref([])
const venues = ref([])
const occurrencePage = ref({ records: [], total: 0, page: 1, size: 20 })
const timetable = ref({ weekStart: '', weekEnd: '', venues: [] })

const activeTab = ref('planner')
const templateDialogVisible = ref(false)
const conflictDialogVisible = ref(false)

const templateForm = reactive({
  id: null,
  templateCode: '',
  name: '',
  category: '',
  tags: '',
  description: '',
  notice: '',
  defaultCapacity: 30,
  defaultDurationMinutes: 120,
  allowWaiting: 0,
  allowUserTimeConflict: 0,
  bookingOpenMinutesBefore: 10080,
  bookingCloseMinutesBefore: 30,
  cancelDeadlineMinutesBefore: 60,
  status: 1
})

const plannerForm = reactive({
  mode: 'ONE_OFF',
  templateId: null,
  title: '',
  venueId: null,
  instructorName: '',
  organizerName: '',
  capacityTotal: null,
  allowWaiting: null,
  bookingOpenMinutesBefore: null,
  bookingCloseMinutesBefore: null,
  cancelDeadlineMinutesBefore: null,
  notice: '',
  remark: '',
  startTime: '',
  endTime: '',
  startDate: '',
  endDate: '',
  startClock: '09:00:00',
  endClock: '12:00:00',
  daysOfWeek: [1]
})

const timetableQuery = reactive({
  weekStart: currentWeekStart(),
  venueId: null,
  includeCancelled: false
})

const occurrenceQuery = reactive({
  keyword: '',
  status: '',
  venueId: null,
  templateId: null,
  page: 1,
  size: 20
})

const conflictResult = ref({ previewCount: 0, conflictCount: 0, previewItems: [], conflicts: [] })

const modeOptions = [
  { label: '单次活动', value: 'ONE_OFF' },
  { label: '长期课程', value: 'RECURRING' }
]

const weekdayOptions = [
  { label: '周一', value: 1 },
  { label: '周二', value: 2 },
  { label: '周三', value: 3 },
  { label: '周四', value: 4 },
  { label: '周五', value: 5 },
  { label: '周六', value: 6 },
  { label: '周日', value: 7 }
]

const templateActiveCount = computed(() => templates.value.filter((item) => item.status === 1).length)
const occurrenceCount = computed(() => occurrencePage.value.total || 0)
const fullCount = computed(() => occurrencePage.value.records.filter((item) => item.status === 'FULL').length)

const weekDates = computed(() => {
  const start = timetable.value.weekStart || timetableQuery.weekStart
  const base = start ? new Date(`${start}T00:00:00`) : new Date()
  const result = []
  for (let i = 0; i < 7; i += 1) {
    const current = new Date(base)
    current.setDate(base.getDate() + i)
    result.push({
      value: formatDate(current),
      label: `${['周一', '周二', '周三', '周四', '周五', '周六', '周日'][i]} ${String(current.getMonth() + 1).padStart(2, '0')}-${String(current.getDate()).padStart(2, '0')}`
    })
  }
  return result
})

const loadTemplates = async () => {
  templateLoading.value = true
  try {
    const res = await http.get('/admin/activity-templates')
    templates.value = res.data
  } finally {
    templateLoading.value = false
  }
}

const loadVenues = async () => {
  const res = await http.get('/venues', { params: { page: 1, size: 300 } })
  venues.value = res.data.records.filter((item) => item.status === 1)
}

const loadTimetable = async () => {
  timetableLoading.value = true
  try {
    const res = await http.get('/admin/activity-occurrences/timetable/week', { params: timetableQuery })
    timetable.value = res.data
  } finally {
    timetableLoading.value = false
  }
}

const loadOccurrences = async () => {
  occurrenceLoading.value = true
  try {
    const res = await http.get('/admin/activity-occurrences', { params: occurrenceQuery })
    occurrencePage.value = res.data
  } finally {
    occurrenceLoading.value = false
  }
}

const loadAll = async () => {
  loading.value = true
  try {
    await Promise.all([loadTemplates(), loadVenues(), loadTimetable(), loadOccurrences()])
  } finally {
    loading.value = false
  }
}

const openCreateTemplate = () => {
  Object.assign(templateForm, {
    id: null,
    templateCode: '',
    name: '',
    category: '',
    tags: '',
    description: '',
    notice: '',
    defaultCapacity: 30,
    defaultDurationMinutes: 120,
    allowWaiting: 0,
    allowUserTimeConflict: 0,
    bookingOpenMinutesBefore: 10080,
    bookingCloseMinutesBefore: 30,
    cancelDeadlineMinutesBefore: 60,
    status: 1
  })
  templateDialogVisible.value = true
}

const openEditTemplate = (row) => {
  Object.assign(templateForm, row)
  templateDialogVisible.value = true
}

const saveTemplate = async () => {
  if (!templateForm.templateCode || !templateForm.name) {
    ElMessage.warning('请先填写模板编码和名称')
    return
  }
  if (templateForm.id) {
    await http.put(`/admin/activity-templates/${templateForm.id}`, templateForm)
    ElMessage.success('模板已更新')
  } else {
    await http.post('/admin/activity-templates', templateForm)
    ElMessage.success('模板已创建')
  }
  templateDialogVisible.value = false
  await loadTemplates()
}

const buildConflictPayload = () => {
  if (!plannerForm.templateId || !plannerForm.venueId) {
    ElMessage.warning('请先选择模板和场地')
    return null
  }
  if (plannerForm.mode === 'ONE_OFF') {
    return {
      mode: 'ONE_OFF',
      templateId: plannerForm.templateId,
      title: plannerForm.title,
      venueId: plannerForm.venueId,
      startTime: plannerForm.startTime,
      endTime: plannerForm.endTime,
      instructorName: plannerForm.instructorName
    }
  }
  return {
    mode: 'RECURRING',
    templateId: plannerForm.templateId,
    title: plannerForm.title,
    venueId: plannerForm.venueId,
    startDate: plannerForm.startDate,
    endDate: plannerForm.endDate,
    startClock: plannerForm.startClock,
    endClock: plannerForm.endClock,
    daysOfWeek: plannerForm.daysOfWeek,
    instructorName: plannerForm.instructorName
  }
}

const conflictCheck = async () => {
  const payload = buildConflictPayload()
  if (!payload) return
  const res = await http.post('/admin/activity-plans/conflict-check', payload)
  conflictResult.value = res.data
  conflictDialogVisible.value = true
}

const savePlan = async () => {
  if (!plannerForm.templateId || !plannerForm.venueId) {
    ElMessage.warning('请先选择模板和场地')
    return
  }
  const requestId = buildRequestId()
  let res
  if (plannerForm.mode === 'ONE_OFF') {
    res = await http.post('/admin/activity-plans/one-off', {
      templateId: plannerForm.templateId,
      title: plannerForm.title,
      venueId: plannerForm.venueId,
      instructorName: plannerForm.instructorName,
      organizerName: plannerForm.organizerName,
      capacityTotal: plannerForm.capacityTotal,
      allowWaiting: plannerForm.allowWaiting,
      bookingOpenMinutesBefore: plannerForm.bookingOpenMinutesBefore,
      bookingCloseMinutesBefore: plannerForm.bookingCloseMinutesBefore,
      cancelDeadlineMinutesBefore: plannerForm.cancelDeadlineMinutesBefore,
      notice: plannerForm.notice,
      remark: plannerForm.remark,
      startTime: plannerForm.startTime,
      endTime: plannerForm.endTime,
      clientRequestId: requestId
    })
  } else {
    res = await http.post('/admin/activity-plans/recurring', {
      templateId: plannerForm.templateId,
      title: plannerForm.title,
      venueId: plannerForm.venueId,
      instructorName: plannerForm.instructorName,
      organizerName: plannerForm.organizerName,
      capacityTotal: plannerForm.capacityTotal,
      allowWaiting: plannerForm.allowWaiting,
      bookingOpenMinutesBefore: plannerForm.bookingOpenMinutesBefore,
      bookingCloseMinutesBefore: plannerForm.bookingCloseMinutesBefore,
      cancelDeadlineMinutesBefore: plannerForm.cancelDeadlineMinutesBefore,
      notice: plannerForm.notice,
      remark: plannerForm.remark,
      startDate: plannerForm.startDate,
      endDate: plannerForm.endDate,
      startClock: plannerForm.startClock,
      endClock: plannerForm.endClock,
      daysOfWeek: plannerForm.daysOfWeek,
      skipConflicts: true,
      clientRequestId: requestId
    })
  }
  ElMessage.success(`编排已保存，生成 ${res.data.generatedCount} 个场次`)
  await Promise.all([loadTimetable(), loadOccurrences()])
}

const resetPlanner = () => {
  Object.assign(plannerForm, {
    mode: 'ONE_OFF',
    templateId: null,
    title: '',
    venueId: null,
    instructorName: '',
    organizerName: '',
    capacityTotal: null,
    allowWaiting: null,
    bookingOpenMinutesBefore: null,
    bookingCloseMinutesBefore: null,
    cancelDeadlineMinutesBefore: null,
    notice: '',
    remark: '',
    startTime: '',
    endTime: '',
    startDate: '',
    endDate: '',
    startClock: '09:00:00',
    endClock: '12:00:00',
    daysOfWeek: [1]
  })
}

const statusTagType = (status) => {
  if (status === 'PUBLISHED') return 'success'
  if (status === 'FULL') return 'warning'
  if (status === 'CANCELLED') return 'danger'
  return 'info'
}

const formatDateTime = (value) => {
  if (!value) return '-'
  const date = new Date(value)
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')} ${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`
}

const formatClockRange = (row) => {
  return `${formatTimeOnly(row.startTime)} - ${formatTimeOnly(row.endTime)}`
}

const formatTimeOnly = (value) => {
  if (!value) return '--:--'
  const date = new Date(value)
  return `${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`
}

const buildRequestId = () => `web-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`

function currentWeekStart() {
  const now = new Date()
  const day = now.getDay() || 7
  const monday = new Date(now)
  monday.setDate(now.getDate() - day + 1)
  monday.setHours(0, 0, 0, 0)
  return formatDate(monday)
}

function formatDate(date) {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}

onMounted(loadAll)
</script>

<template>
  <div v-loading="loading" class="activity-schedule-page">
    <div class="oa-toolbar">
      <div>
        <h3 class="oa-title">活动编排中心</h3>
        <p class="oa-subtitle">按模板编排单次活动和周期课程，保存前先做冲突预检，保存后立即同步到周课表。</p>
      </div>
      <div class="hero-actions">
        <el-button plain @click="conflictCheck">冲突预检</el-button>
        <el-button type="primary" @click="savePlan">保存编排</el-button>
      </div>
    </div>

    <div class="oa-summary-grid">
      <div class="oa-summary-card">
        <div class="oa-summary-label">模板总数</div>
        <div class="oa-summary-value">{{ templates.length }}</div>
        <div class="oa-summary-hint">已沉淀可复用的活动模板</div>
      </div>
      <div class="oa-summary-card">
        <div class="oa-summary-label">启用模板</div>
        <div class="oa-summary-value">{{ templateActiveCount }}</div>
        <div class="oa-summary-hint">当前可被编排的模板数量</div>
      </div>
      <div class="oa-summary-card">
        <div class="oa-summary-label">场次数量</div>
        <div class="oa-summary-value">{{ occurrenceCount }}</div>
        <div class="oa-summary-hint">当前查询范围内的活动场次</div>
      </div>
      <div class="oa-summary-card">
        <div class="oa-summary-label">满员场次</div>
        <div class="oa-summary-value">{{ fullCount }}</div>
        <div class="oa-summary-hint">用于快速识别热点活动</div>
      </div>
    </div>

    <el-tabs v-model="activeTab">
      <el-tab-pane label="编排中心" name="planner">
        <div class="planner-grid">
          <div class="oa-panel">
            <div class="panel-head">
              <div>
                <h4>新建编排</h4>
                <p>支持单次活动和周期课程两种模式</p>
              </div>
              <el-segmented v-model="plannerForm.mode" :options="modeOptions" />
            </div>
            <el-form label-width="108px" class="planner-form">
              <el-form-item label="活动模板">
                <el-select v-model="plannerForm.templateId" placeholder="选择模板" filterable>
                  <el-option v-for="item in templates" :key="item.id" :label="item.name" :value="item.id" />
                </el-select>
              </el-form-item>
              <el-form-item label="自定义标题">
                <el-input v-model="plannerForm.title" placeholder="留空则使用模板名称" />
              </el-form-item>
              <el-form-item label="活动场地">
                <el-select v-model="plannerForm.venueId" placeholder="选择房间 / 场地" filterable>
                  <el-option
                    v-for="item in venues"
                    :key="item.id"
                    :label="`${item.buildingName || ''} ${item.roomNo || ''} ${item.name}`"
                    :value="item.id"
                  />
                </el-select>
              </el-form-item>
              <el-form-item label="讲师 / 负责人">
                <div class="inline-grid">
                  <el-input v-model="plannerForm.instructorName" placeholder="讲师" />
                  <el-input v-model="plannerForm.organizerName" placeholder="组织人" />
                </div>
              </el-form-item>
              <el-form-item v-if="plannerForm.mode === 'ONE_OFF'" label="活动时间">
                <div class="inline-grid">
                  <el-date-picker v-model="plannerForm.startTime" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" placeholder="开始时间" />
                  <el-date-picker v-model="plannerForm.endTime" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" placeholder="结束时间" />
                </div>
              </el-form-item>
              <template v-else>
                <el-form-item label="课程周期">
                  <div class="inline-grid">
                    <el-date-picker v-model="plannerForm.startDate" type="date" value-format="YYYY-MM-DD" placeholder="开始日期" />
                    <el-date-picker v-model="plannerForm.endDate" type="date" value-format="YYYY-MM-DD" placeholder="结束日期" />
                  </div>
                </el-form-item>
                <el-form-item label="上课时间">
                  <div class="inline-grid">
                    <el-time-picker v-model="plannerForm.startClock" value-format="HH:mm:ss" placeholder="开始时间" />
                    <el-time-picker v-model="plannerForm.endClock" value-format="HH:mm:ss" placeholder="结束时间" />
                  </div>
                </el-form-item>
                <el-form-item label="每周上课">
                  <el-checkbox-group v-model="plannerForm.daysOfWeek">
                    <el-checkbox v-for="item in weekdayOptions" :key="item.value" :label="item.value">
                      {{ item.label }}
                    </el-checkbox>
                  </el-checkbox-group>
                </el-form-item>
              </template>
              <el-form-item label="容量 / 候补">
                <div class="inline-grid">
                  <el-input-number v-model="plannerForm.capacityTotal" :min="1" :max="500" placeholder="容量" />
                  <el-switch v-model="plannerForm.allowWaiting" :active-value="1" :inactive-value="0" active-text="允许候补" />
                </div>
              </el-form-item>
              <el-form-item label="预约窗口">
                <div class="window-grid">
                  <el-input-number v-model="plannerForm.bookingOpenMinutesBefore" :min="0" placeholder="开放前分钟" />
                  <el-input-number v-model="plannerForm.bookingCloseMinutesBefore" :min="0" placeholder="截止前分钟" />
                  <el-input-number v-model="plannerForm.cancelDeadlineMinutesBefore" :min="0" placeholder="取消前分钟" />
                </div>
              </el-form-item>
              <el-form-item label="活动须知">
                <el-input v-model="plannerForm.notice" type="textarea" :rows="3" placeholder="如着装要求、签到规则、携带物品等" />
              </el-form-item>
              <el-form-item label="备注">
                <el-input v-model="plannerForm.remark" type="textarea" :rows="2" placeholder="编排备注" />
              </el-form-item>
              <el-form-item>
                <div class="hero-actions">
                  <el-button plain @click="resetPlanner">重置</el-button>
                  <el-button plain @click="conflictCheck">先做冲突预检</el-button>
                  <el-button type="primary" @click="savePlan">确认保存</el-button>
                </div>
              </el-form-item>
            </el-form>
          </div>

          <div class="oa-panel">
            <div class="panel-head">
              <div>
                <h4>模板速览</h4>
                <p>直接维护默认容量、预约窗口和候补规则</p>
              </div>
              <el-button type="primary" plain @click="openCreateTemplate">新增模板</el-button>
            </div>
            <el-table :data="templates" v-loading="templateLoading" border max-height="620">
              <el-table-column prop="templateCode" label="编码" width="130" />
              <el-table-column prop="name" label="模板名称" min-width="160" />
              <el-table-column prop="category" label="分类" width="110" />
              <el-table-column prop="defaultCapacity" label="默认容量" width="110" />
              <el-table-column label="候补" width="90">
                <template #default="{ row }">
                  <el-tag :type="row.allowWaiting === 1 ? 'warning' : 'info'">{{ row.allowWaiting === 1 ? '允许' : '关闭' }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="状态" width="90">
                <template #default="{ row }">
                  <el-tag :type="row.status === 1 ? 'success' : 'danger'">{{ row.status === 1 ? '启用' : '停用' }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="操作" width="90" fixed="right">
                <template #default="{ row }">
                  <el-button type="primary" link @click="openEditTemplate(row)">编辑</el-button>
                </template>
              </el-table-column>
            </el-table>
          </div>
        </div>
      </el-tab-pane>

      <el-tab-pane label="周课表" name="timetable">
        <div class="oa-panel">
          <div class="oa-toolbar timetable-toolbar">
            <div>
              <h4 class="oa-title">按周课表</h4>
              <p class="oa-subtitle">按房间横向查看本周活动安排，便于快速发现空档与冲突密集区。</p>
            </div>
            <div class="toolbar-filters">
              <el-date-picker v-model="timetableQuery.weekStart" type="date" value-format="YYYY-MM-DD" placeholder="周一日期" />
              <el-select v-model="timetableQuery.venueId" clearable placeholder="全部场地">
                <el-option
                  v-for="item in venues"
                  :key="item.id"
                  :label="`${item.buildingName || ''} ${item.roomNo || ''} ${item.name}`"
                  :value="item.id"
                />
              </el-select>
              <el-switch v-model="timetableQuery.includeCancelled" active-text="含取消场次" />
              <el-button plain @click="loadTimetable">刷新课表</el-button>
            </div>
          </div>

          <div v-loading="timetableLoading" class="timetable-board">
            <div class="timetable-header">
              <div class="venue-col">场地</div>
              <div v-for="item in weekDates" :key="item.value" class="day-col">{{ item.label }}</div>
            </div>
            <div v-for="venue in timetable.venues" :key="venue.venueId" class="timetable-row">
              <div class="venue-col venue-info">
                <strong>{{ venue.venueName }}</strong>
                <span>{{ venue.buildingName }} {{ venue.roomNo }}</span>
              </div>
              <div v-for="day in venue.days" :key="`${venue.venueId}-${day.date}`" class="day-col schedule-cell">
                <div v-if="!day.items.length" class="empty-slot">空闲</div>
                <div v-for="item in day.items" :key="item.occurrenceId" class="schedule-card">
                  <div class="schedule-card-title">{{ item.title }}</div>
                  <div class="schedule-card-time">{{ formatClockRange(item) }}</div>
                  <div class="schedule-card-meta">
                    <el-tag size="small" :type="statusTagType(item.status)">{{ item.status }}</el-tag>
                    <span>{{ item.capacityBooked }}/{{ item.capacityTotal }}</span>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </div>
      </el-tab-pane>

      <el-tab-pane label="场次列表" name="occurrences">
        <div class="oa-panel">
          <div class="occurrence-filters">
            <el-input v-model="occurrenceQuery.keyword" placeholder="搜索活动 / 场地 / 讲师" clearable @keyup.enter="loadOccurrences" />
            <el-select v-model="occurrenceQuery.templateId" clearable placeholder="活动模板">
              <el-option v-for="item in templates" :key="item.id" :label="item.name" :value="item.id" />
            </el-select>
            <el-select v-model="occurrenceQuery.venueId" clearable placeholder="活动场地">
              <el-option
                v-for="item in venues"
                :key="item.id"
                :label="`${item.buildingName || ''} ${item.roomNo || ''} ${item.name}`"
                :value="item.id"
              />
            </el-select>
            <el-select v-model="occurrenceQuery.status" clearable placeholder="场次状态">
              <el-option label="已发布" value="PUBLISHED" />
              <el-option label="已满员" value="FULL" />
              <el-option label="已取消" value="CANCELLED" />
            </el-select>
            <el-button plain @click="loadOccurrences">查询</el-button>
          </div>

          <el-table :data="occurrencePage.records" v-loading="occurrenceLoading" border>
            <el-table-column prop="title" label="活动标题" min-width="180" />
            <el-table-column prop="venueName" label="活动场地" min-width="160" />
            <el-table-column prop="instructorName" label="讲师" width="120" />
            <el-table-column label="时间" width="320">
              <template #default="{ row }">
                {{ formatDateTime(row.startTime) }} 至 {{ formatDateTime(row.endTime) }}
              </template>
            </el-table-column>
            <el-table-column label="已约 / 总量" width="120">
              <template #default="{ row }">
                {{ row.capacityBooked }}/{{ row.capacityTotal }}
              </template>
            </el-table-column>
            <el-table-column prop="remainingCapacity" label="剩余名额" width="100" />
            <el-table-column label="状态" width="100">
              <template #default="{ row }">
                <el-tag :type="statusTagType(row.status)">{{ row.status }}</el-tag>
              </template>
            </el-table-column>
          </el-table>

          <el-pagination
            v-model:current-page="occurrenceQuery.page"
            v-model:page-size="occurrenceQuery.size"
            :total="occurrencePage.total"
            layout="prev, pager, next, total"
            @current-change="loadOccurrences"
          />
        </div>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="templateDialogVisible" :title="templateForm.id ? '编辑活动模板' : '新增活动模板'" width="760px">
      <el-form label-width="130px">
        <el-form-item label="模板编码"><el-input v-model="templateForm.templateCode" /></el-form-item>
        <el-form-item label="模板名称"><el-input v-model="templateForm.name" /></el-form-item>
        <el-form-item label="分类 / 标签">
          <div class="inline-grid">
            <el-input v-model="templateForm.category" placeholder="分类" />
            <el-input v-model="templateForm.tags" placeholder="标签，逗号分隔" />
          </div>
        </el-form-item>
        <el-form-item label="默认容量 / 时长">
          <div class="inline-grid">
            <el-input-number v-model="templateForm.defaultCapacity" :min="1" />
            <el-input-number v-model="templateForm.defaultDurationMinutes" :min="30" :step="30" />
          </div>
        </el-form-item>
        <el-form-item label="预约策略">
          <div class="window-grid">
            <el-input-number v-model="templateForm.bookingOpenMinutesBefore" :min="0" />
            <el-input-number v-model="templateForm.bookingCloseMinutesBefore" :min="0" />
            <el-input-number v-model="templateForm.cancelDeadlineMinutesBefore" :min="0" />
          </div>
        </el-form-item>
        <el-form-item label="候补 / 时间冲突">
          <div class="inline-grid">
            <el-switch v-model="templateForm.allowWaiting" :active-value="1" :inactive-value="0" active-text="允许候补" />
            <el-switch v-model="templateForm.allowUserTimeConflict" :active-value="1" :inactive-value="0" active-text="允许同人重叠预约" />
          </div>
        </el-form-item>
        <el-form-item label="模板描述"><el-input v-model="templateForm.description" type="textarea" :rows="3" /></el-form-item>
        <el-form-item label="活动须知"><el-input v-model="templateForm.notice" type="textarea" :rows="3" /></el-form-item>
        <el-form-item label="启用状态"><el-switch v-model="templateForm.status" :active-value="1" :inactive-value="0" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="templateDialogVisible = false">取消</el-button>
        <el-button type="primary" @click="saveTemplate">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="conflictDialogVisible" title="冲突预检结果" width="860px">
      <div class="conflict-summary">
        <el-tag type="info">预览场次 {{ conflictResult.previewCount }}</el-tag>
        <el-tag :type="conflictResult.conflictCount ? 'danger' : 'success'">冲突 {{ conflictResult.conflictCount }}</el-tag>
      </div>
      <el-table :data="conflictResult.conflicts" border max-height="360">
        <template #empty>
          <el-empty description="未发现冲突，可直接保存" />
        </template>
        <el-table-column prop="conflictType" label="冲突类型" width="120" />
        <el-table-column prop="relatedOccurrenceTitle" label="冲突场次" min-width="180" />
        <el-table-column prop="relatedVenueName" label="冲突场地" min-width="160" />
        <el-table-column prop="relatedInstructorName" label="冲突讲师" width="120" />
        <el-table-column label="冲突时间" width="260">
          <template #default="{ row }">
            {{ formatDateTime(row.startTime) }} 至 {{ formatDateTime(row.endTime) }}
          </template>
        </el-table-column>
      </el-table>
      <template #footer>
        <el-button @click="conflictDialogVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.activity-schedule-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.hero-actions {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
}

.planner-grid {
  display: grid;
  grid-template-columns: 1.25fr 1fr;
  gap: 16px;
}

.panel-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
  margin-bottom: 16px;
}

.panel-head h4 {
  margin: 0;
  color: #064e3b;
  font-size: 18px;
}

.panel-head p {
  margin: 6px 0 0;
  color: #6a8b81;
  font-size: 13px;
}

.planner-form :deep(.el-select),
.planner-form :deep(.el-date-editor),
.planner-form :deep(.el-input),
.planner-form :deep(.el-textarea) {
  width: 100%;
}

.inline-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
  width: 100%;
}

.window-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
  width: 100%;
}

.timetable-toolbar {
  align-items: flex-start;
}

.toolbar-filters {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
  align-items: center;
}

.timetable-board {
  overflow-x: auto;
  border: 1px solid #dbece6;
  border-radius: 14px;
  background: #fbfefc;
}

.timetable-header,
.timetable-row {
  display: grid;
  grid-template-columns: 220px repeat(7, minmax(180px, 1fr));
}

.timetable-header {
  background: #edf7f3;
  color: #064e3b;
  font-weight: 600;
}

.venue-col,
.day-col {
  border-right: 1px solid #dbece6;
  border-bottom: 1px solid #dbece6;
  padding: 12px;
  min-height: 90px;
}

.timetable-header .day-col,
.timetable-header .venue-col {
  min-height: auto;
}

.venue-info {
  display: flex;
  flex-direction: column;
  gap: 6px;
  color: #345f52;
}

.schedule-cell {
  display: flex;
  flex-direction: column;
  gap: 10px;
  background: linear-gradient(180deg, rgba(255,255,255,0.85), rgba(244,250,247,0.95));
}

.empty-slot {
  color: #8aa79d;
  font-size: 13px;
}

.schedule-card {
  border-radius: 12px;
  padding: 10px;
  background: #ffffff;
  border: 1px solid #d7ebe4;
  box-shadow: 0 6px 18px rgba(11, 97, 71, 0.06);
}

.schedule-card-title {
  font-weight: 600;
  color: #0f3f34;
  margin-bottom: 6px;
}

.schedule-card-time {
  color: #486f62;
  font-size: 13px;
  margin-bottom: 8px;
}

.schedule-card-meta {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  color: #486f62;
  font-size: 12px;
}

.occurrence-filters {
  display: grid;
  grid-template-columns: 1.4fr repeat(3, minmax(0, 1fr)) auto;
  gap: 12px;
  margin-bottom: 16px;
}

.conflict-summary {
  display: flex;
  gap: 10px;
  margin-bottom: 14px;
}

@media (max-width: 1280px) {
  .planner-grid {
    grid-template-columns: 1fr;
  }

  .occurrence-filters {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 820px) {
  .inline-grid,
  .window-grid,
  .occurrence-filters {
    grid-template-columns: 1fr;
  }

  .panel-head,
  .timetable-toolbar {
    flex-direction: column;
  }
}
</style>
