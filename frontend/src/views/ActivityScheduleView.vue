<script setup>
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  ArrowLeft,
  ArrowRight,
  Calendar,
  Check,
  CirclePlus,
  Delete,
  Edit,
  Grid,
  List,
  OfficeBuilding,
  Refresh,
  Search,
  Tickets
} from '@element-plus/icons-vue'
import http from '../api/http'
import { useRoute, useRouter } from 'vue-router'

const viewModeOptions = [
  { label: '周视图', value: 'week' },
  { label: '日视图', value: 'day' }
]

const weekdayOptions = [
  { label: '周一', short: '一', value: 1 },
  { label: '周二', short: '二', value: 2 },
  { label: '周三', short: '三', value: 3 },
  { label: '周四', short: '四', value: 4 },
  { label: '周五', short: '五', value: 5 },
  { label: '周六', short: '六', value: 6 },
  { label: '周日', short: '日', value: 7 }
]

const route = useRoute()
const router = useRouter()

const defaultSlots = [
  { id: 'default-1', periodName: '上午', slotName: '第一节', startClock: '08:30:00', endClock: '09:30:00', status: 'ENABLED' },
  { id: 'default-2', periodName: '上午', slotName: '第二节', startClock: '09:30:00', endClock: '10:30:00', status: 'ENABLED' },
  { id: 'default-3', periodName: '上午', slotName: '第三节', startClock: '10:30:00', endClock: '11:30:00', status: 'ENABLED' },
  { id: 'default-4', periodName: '下午', slotName: '第四节', startClock: '14:30:00', endClock: '15:30:00', status: 'ENABLED' },
  { id: 'default-5', periodName: '下午', slotName: '第五节', startClock: '15:30:00', endClock: '16:30:00', status: 'ENABLED' },
  { id: 'default-6', periodName: '下午', slotName: '第六节', startClock: '16:30:00', endClock: '17:30:00', status: 'ENABLED' }
]

const panelPathMap = {
  workspace: '/activity-schedules/workspace',
  templates: '/activity-schedules/templates',
  recurring: '/activity-schedules/recurring'
}

const activePanel = ref('workspace')
const pageLoading = ref(false)
const boardLoading = ref(false)
const templateLoading = ref(false)
const oneOffSaving = ref(false)
const recurringSaving = ref(false)
const conflictChecking = ref(false)
const occurrenceLoading = ref(false)
const bookingLoading = ref(false)

const activityTemplates = ref([])
const venues = ref([])
const timetableTemplates = ref([])
const weeklyTimetable = ref({ weekStart: '', weekEnd: '', venues: [] })
const occurrenceDetail = ref(null)
const bookings = ref({ records: [], total: 0, page: 1, size: 20 })

const viewMode = ref('week')
const selectedDate = ref(formatDate(new Date()))
const selectedBuildingId = ref(null)
const selectedFloorNo = ref(null)
const selectedVenueId = ref(null)
const selectedTimetableTemplateId = ref(null)
const includeCancelled = ref(false)
const scheduleKeyword = ref('')
const selectedVenueType = ref('')
const activeScheduleMetric = ref('EMPTY')

const oneOffDialogVisible = ref(false)
const occurrenceDrawerVisible = ref(false)
const bookingDrawerVisible = ref(false)
const rescheduleDialogVisible = ref(false)
const replaceDialogVisible = ref(false)
const conflictDrawerVisible = ref(false)

const oneOffForm = reactive({
  templateId: null,
  title: '',
  venueId: null,
  date: '',
  slotId: null,
  slotName: '',
  startClock: '',
  endClock: '',
  instructorName: '',
  organizerName: '',
  capacityTotal: 30,
  allowWaiting: 1,
  notice: '',
  remark: ''
})

const recurringForm = reactive({
  templateId: null,
  title: '',
  venueId: null,
  instructorName: '',
  organizerName: '',
  capacityTotal: 30,
  allowWaiting: 1,
  startDate: formatDate(new Date()),
  endDate: formatDate(addDays(new Date(), 28)),
  daysOfWeek: [1],
  timetableTemplateId: null,
  timetableSlotId: null,
  publishStatus: 'PUBLISHED',
  notice: '',
  remark: '',
  skipConflicts: false
})

const conflictResult = ref({
  previewCount: 0,
  conflictCount: 0,
  previewItems: [],
  conflicts: []
})

const templateFilter = reactive({
  keyword: '',
  status: ''
})

const templateForm = reactive({
  id: null,
  templateCode: '',
  templateName: '',
  status: 'ENABLED',
  description: '',
  slots: []
})

const rescheduleForm = reactive({
  newVenueId: null,
  newStartTime: '',
  newEndTime: '',
  reason: '',
  notifyUsers: true
})

const replaceForm = reactive({
  templateId: null,
  title: '',
  venueId: null,
  startTime: '',
  endTime: '',
  capacityTotal: 30,
  reason: '',
  notifyUsers: true
})

const bookingQuery = reactive({
  bookingStatus: '',
  keyword: '',
  page: 1,
  size: 20
})

const buildingOptions = computed(() => {
  const map = new Map()
  venues.value.forEach((venue) => {
    if (!venue.buildingId) return
    if (!map.has(venue.buildingId)) {
      map.set(venue.buildingId, {
        id: venue.buildingId,
        buildingName: venue.buildingName,
        buildingCode: venue.buildingCode
      })
    }
  })
  return [...map.values()].sort((left, right) => String(left.buildingName || '').localeCompare(String(right.buildingName || ''), 'zh-CN'))
})

const venuesByBuilding = computed(() => {
  if (!selectedBuildingId.value) return venues.value
  return venues.value.filter((venue) => String(venue.buildingId) === String(selectedBuildingId.value))
})

const selectedBuilding = computed(() => {
  return buildingOptions.value.find((item) => String(item.id) === String(selectedBuildingId.value)) || null
})

const floorOptions = computed(() => {
  const map = new Map()
  venuesByBuilding.value.forEach((venue) => {
    const key = String(venue.floorNo ?? '')
    if (!map.has(key)) {
      map.set(key, {
        floorNo: venue.floorNo,
        floorLabel: venue.floorLabel || (venue.floorNo !== null && venue.floorNo !== undefined ? `${venue.floorNo}层` : '未分层')
      })
    }
  })
  return [...map.values()].sort((left, right) => Number(left.floorNo ?? 0) - Number(right.floorNo ?? 0))
})

const venueTypeOptions = computed(() => {
  const set = new Set()
  venuesByBuilding.value.forEach((venue) => {
    if (venue.type) set.add(venue.type)
  })
  return [...set].sort((left, right) => String(left).localeCompare(String(right), 'zh-CN'))
})

const filteredVenues = computed(() => venuesByBuilding.value.filter((venue) => {
  if (selectedFloorNo.value !== null && selectedFloorNo.value !== undefined && selectedFloorNo.value !== ''
    && String(venue.floorNo ?? '') !== String(selectedFloorNo.value)) {
    return false
  }
  if (selectedVenueType.value && venue.type !== selectedVenueType.value) return false
  const keyword = scheduleKeyword.value.trim().toLowerCase()
  if (keyword) {
    const haystack = [
      venue.name,
      venue.roomNo,
      venue.roomCode,
      venue.doorplateNo,
      venue.buildingName,
      venue.floorLabel,
      venue.type
    ].filter(Boolean).join(' ').toLowerCase()
    if (!haystack.includes(keyword)) return false
  }
  return true
}))

const activeVenueId = computed(() => selectedVenueId.value || filteredVenues.value[0]?.id || null)
const selectedVenue = computed(() => venues.value.find((item) => item.id === activeVenueId.value) || null)
const selectedTimetableTemplate = computed(() => {
  return timetableTemplates.value.find((item) => item.id === selectedTimetableTemplateId.value) || timetableTemplates.value[0] || null
})

const selectedRecurringTemplate = computed(() => {
  return timetableTemplates.value.find((item) => item.id === recurringForm.timetableTemplateId) || null
})

const boardSlots = computed(() => {
  const slots = selectedTimetableTemplate.value?.slots?.length ? selectedTimetableTemplate.value.slots : defaultSlots
  return slots
    .filter((slot) => slot.status !== 'DISABLED')
    .slice()
    .sort((a, b) => (a.sortOrder || 0) - (b.sortOrder || 0))
})

const groupedTemplateSlots = computed(() => groupSlots(templateForm.slots))
const groupedSelectedSlots = computed(() => groupSlots(boardSlots.value))

const weekStart = computed(() => getWeekStart(selectedDate.value))
const weekEnd = computed(() => formatDate(addDays(parseDate(weekStart.value), 6)))

const visibleDays = computed(() => {
  if (viewMode.value === 'day') {
    const date = parseDate(selectedDate.value)
    return [buildDayMeta(date)]
  }
  const start = parseDate(weekStart.value)
  return Array.from({ length: 7 }, (_, index) => buildDayMeta(addDays(start, index)))
})

const selectedVenueRow = computed(() => {
  const rows = weeklyTimetable.value?.venues || []
  if (!rows.length) return null
  if (!activeVenueId.value) return rows[0] || null
  return rows.find((row) => String(row.venueId) === String(activeVenueId.value)) || null
})

const boardDateRangeLabel = computed(() => {
  if (viewMode.value === 'day') return selectedDate.value
  return `${weekStart.value} 至 ${weekEnd.value}`
})

const selectedFloorLabel = computed(() => {
  return floorOptions.value.find((item) => String(item.floorNo ?? '') === String(selectedFloorNo.value ?? ''))?.floorLabel || '全部楼层'
})

const scheduleMapSubtitle = computed(() => {
  const building = selectedBuilding.value?.buildingName || '全部楼栋'
  const floors = floorOptions.value.length ? `${floorOptions.value[0]?.floorLabel || ''}-${floorOptions.value[floorOptions.value.length - 1]?.floorLabel || ''}` : '未分层'
  const count = filteredVenues.value.length || venuesByBuilding.value.length
  return `${building} · ${floors} · ${count} 个场地`
})

const boardItems = computed(() => {
  const days = selectedVenueRow.value?.days || []
  return days.flatMap((day) => day.items || [])
})

const boardOccurrenceItems = computed(() => boardItems.value.filter((item) => item.occurrenceId && !item.blockId))
const recurringCount = computed(() => boardOccurrenceItems.value.filter((item) => item.planType === 'RECURRING' || item.sourceType === 'RECURRING').length)
const oneOffCount = computed(() => boardOccurrenceItems.value.filter((item) => item.planType === 'ONE_OFF' || item.sourceType === 'ONE_OFF').length)
const blockCount = computed(() => boardItems.value.filter((item) => item.itemType === 'BLOCK' || item.blockId).length)
const emptySlotCount = computed(() => Math.max(visibleDays.value.length * boardSlots.value.length - boardItems.value.length, 0))
const floorCountText = computed(() => floorOptions.value.length)
const scheduleCapacityText = computed(() => selectedVenue.value?.capacity || selectedVenueRow.value?.capacity || 0)

const scheduleMetricFilters = computed(() => [
  { key: 'EMPTY', label: '可创建', count: emptySlotCount.value, icon: true, className: 'is-open' },
  { key: 'RECURRING', label: '长期课程', count: recurringCount.value, className: 'is-using' },
  { key: 'ONE_OFF', label: '短期活动', count: oneOffCount.value, className: 'is-maintenance' },
  { key: 'BLOCK', label: '封场', count: blockCount.value, className: 'is-disabled' }
])

const recurringSlots = computed(() => {
  const slots = selectedRecurringTemplate.value?.slots || []
  return slots.filter((slot) => slot.status !== 'DISABLED')
})

const recurringPreviewDates = computed(() => {
  if (!recurringForm.startDate || !recurringForm.endDate || !recurringForm.daysOfWeek?.length) return []
  const result = []
  let cursor = parseDate(recurringForm.startDate)
  const end = parseDate(recurringForm.endDate)
  while (cursor <= end && result.length < 80) {
    const day = cursor.getDay() || 7
    if (recurringForm.daysOfWeek.includes(day)) {
      result.push(formatDate(cursor))
    }
    cursor = addDays(cursor, 1)
  }
  return result
})

const selectedSlotForRecurring = computed(() => {
  return recurringSlots.value.find((slot) => slot.id === recurringForm.timetableSlotId) || null
})

const currentTemplateUpdatedAt = computed(() => formatDateTime(templateForm.updatedAt))

watch(selectedDate, () => {
  loadBoard()
})

watch([selectedVenueId, includeCancelled], () => {
  loadBoard()
})

watch(selectedBuildingId, () => {
  selectedVenueType.value = ''
  selectedFloorNo.value = floorOptions.value[0]?.floorNo ?? null
  selectedVenueId.value = filteredVenues.value[0]?.id || null
})

watch(selectedFloorNo, () => {
  selectedVenueId.value = filteredVenues.value[0]?.id || null
})

watch([scheduleKeyword, selectedVenueType], () => {
  selectedVenueId.value = filteredVenues.value[0]?.id || null
})

watch(selectedTimetableTemplateId, () => {
  if (viewMode.value === 'day') return
  nextTick(() => {
    if (!selectedTimetableTemplateId.value && timetableTemplates.value[0]) {
      selectedTimetableTemplateId.value = timetableTemplates.value[0].id
    }
  })
})

watch(
  () => route.path,
  (path) => {
    if (path.includes('/templates')) {
      activePanel.value = 'templates'
    } else if (path.includes('/recurring')) {
      activePanel.value = 'recurring'
    } else {
      activePanel.value = 'workspace'
    }
  },
  { immediate: true }
)

watch(() => recurringForm.timetableTemplateId, () => {
  const slots = recurringSlots.value
  recurringForm.timetableSlotId = slots[0]?.id || null
})

const loadInitial = async () => {
  pageLoading.value = true
  try {
    const results = await Promise.allSettled([loadActivityTemplates(), loadVenues(), loadTimetableTemplates()])
    const failed = results.find((item) => item.status === 'rejected')
    if (failed) {
      ElMessage.error(failed.reason?.message || '活动排课基础数据加载失败')
    }
    applyDefaults()
    await loadBoard()
  } finally {
    pageLoading.value = false
  }
}

const loadActivityTemplates = async () => {
  const res = await http.get('/admin/activity-templates', { params: { page: 1, size: 200 } })
  activityTemplates.value = normalizeRecords(res.data).filter((item) => item.status === 1 || item.status === 'ENABLED' || item.status == null)
}

const loadVenues = async () => {
  const pageSize = 200
  const all = []
  let page = 1
  let total = 0
  do {
    const res = await http.get('/venues', { params: { page, pageSize, size: pageSize } })
    const records = normalizeRecords(res.data)
    all.push(...records)
    total = Number(res.data?.total || all.length)
    if (!records.length || all.length >= total) break
    page += 1
  } while (page <= 20)
  venues.value = all.filter((item) => item.status === 1 || item.status === 'ENABLED' || item.status == null)
  if (!selectedBuildingId.value && buildingOptions.value[0]) {
    selectedBuildingId.value = buildingOptions.value[0].id
  }
  if (!selectedFloorNo.value && floorOptions.value[0]) {
    selectedFloorNo.value = floorOptions.value[0].floorNo ?? null
  }
  if (!selectedVenueId.value && filteredVenues.value[0]) {
    selectedVenueId.value = filteredVenues.value[0].id
  }
}

const loadTimetableTemplates = async () => {
  templateLoading.value = true
  try {
    const res = await http.get('/admin/activity-timetable-templates', {
      params: {
        page: 1,
        size: 100,
        keyword: templateFilter.keyword || undefined,
        status: templateFilter.status || undefined
      }
    })
    timetableTemplates.value = normalizeRecords(res.data)
    if (!selectedTimetableTemplateId.value && timetableTemplates.value[0]) {
      selectedTimetableTemplateId.value = timetableTemplates.value[0].id
    }
    if (!templateForm.id && timetableTemplates.value[0]) {
      selectTemplate(timetableTemplates.value[0])
    }
  } catch (error) {
    showActionError(error, '课程表模板加载失败')
  } finally {
    templateLoading.value = false
  }
}

const loadBoard = async () => {
  if (!activeVenueId.value) return
  boardLoading.value = true
  try {
    const res = await http.get('/admin/activity-occurrences/timetable/week', {
      params: {
        weekStart: weekStart.value,
        venueId: activeVenueId.value,
        includeCancelled: includeCancelled.value
      }
    })
    weeklyTimetable.value = res.data || { weekStart: weekStart.value, weekEnd: weekEnd.value, venues: [] }
  } catch (error) {
    showActionError(error, '课表加载失败')
  } finally {
    boardLoading.value = false
  }
}

const applyDefaults = () => {
  if (!selectedBuildingId.value && buildingOptions.value[0]) {
    selectedBuildingId.value = buildingOptions.value[0].id
  }
  if (!selectedFloorNo.value && floorOptions.value[0]) {
    selectedFloorNo.value = floorOptions.value[0].floorNo ?? null
  }
  if (!selectedVenueId.value && filteredVenues.value[0]) {
    selectedVenueId.value = filteredVenues.value[0].id
  }
  if (!selectedTimetableTemplateId.value && timetableTemplates.value[0]) {
    selectedTimetableTemplateId.value = timetableTemplates.value[0].id
  }
  if (!recurringForm.templateId && activityTemplates.value[0]) {
    recurringForm.templateId = activityTemplates.value[0].id
  }
  if (!recurringForm.venueId && filteredVenues.value[0]) {
    recurringForm.venueId = filteredVenues.value[0].id
  }
  if (!recurringForm.timetableTemplateId && timetableTemplates.value[0]) {
    recurringForm.timetableTemplateId = timetableTemplates.value[0].id
    recurringForm.timetableSlotId = timetableTemplates.value[0].slots?.[0]?.id || null
  }
}

const changeDate = (step) => {
  const days = viewMode.value === 'week' ? step * 7 : step
  selectedDate.value = formatDate(addDays(parseDate(selectedDate.value), days))
}

const goToday = () => {
  selectedDate.value = formatDate(new Date())
}

const onViewModeChange = () => {
  loadBoard()
}

const goPanel = (panel) => {
  const path = panelPathMap[panel]
  activePanel.value = panel
  if (path && route.path !== path) {
    router.push(path)
  }
}

const openOneOffDialog = (day, slot) => {
  if (!activeVenueId.value) {
    ElMessage.warning('请先选择一个场地')
    return
  }
  Object.assign(oneOffForm, {
    templateId: activityTemplates.value[0]?.id || null,
    title: '',
    venueId: activeVenueId.value,
    date: day.value,
    slotId: slot.id,
    slotName: slot.slotName,
    startClock: normalizeClock(slot.startClock),
    endClock: normalizeClock(slot.endClock),
    instructorName: '',
    organizerName: '',
    capacityTotal: 30,
    allowWaiting: 1,
    notice: '',
    remark: ''
  })
  oneOffDialogVisible.value = true
}

const saveOneOff = async () => {
  if (!oneOffForm.templateId || !oneOffForm.venueId || !oneOffForm.date || !oneOffForm.startClock || !oneOffForm.endClock) {
    ElMessage.warning('请补齐活动模板、场地和时间')
    return
  }
  oneOffSaving.value = true
  try {
    const res = await http.post('/admin/activity-plans/one-off', {
      templateId: oneOffForm.templateId,
      title: oneOffForm.title,
      venueId: oneOffForm.venueId,
      instructorName: oneOffForm.instructorName,
      organizerName: oneOffForm.organizerName,
      capacityTotal: oneOffForm.capacityTotal,
      allowWaiting: oneOffForm.allowWaiting,
      notice: oneOffForm.notice,
      remark: oneOffForm.remark,
      publishStatus: 'PUBLISHED',
      startTime: `${oneOffForm.date}T${oneOffForm.startClock}`,
      endTime: `${oneOffForm.date}T${oneOffForm.endClock}`,
      clientRequestId: buildRequestId('oneoff')
    })
    ElMessage.success(`短期活动已创建，生成 ${res.data?.generatedCount || 0} 个场次`)
    oneOffDialogVisible.value = false
    await loadBoard()
  } catch (error) {
    showActionError(error, '短期活动创建失败')
  } finally {
    oneOffSaving.value = false
  }
}

const openOccurrence = async (item) => {
  if (!item.occurrenceId) return
  occurrenceDrawerVisible.value = true
  occurrenceLoading.value = true
  occurrenceDetail.value = null
  try {
    const res = await http.get(`/admin/activity-occurrences/${item.occurrenceId}`)
    occurrenceDetail.value = res.data
  } catch (error) {
    showActionError(error, '场次详情加载失败')
    occurrenceDrawerVisible.value = false
  } finally {
    occurrenceLoading.value = false
  }
}

const openBookings = async () => {
  if (!occurrenceDetail.value?.occurrenceId) return
  bookingDrawerVisible.value = true
  bookingQuery.page = 1
  await loadBookings()
}

const loadBookings = async () => {
  if (!occurrenceDetail.value?.occurrenceId) return
  bookingLoading.value = true
  try {
    const res = await http.get(`/admin/activity-occurrences/${occurrenceDetail.value.occurrenceId}/bookings`, {
      params: {
        bookingStatus: bookingQuery.bookingStatus || undefined,
        keyword: bookingQuery.keyword || undefined,
        page: bookingQuery.page,
        size: bookingQuery.size
      }
    })
    bookings.value = res.data || { records: [], total: 0, page: 1, size: 20 }
  } catch (error) {
    showActionError(error, '预约名单加载失败')
  } finally {
    bookingLoading.value = false
  }
}

const openReschedule = () => {
  const detail = occurrenceDetail.value
  if (!detail) return
  Object.assign(rescheduleForm, {
    newVenueId: detail.venueId,
    newStartTime: toLocalInputDateTime(detail.startTime),
    newEndTime: toLocalInputDateTime(detail.endTime),
    reason: '',
    notifyUsers: true
  })
  rescheduleDialogVisible.value = true
}

const saveReschedule = async () => {
  const detail = occurrenceDetail.value
  if (!detail) return
  if (!rescheduleForm.newVenueId || !rescheduleForm.newStartTime || !rescheduleForm.newEndTime) {
    ElMessage.warning('请补齐改期后的场地和时间')
    return
  }
  try {
    await http.patch(`/admin/activity-occurrences/${detail.occurrenceId}/reschedule`, {
      newVenueId: rescheduleForm.newVenueId,
      newStartTime: rescheduleForm.newStartTime,
      newEndTime: rescheduleForm.newEndTime,
      reason: rescheduleForm.reason,
      notifyUsers: rescheduleForm.notifyUsers,
      clientRequestId: buildRequestId('reschedule')
    })
    ElMessage.success('场次已改期')
    rescheduleDialogVisible.value = false
    occurrenceDrawerVisible.value = false
    await loadBoard()
  } catch (error) {
    showActionError(error, '场次改期失败')
  }
}

const cancelOccurrence = async () => {
  const detail = occurrenceDetail.value
  if (!detail) return
  let value = ''
  try {
    const result = await ElMessageBox.prompt('请输入取消原因', '取消场次', {
      confirmButtonText: '确认取消',
      cancelButtonText: '返回',
      inputPlaceholder: '例如：场地维护、讲师请假'
    })
    value = result.value
  } catch (_) {
    return
  }
  try {
    await http.patch(`/admin/activity-occurrences/${detail.occurrenceId}/cancel`, {
      cancelReason: value || '运营手动取消',
      notifyUsers: true,
      clientRequestId: buildRequestId('cancel')
    })
    ElMessage.success('场次已取消')
    occurrenceDrawerVisible.value = false
    await loadBoard()
  } catch (error) {
    showActionError(error, '场次取消失败')
  }
}

const openReplace = () => {
  const detail = occurrenceDetail.value
  if (!detail) return
  Object.assign(replaceForm, {
    templateId: detail.templateId,
    title: `${detail.title || ''}（替换）`,
    venueId: detail.venueId,
    startTime: toLocalInputDateTime(detail.startTime),
    endTime: toLocalInputDateTime(detail.endTime),
    capacityTotal: detail.capacityTotal || 30,
    reason: '运营替换场次',
    notifyUsers: true
  })
  replaceDialogVisible.value = true
}

const saveReplace = async () => {
  const detail = occurrenceDetail.value
  if (!detail) return
  if (!replaceForm.templateId || !replaceForm.venueId || !replaceForm.startTime || !replaceForm.endTime) {
    ElMessage.warning('请补齐替换场次信息')
    return
  }
  if (!replaceForm.reason?.trim()) {
    ElMessage.warning('请输入替换原因')
    return
  }
  try {
    await http.post(`/admin/activity-occurrences/${detail.occurrenceId}/replace`, {
      replacementMode: 'CANCEL_OLD_AND_CREATE_NEW',
      reason: replaceForm.reason.trim(),
      notifyUsers: replaceForm.notifyUsers,
      clientRequestId: buildRequestId('replace'),
      newOccurrence: {
        templateId: replaceForm.templateId,
        title: replaceForm.title,
        venueId: replaceForm.venueId,
        startTime: replaceForm.startTime,
        endTime: replaceForm.endTime,
        capacityTotal: replaceForm.capacityTotal
      }
    })
    ElMessage.success('替换场次已生成')
    replaceDialogVisible.value = false
    occurrenceDrawerVisible.value = false
    await loadBoard()
  } catch (error) {
    showActionError(error, '替换场次失败')
  }
}

const newTemplate = () => {
  Object.assign(templateForm, {
    id: null,
    templateCode: `TT_${Date.now().toString().slice(-6)}`,
    templateName: '新课程表模板',
    status: 'ENABLED',
    description: '',
    updatedAt: null,
    slots: defaultSlots.map((slot, index) => ({
      periodName: slot.periodName,
      slotName: slot.slotName,
      startClock: slot.startClock,
      endClock: slot.endClock,
      sortOrder: index + 1,
      status: 'ENABLED'
    }))
  })
  goPanel('templates')
}

const selectTemplate = (template) => {
  Object.assign(templateForm, {
    id: template.id,
    templateCode: template.templateCode,
    templateName: template.templateName,
    status: template.status || 'ENABLED',
    description: template.description || '',
    updatedAt: template.updatedAt,
    slots: (template.slots || []).map((slot, index) => ({
      id: slot.id,
      periodName: slot.periodName || '上午',
      slotName: slot.slotName || `第${index + 1}节`,
      startClock: normalizeClock(slot.startClock),
      endClock: normalizeClock(slot.endClock),
      sortOrder: slot.sortOrder || index + 1,
      status: slot.status || 'ENABLED'
    }))
  })
}

const addSlot = (periodName = '上午') => {
  const next = templateForm.slots.length + 1
  templateForm.slots.push({
    periodName,
    slotName: `第${next}节`,
    startClock: '09:00:00',
    endClock: '10:00:00',
    sortOrder: next,
    status: 'ENABLED'
  })
}

const removeSlot = (index) => {
  if (templateForm.slots.length <= 1) {
    ElMessage.warning('课程表模板至少保留一个时段')
    return
  }
  templateForm.slots.splice(index, 1)
  templateForm.slots.forEach((slot, idx) => {
    slot.sortOrder = idx + 1
  })
}

const saveTemplate = async () => {
  if (!templateForm.templateCode || !templateForm.templateName) {
    ElMessage.warning('请填写模板编码和名称')
    return
  }
  if (!templateForm.slots.length) {
    ElMessage.warning('请至少配置一个时段')
    return
  }
  const payload = {
    templateCode: templateForm.templateCode,
    templateName: templateForm.templateName,
    status: templateForm.status,
    description: templateForm.description,
    slots: templateForm.slots.map((slot, index) => ({
      periodName: slot.periodName,
      slotName: slot.slotName,
      startClock: normalizeClock(slot.startClock),
      endClock: normalizeClock(slot.endClock),
      sortOrder: index + 1,
      status: slot.status || 'ENABLED'
    }))
  }
  templateLoading.value = true
  try {
    const res = templateForm.id
      ? await http.put(`/admin/activity-timetable-templates/${templateForm.id}`, payload)
      : await http.post('/admin/activity-timetable-templates', payload)
    ElMessage.success(templateForm.id ? '课程表模板已更新' : '课程表模板已创建')
    await loadTimetableTemplates()
    selectTemplate(res.data)
    selectedTimetableTemplateId.value = res.data.id
    recurringForm.timetableTemplateId = recurringForm.timetableTemplateId || res.data.id
  } catch (error) {
    showActionError(error, templateForm.id ? '课程表模板更新失败' : '课程表模板创建失败')
  } finally {
    templateLoading.value = false
  }
}

const deleteTemplate = async (template) => {
  try {
    await ElMessageBox.confirm(`确认删除课程表模板「${template.templateName}」？`, '删除确认', {
      confirmButtonText: '删除',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch (_) {
    return
  }
  try {
    await http.delete(`/admin/activity-timetable-templates/${template.id}`)
    ElMessage.success('课程表模板已删除')
    await loadTimetableTemplates()
    if (timetableTemplates.value[0]) {
      selectTemplate(timetableTemplates.value[0])
      selectedTimetableTemplateId.value = timetableTemplates.value[0].id
    } else {
      newTemplate()
    }
  } catch (error) {
    showActionError(error, '课程表模板删除失败')
  }
}

const checkRecurringConflict = async () => {
  const payload = buildRecurringPayload()
  if (!payload) return
  conflictChecking.value = true
  try {
    const res = await http.post('/admin/activity-plans/conflict-check', {
      mode: 'RECURRING',
      ...payload
    })
    conflictResult.value = res.data
    conflictDrawerVisible.value = true
  } catch (error) {
    showActionError(error, '冲突检查失败')
  } finally {
    conflictChecking.value = false
  }
}

const saveRecurring = async (publishStatus = 'PUBLISHED') => {
  const payload = buildRecurringPayload()
  if (!payload) return
  recurringSaving.value = true
  try {
    const res = await http.post('/admin/activity-plans/recurring', {
      ...payload,
      publishStatus,
      skipConflicts: recurringForm.skipConflicts,
      clientRequestId: buildRequestId('recurring')
    })
    ElMessage.success(`长期课程已${publishStatus === 'DRAFT' ? '保存草稿' : '发布'}，生成 ${res.data.generatedCount || 0} 个场次`)
    goPanel('workspace')
    selectedVenueId.value = payload.venueId
    selectedTimetableTemplateId.value = payload.timetableTemplateId
    await loadBoard()
  } catch (error) {
    showActionError(error, publishStatus === 'DRAFT' ? '长期课程草稿保存失败' : '长期课程发布失败')
  } finally {
    recurringSaving.value = false
  }
}

const buildRecurringPayload = () => {
  if (!recurringForm.templateId || !recurringForm.venueId || !recurringForm.timetableTemplateId || !recurringForm.timetableSlotId) {
    ElMessage.warning('请补齐活动模板、场地、课程表模板和上课时段')
    return null
  }
  if (!recurringForm.startDate || !recurringForm.endDate || !recurringForm.daysOfWeek.length) {
    ElMessage.warning('请补齐课程周期和上课星期')
    return null
  }
  return {
    templateId: recurringForm.templateId,
    title: recurringForm.title,
    venueId: recurringForm.venueId,
    timetableTemplateId: recurringForm.timetableTemplateId,
    timetableSlotId: recurringForm.timetableSlotId,
    startDate: recurringForm.startDate,
    endDate: recurringForm.endDate,
    daysOfWeek: recurringForm.daysOfWeek,
    capacityTotal: recurringForm.capacityTotal,
    allowWaiting: recurringForm.allowWaiting,
    instructorName: recurringForm.instructorName,
    organizerName: recurringForm.organizerName,
    notice: recurringForm.notice,
    remark: recurringForm.remark
  }
}

const resetRecurring = () => {
  Object.assign(recurringForm, {
    templateId: activityTemplates.value[0]?.id || null,
    title: '',
    venueId: filteredVenues.value[0]?.id || venues.value[0]?.id || null,
    instructorName: '',
    organizerName: '',
    capacityTotal: 30,
    allowWaiting: 1,
    startDate: formatDate(new Date()),
    endDate: formatDate(addDays(new Date(), 28)),
    daysOfWeek: [1],
    timetableTemplateId: timetableTemplates.value[0]?.id || null,
    timetableSlotId: timetableTemplates.value[0]?.slots?.[0]?.id || null,
    publishStatus: 'PUBLISHED',
    notice: '',
    remark: '',
    skipConflicts: false
  })
}

const itemsForCell = (date, slot) => {
  const day = selectedVenueRow.value?.days?.find((row) => row.date === date)
  if (!day?.items?.length) return []
  return day.items.filter((item) => overlapsSlot(item, slot))
}

const overlapsSlot = (item, slot) => {
  const itemStart = timeOf(item.startTime)
  const itemEnd = timeOf(item.endTime)
  const slotStart = normalizeClock(slot.startClock)
  const slotEnd = normalizeClock(slot.endClock)
  if (!itemStart || !itemEnd) return false
  return itemStart < slotEnd && itemEnd > slotStart
}

const itemClass = (item) => {
  if (item.itemType === 'BLOCK' || item.blockId) return 'is-block'
  if (item.status === 'CANCELLED') return 'is-cancelled'
  if (item.status === 'FULL') return 'is-full'
  return item.planType === 'RECURRING' || item.sourceType === 'RECURRING' ? 'is-recurring' : 'is-oneoff'
}

const statusText = (status) => {
  const map = {
    DRAFT: '草稿',
    PUBLISHED: '已发布',
    FULL: '已满',
    CANCELLED: '已取消',
    FINISHED: '已结束',
    LOCKED: '锁定',
    ENABLED: '启用',
    DISABLED: '停用'
  }
  return map[status] || status || '-'
}

const sourceText = (item) => {
  const type = item.planType || item.sourceType
  if (type === 'RECURRING') return '长期'
  if (type === 'ONE_OFF') return '短期'
  return item.blockId ? '封场' : '场次'
}

const tagType = (status) => {
  if (status === 'PUBLISHED' || status === 'ENABLED') return 'success'
  if (status === 'FULL') return 'warning'
  if (status === 'CANCELLED' || status === 'DISABLED') return 'danger'
  return 'info'
}

const activityTemplateName = (id) => activityTemplates.value.find((item) => item.id === id)?.name || '-'
const venueName = (id) => formatVenue(venues.value.find((item) => item.id === id))

const formatVenue = (venue) => {
  if (!venue) return '-'
  return [venue.buildingName, venue.floorLabel || venue.floorNo, venue.roomNo, venue.name].filter(Boolean).join(' · ')
}

const formatClockRange = (start, end) => `${shortClock(start)}-${shortClock(end)}`
const shortClock = (value) => normalizeClock(value).slice(0, 5) || '--:--'

const formatDateTime = (value) => {
  if (!value) return '-'
  if (Array.isArray(value)) {
    if (value.length >= 5) {
      const [year, month, day, hour = 0, minute = 0] = value
      return `${String(year).padStart(4, '0')}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')} ${String(hour).padStart(2, '0')}:${String(minute).padStart(2, '0')}`
    }
    if (value.length >= 3) {
      const [year, month, day] = value
      return `${String(year).padStart(4, '0')}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')}`
    }
  }
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return String(value).replace('T', ' ').slice(0, 16)
  return `${formatDate(date)} ${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`
}

const toLocalInputDateTime = (value) => {
  if (!value) return ''
  if (Array.isArray(value) && value.length >= 5) {
    const [year, month, day, hour = 0, minute = 0, second = 0] = value
    return `${String(year).padStart(4, '0')}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')}T${String(hour).padStart(2, '0')}:${String(minute).padStart(2, '0')}:${String(second).padStart(2, '0')}`
  }
  return String(value).replace(' ', 'T').slice(0, 19)
}

const normalizeClock = (value) => {
  if (!value) return ''
  if (Array.isArray(value)) {
    const timeParts = value.length >= 5 ? value.slice(3, 6) : value.slice(0, 3)
    return `${String(timeParts[0] || 0).padStart(2, '0')}:${String(timeParts[1] || 0).padStart(2, '0')}:${String(timeParts[2] || 0).padStart(2, '0')}`
  }
  let text = String(value).trim()
  if (text.includes('T')) {
    text = text.split('T')[1] || text
  } else if (text.includes(' ')) {
    text = text.split(' ')[1] || text
  }
  return text.length === 5 ? `${text}:00` : text.slice(0, 8)
}

const timeOf = (value) => {
  if (!value) return ''
  return normalizeClock(value)
}

const groupSlots = (slots) => {
  const result = []
  slots.forEach((slot, index) => {
    const name = slot.periodName || '未分组'
    let group = result.find((item) => item.name === name)
    if (!group) {
      group = { name, slots: [] }
      result.push(group)
    }
    group.slots.push({ ...slot, originalIndex: index })
  })
  return result
}

const normalizeRecords = (data) => {
  if (Array.isArray(data)) return data
  if (Array.isArray(data?.records)) return data.records
  return []
}

const buildDayMeta = (date) => {
  const weekday = date.getDay() || 7
  const week = weekdayOptions.find((item) => item.value === weekday)
  return {
    value: formatDate(date),
    weekday,
    label: `周${week?.short || ''}`,
    monthDay: `${String(date.getMonth() + 1).padStart(2, '0')}/${String(date.getDate()).padStart(2, '0')}`,
    isToday: formatDate(date) === formatDate(new Date())
  }
}

const getWeekStart = (dateValue) => {
  const date = parseDate(dateValue)
  const day = date.getDay() || 7
  return formatDate(addDays(date, 1 - day))
}

function parseDate(value) {
  if (value instanceof Date) return new Date(value.getFullYear(), value.getMonth(), value.getDate())
  const [year, month, day] = String(value).split('-').map(Number)
  return new Date(year, month - 1, day)
}

function addDays(date, days) {
  const next = new Date(date)
  next.setDate(next.getDate() + days)
  return next
}

function formatDate(date) {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}

const buildRequestId = (prefix) => `${prefix}-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`

const showActionError = (error, fallbackMessage) => {
  ElMessage.error(error?.message || error?.responsePayload?.message || fallbackMessage)
}

onMounted(loadInitial)
</script>

<template>
  <div v-loading="pageLoading" class="activity-schedule-page">
    <section class="module-head compact">
      <div>
        <h2>{{ activePanel === 'workspace' ? '排课工作台' : activePanel === 'templates' ? '课程表管理' : '新增长期课程' }}</h2>
      </div>
      <div class="head-actions">
        <el-button :icon="Tickets" @click="newTemplate">新建课程表模板</el-button>
        <el-button type="primary" :icon="CirclePlus" @click="goPanel('recurring')">新增长期课程</el-button>
      </div>
    </section>

    <section v-show="activePanel === 'workspace'" class="workspace-panel">
      <div class="schedule-filter-bar">
        <header class="schedule-map-head">
          <div class="schedule-map-title">
            <span class="schedule-map-icon">
              <el-icon><OfficeBuilding /></el-icon>
            </span>
            <div>
              <h3>排课地图</h3>
              <p>{{ scheduleMapSubtitle }}</p>
            </div>
          </div>

          <div class="schedule-map-actions">
            <el-select v-model="selectedBuildingId" filterable placeholder="楼栋" class="building-select">
              <el-option
                v-for="building in buildingOptions"
                :key="building.id"
                :label="building.buildingName || building.buildingCode || ('楼栋' + building.id)"
                :value="building.id"
              />
            </el-select>
            <div class="view-switch" aria-label="切换视图">
              <button :class="{ active: viewMode === 'week' }" type="button" title="周视图" @click="viewMode = 'week'; onViewModeChange()">
                <el-icon><Grid /></el-icon>
              </button>
              <button :class="{ active: viewMode === 'day' }" type="button" title="日视图" @click="viewMode = 'day'; onViewModeChange()">
                <el-icon><List /></el-icon>
              </button>
            </div>
            <el-button class="schedule-ghost-button" :icon="Tickets" @click="newTemplate">课程表模板</el-button>
            <el-button class="schedule-dark-button" :icon="CirclePlus" @click="goPanel('recurring')">新增长期课程</el-button>
          </div>
        </header>

        <section class="schedule-map-filter">
          <el-input
            v-model="scheduleKeyword"
            :prefix-icon="Search"
            clearable
            placeholder="搜索场地名称或编号..."
          />
          <el-select v-model="selectedFloorNo" placeholder="全部楼层" clearable class="filter-floor">
            <el-option
              v-for="floor in floorOptions"
              :key="String(floor.floorNo ?? 'unknown')"
              :label="floor.floorLabel"
              :value="floor.floorNo"
            />
          </el-select>
          <el-select v-model="selectedVenueType" placeholder="全部类型" clearable class="filter-type">
            <el-option v-for="type in venueTypeOptions" :key="type" :label="type" :value="type" />
          </el-select>
          <el-select v-model="selectedVenueId" filterable placeholder="选择场地" class="filter-venue">
            <el-option
              v-for="venue in filteredVenues"
              :key="venue.id"
              :label="[venue.roomNo, venue.name].filter(Boolean).join(' · ') || venue.name"
              :value="venue.id"
            />
          </el-select>
          <el-select v-model="selectedTimetableTemplateId" filterable placeholder="课程表模板" class="filter-template">
            <el-option
              v-for="template in timetableTemplates"
              :key="template.id"
              :label="template.templateName"
              :value="template.id"
            />
          </el-select>
          <div class="status-pill-group schedule-pill-group">
            <button
              v-for="item in scheduleMetricFilters"
              :key="item.key"
              class="status-filter-pill"
              :class="[item.className, { active: activeScheduleMetric === item.key }]"
              type="button"
              @click="activeScheduleMetric = item.key"
            >
              <el-icon v-if="item.icon"><Search /></el-icon>
              {{ item.label }} ({{ item.count }})
            </button>
          </div>
        </section>

        <section class="schedule-status-strip">
          <button
            v-for="item in scheduleMetricFilters"
            :key="`metric-${item.key}`"
            class="schedule-status-metric"
            :class="[item.className, { active: activeScheduleMetric === item.key }]"
            type="button"
            @click="activeScheduleMetric = item.key"
          >
            <span class="metric-color" />
            <span>{{ item.label }}</span>
            <strong>{{ item.count }}</strong>
          </button>
        </section>

        <section class="schedule-map-summary">
          <span>容量 {{ scheduleCapacityText }}</span>
          <span>楼层 {{ floorCountText }}</span>
          <span>{{ selectedFloorLabel }}</span>
          <span>{{ boardDateRangeLabel }}</span>
          <el-switch v-model="includeCancelled" active-text="含取消" />
          <button type="button" @click="loadBoard">
            <el-icon><Refresh /></el-icon>
            刷新
          </button>
        </section>

        <div class="date-cluster">
          <el-button :icon="ArrowLeft" plain @click="changeDate(-1)">{{ viewMode === 'week' ? '上一周' : '前一天' }}</el-button>
          <el-button :icon="Calendar" plain @click="goToday">今天</el-button>
          <el-button plain @click="changeDate(1)">
            {{ viewMode === 'week' ? '下一周' : '后一天' }}
            <el-icon class="icon-right"><ArrowRight /></el-icon>
          </el-button>
          <el-date-picker v-model="selectedDate" type="date" value-format="YYYY-MM-DD" placeholder="选择日期" />
        </div>
      </div>

      <div class="board-context">
        <div>
          <strong>{{ selectedVenue ? formatVenue(selectedVenue) : '请选择场地' }}</strong>
          <span>{{ boardDateRangeLabel }}</span>
        </div>
        <div class="legend">
          <span><i class="legend-dot recurring"></i>长期课程</span>
          <span><i class="legend-dot oneoff"></i>短期活动</span>
          <span><i class="legend-dot block"></i>封场</span>
          <span><i class="legend-dot empty"></i>可创建</span>
        </div>
      </div>

      <div v-loading="boardLoading" class="schedule-board" :class="{ 'is-day': viewMode === 'day' }">
        <div class="board-grid board-header" :style="{ '--day-count': visibleDays.length }">
          <div class="slot-head">时段</div>
          <div v-for="day in visibleDays" :key="day.value" class="day-head" :class="{ today: day.isToday }">
            <span>{{ day.label }}</span>
            <strong>{{ day.monthDay }}</strong>
          </div>
        </div>

        <template v-if="activeVenueId && boardSlots.length">
          <div
            v-for="slot in boardSlots"
            :key="slot.id"
            class="board-grid slot-row"
            :style="{ '--day-count': visibleDays.length }"
          >
            <div class="slot-label">
              <span>{{ slot.periodName }}</span>
              <strong>{{ slot.slotName }}</strong>
              <em>{{ formatClockRange(slot.startClock, slot.endClock) }}</em>
            </div>
            <div v-for="day in visibleDays" :key="`${day.value}-${slot.id}`" class="slot-cell">
              <template v-if="itemsForCell(day.value, slot).length">
                <button
                  v-for="item in itemsForCell(day.value, slot)"
                  :key="item.occurrenceId || item.blockId"
                  type="button"
                  class="schedule-item"
                  :class="itemClass(item)"
                  @click="openOccurrence(item)"
                >
                  <span class="item-top">
                    <b>{{ sourceText(item) }}</b>
                    <span v-if="item.occurrenceId" class="capacity-chip">{{ item.capacityBooked || 0 }}/{{ item.capacityTotal || '-' }}</span>
                  </span>
                  <strong>{{ item.title || item.blockReason || '封场' }}</strong>
                </button>
              </template>
              <button v-else type="button" class="empty-cell" @click="openOneOffDialog(day, slot)">
                <el-icon><CirclePlus /></el-icon>
                <span>创建短期</span>
              </button>
            </div>
          </div>
        </template>

        <el-empty v-else description="请选择场地和课程表模板后查看课表" />
      </div>
    </section>

    <section v-show="activePanel === 'templates'" class="template-manager">
      <aside class="template-list">
        <div class="section-title">
          <div>
            <h3>课程表管理</h3>
            <p>模板只维护每日通用时段，不绑定活动内容。</p>
          </div>
          <el-button type="primary" :icon="CirclePlus" @click="newTemplate">新建</el-button>
        </div>
        <div class="list-filter">
          <el-input v-model="templateFilter.keyword" :prefix-icon="Search" clearable placeholder="搜索模板" @keyup.enter="loadTimetableTemplates" />
          <el-select v-model="templateFilter.status" clearable placeholder="状态" @change="loadTimetableTemplates">
            <el-option label="启用" value="ENABLED" />
            <el-option label="停用" value="DISABLED" />
          </el-select>
        </div>
        <div v-loading="templateLoading" class="template-list-body">
          <button
            v-for="template in timetableTemplates"
            :key="template.id"
            type="button"
            class="template-row"
            :class="{ active: templateForm.id === template.id }"
            @click="selectTemplate(template)"
          >
            <span>
              <strong>{{ template.templateName }}</strong>
              <em>{{ template.templateCode }}</em>
            </span>
            <span class="row-side">
              <el-tag size="small" :type="tagType(template.status)">{{ statusText(template.status) }}</el-tag>
              <b>{{ template.slotCount || template.slots?.length || 0 }} 节</b>
            </span>
          </button>
          <el-empty v-if="!timetableTemplates.length" description="暂无课程表模板" />
        </div>
      </aside>

      <main class="template-detail">
        <div class="section-title">
          <div>
            <h3>{{ templateForm.id ? '编辑课程表模板' : '新建课程表模板' }}</h3>
            <p>{{ templateForm.id ? `最近更新：${currentTemplateUpdatedAt}` : '第一版按每日通用时段配置。' }}</p>
          </div>
          <div class="detail-actions">
            <el-button v-if="templateForm.id" :icon="Delete" plain type="danger" @click="deleteTemplate(templateForm)">删除</el-button>
            <el-button :icon="Check" type="primary" :loading="templateLoading" @click="saveTemplate">保存模板</el-button>
          </div>
        </div>

        <el-form label-position="top" class="template-form">
          <div class="form-grid three">
            <el-form-item label="模板名称">
              <el-input v-model="templateForm.templateName" placeholder="例如：老干部中心标准课表" />
            </el-form-item>
            <el-form-item label="模板编码">
              <el-input v-model="templateForm.templateCode" placeholder="STD_DAY_6" />
            </el-form-item>
            <el-form-item label="状态">
              <el-select v-model="templateForm.status">
                <el-option label="启用" value="ENABLED" />
                <el-option label="停用" value="DISABLED" />
              </el-select>
            </el-form-item>
          </div>
          <el-form-item label="说明">
            <el-input v-model="templateForm.description" type="textarea" :rows="2" placeholder="说明此模板适用的楼栋、场馆或运营场景" />
          </el-form-item>
        </el-form>

        <div class="slot-config-head">
          <strong>时段配置</strong>
          <div>
            <el-button size="small" plain @click="addSlot('上午')">加上午</el-button>
            <el-button size="small" plain @click="addSlot('下午')">加下午</el-button>
            <el-button size="small" plain @click="addSlot('晚上')">加晚上</el-button>
          </div>
        </div>

        <div class="slot-groups">
          <section v-for="group in groupedTemplateSlots" :key="group.name" class="slot-group">
            <h4>{{ group.name }}</h4>
            <div class="slot-lines">
              <div v-for="slot in group.slots" :key="slot.originalIndex" class="slot-edit-line">
                <el-input v-model="templateForm.slots[slot.originalIndex].periodName" class="period-input" />
                <el-input v-model="templateForm.slots[slot.originalIndex].slotName" class="slot-name-input" />
                <el-time-picker
                  v-model="templateForm.slots[slot.originalIndex].startClock"
                  value-format="HH:mm:ss"
                  format="HH:mm"
                  placeholder="开始"
                />
                <span class="time-separator">至</span>
                <el-time-picker
                  v-model="templateForm.slots[slot.originalIndex].endClock"
                  value-format="HH:mm:ss"
                  format="HH:mm"
                  placeholder="结束"
                />
                <el-select v-model="templateForm.slots[slot.originalIndex].status" class="slot-status">
                  <el-option label="启用" value="ENABLED" />
                  <el-option label="停用" value="DISABLED" />
                </el-select>
                <el-button :icon="Delete" text type="danger" @click="removeSlot(slot.originalIndex)" />
              </div>
            </div>
          </section>
        </div>
      </main>
    </section>

    <section v-show="activePanel === 'recurring'" class="recurring-page">
      <main class="recurring-form-panel">
        <div class="section-title">
          <div>
            <h3>新增长期课程</h3>
            <p>活动模板负责内容和预约规则，上课时间从课程表模板时段中选择。</p>
          </div>
          <el-button plain @click="resetRecurring">重置</el-button>
        </div>

        <el-form label-position="top">
          <h4 class="form-chapter">基础信息</h4>
          <div class="form-grid two">
            <el-form-item label="活动模板">
              <el-select v-model="recurringForm.templateId" filterable placeholder="选择活动模板">
                <el-option v-for="template in activityTemplates" :key="template.id" :label="template.name" :value="template.id" />
              </el-select>
            </el-form-item>
            <el-form-item label="课程名称">
              <el-input v-model="recurringForm.title" placeholder="留空则使用活动模板名称" />
            </el-form-item>
            <el-form-item label="场地">
              <el-select v-model="recurringForm.venueId" filterable placeholder="选择场地">
                <el-option v-for="venue in venues" :key="venue.id" :label="formatVenue(venue)" :value="venue.id" />
              </el-select>
            </el-form-item>
            <el-form-item label="讲师 / 负责人">
              <div class="form-grid two compact">
                <el-input v-model="recurringForm.instructorName" placeholder="讲师" />
                <el-input v-model="recurringForm.organizerName" placeholder="负责人" />
              </div>
            </el-form-item>
            <el-form-item label="容量">
              <el-input-number v-model="recurringForm.capacityTotal" :min="1" :max="10000" />
            </el-form-item>
            <el-form-item label="候补">
              <el-switch v-model="recurringForm.allowWaiting" :active-value="1" :inactive-value="0" active-text="允许候补" />
            </el-form-item>
          </div>

          <h4 class="form-chapter">课程周期</h4>
          <div class="form-grid two">
            <el-form-item label="开始日期">
              <el-date-picker v-model="recurringForm.startDate" type="date" value-format="YYYY-MM-DD" />
            </el-form-item>
            <el-form-item label="结束日期">
              <el-date-picker v-model="recurringForm.endDate" type="date" value-format="YYYY-MM-DD" />
            </el-form-item>
            <el-form-item label="上课星期" class="week-checks">
              <el-checkbox-group v-model="recurringForm.daysOfWeek">
                <el-checkbox-button v-for="day in weekdayOptions" :key="day.value" :label="day.value">
                  {{ day.label }}
                </el-checkbox-button>
              </el-checkbox-group>
            </el-form-item>
            <el-form-item label="课程表模板">
              <el-select v-model="recurringForm.timetableTemplateId" filterable placeholder="选择课程表模板">
                <el-option v-for="template in timetableTemplates" :key="template.id" :label="template.templateName" :value="template.id" />
              </el-select>
            </el-form-item>
          </div>

          <el-form-item label="上课时段">
            <div class="slot-choice-list">
              <button
                v-for="slot in recurringSlots"
                :key="slot.id"
                type="button"
                class="slot-choice"
                :class="{ active: recurringForm.timetableSlotId === slot.id }"
                @click="recurringForm.timetableSlotId = slot.id"
              >
                <span>{{ slot.periodName }} 路 {{ slot.slotName }}</span>
                <strong>{{ formatClockRange(slot.startClock, slot.endClock) }}</strong>
              </button>
              <el-empty v-if="!recurringSlots.length" description="该模板暂无可用时段" />
            </div>
          </el-form-item>

          <div class="form-grid two">
            <el-form-item label="课程须知">
              <el-input v-model="recurringForm.notice" type="textarea" :rows="3" placeholder="选填，覆盖模板默认须知" />
            </el-form-item>
            <el-form-item label="排课备注">
              <el-input v-model="recurringForm.remark" type="textarea" :rows="3" placeholder="仅后台可见" />
            </el-form-item>
          </div>
        </el-form>
      </main>

      <aside class="recurring-preview">
        <div class="preview-card primary">
          <span>预计生成</span>
          <strong>{{ recurringPreviewDates.length }}</strong>
          <em>个场次</em>
        </div>

        <div class="preview-block">
          <h4>排课摘要</h4>
          <dl>
            <dt>活动模板</dt>
            <dd>{{ activityTemplateName(recurringForm.templateId) }}</dd>
            <dt>场地</dt>
            <dd>{{ venueName(recurringForm.venueId) }}</dd>
            <dt>课程表</dt>
            <dd>{{ selectedRecurringTemplate?.templateName || '-' }}</dd>
            <dt>时段</dt>
            <dd>{{ selectedSlotForRecurring ? `${selectedSlotForRecurring.slotName} ${formatClockRange(selectedSlotForRecurring.startClock, selectedSlotForRecurring.endClock)}` : '-' }}</dd>
          </dl>
        </div>

        <div class="preview-block">
          <h4>命中日期</h4>
          <div class="date-pills">
            <span v-for="date in recurringPreviewDates.slice(0, 18)" :key="date">{{ date.slice(5) }}</span>
            <em v-if="recurringPreviewDates.length > 18">+{{ recurringPreviewDates.length - 18 }}</em>
          </div>
        </div>

        <div v-if="conflictResult.previewCount || conflictResult.conflictCount" class="preview-block conflict-state">
          <h4>最近一次冲突检查</h4>
          <div class="conflict-meters">
            <span><b>{{ conflictResult.previewCount }}</b> 预览</span>
            <span :class="{ danger: conflictResult.conflictCount }"><b>{{ conflictResult.conflictCount }}</b> 冲突</span>
          </div>
          <el-switch v-model="recurringForm.skipConflicts" active-text="发布时跳过冲突日期" />
        </div>

        <div class="preview-actions">
          <el-button :icon="Search" :loading="conflictChecking" @click="checkRecurringConflict">冲突检查</el-button>
          <el-button :loading="recurringSaving" @click="saveRecurring('DRAFT')">保存草稿</el-button>
          <el-button type="primary" :loading="recurringSaving" @click="saveRecurring('PUBLISHED')">发布课程</el-button>
        </div>
      </aside>
    </section>

    <el-dialog
      v-model="oneOffDialogVisible"
      title="创建短期活动"
      width="min(680px, calc(100vw - 32px))"
      append-to-body
      lock-scroll
      modal-class="activity-modal-mask"
      class="activity-oneoff-dialog"
    >
      <el-form label-position="top" class="oneoff-form">
        <div class="slot-summary oneoff-summary">
          <span class="summary-venue">{{ selectedVenue ? formatVenue(selectedVenue) : '-' }}</span>
          <strong>{{ oneOffForm.date }} {{ oneOffForm.slotName }}</strong>
          <em>{{ formatClockRange(oneOffForm.startClock, oneOffForm.endClock) }}</em>
        </div>
        <div class="form-grid two">
          <el-form-item label="活动模板">
            <el-select v-model="oneOffForm.templateId" filterable placeholder="选择活动模板">
              <el-option v-for="template in activityTemplates" :key="template.id" :label="template.name" :value="template.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="活动名称">
            <el-input v-model="oneOffForm.title" placeholder="留空则使用活动模板名称" />
          </el-form-item>
          <el-form-item label="开始时间">
            <el-time-picker v-model="oneOffForm.startClock" value-format="HH:mm:ss" format="HH:mm" />
          </el-form-item>
          <el-form-item label="结束时间">
            <el-time-picker v-model="oneOffForm.endClock" value-format="HH:mm:ss" format="HH:mm" />
          </el-form-item>
          <el-form-item label="讲师">
            <el-input v-model="oneOffForm.instructorName" />
          </el-form-item>
          <el-form-item label="容量">
            <el-input-number v-model="oneOffForm.capacityTotal" :min="1" :max="10000" />
          </el-form-item>
        </div>
        <el-form-item label="备注">
          <el-input v-model="oneOffForm.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="oneOffDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="oneOffSaving" @click="saveOneOff">创建并发布</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="occurrenceDrawerVisible" title="场次详情" size="420px" append-to-body lock-scroll modal-class="activity-modal-mask">
      <div v-loading="occurrenceLoading" class="occurrence-detail">
        <template v-if="occurrenceDetail">
          <div class="detail-title">
            <span>
              <strong>{{ occurrenceDetail.title }}</strong>
              <em>{{ occurrenceDetail.occurrenceCode }}</em>
            </span>
            <el-tag :type="tagType(occurrenceDetail.status)">{{ statusText(occurrenceDetail.status) }}</el-tag>
          </div>

          <div class="detail-timebar">
            <b>{{ formatDateTime(occurrenceDetail.startTime) }}</b>
            <span>{{ formatClockRange(occurrenceDetail.startTime, occurrenceDetail.endTime) }}</span>
            <em>{{ occurrenceDetail.venueName }}</em>
          </div>

          <div class="metrics">
            <span><b>{{ occurrenceDetail.capacityTotal || 0 }}</b>总名额</span>
            <span><b>{{ occurrenceDetail.capacityBooked || 0 }}</b>已预约</span>
            <span><b>{{ occurrenceDetail.remainingCapacity || 0 }}</b>剩余</span>
            <span><b>{{ occurrenceDetail.waitingCount || 0 }}</b>候补</span>
          </div>

          <dl class="detail-list">
            <dt>来源</dt>
            <dd>{{ occurrenceDetail.planType === 'RECURRING' ? '长期课程' : '短期活动' }}</dd>
            <dt>活动模板</dt>
            <dd>{{ occurrenceDetail.templateName || '-' }}</dd>
            <dt>课程表时段</dt>
            <dd>{{ occurrenceDetail.timetableSlotName || '自定义时间' }}</dd>
            <dt>讲师 / 负责人</dt>
            <dd>{{ occurrenceDetail.instructorName || '-' }} / {{ occurrenceDetail.organizerName || '-' }}</dd>
            <dt>预约规则</dt>
            <dd>{{ occurrenceDetail.bookingRuleName || '使用模板默认规则' }}</dd>
          </dl>

          <div class="detail-actions">
            <el-button :icon="List" @click="openBookings">预约名单</el-button>
            <el-button :icon="Edit" @click="openReschedule">改期</el-button>
            <el-button @click="openReplace">替换场次</el-button>
            <el-button class="cancel-action" type="danger" plain @click="cancelOccurrence">取消场次</el-button>
          </div>
        </template>
        <el-empty v-else description="请选择场次" />
      </div>
    </el-drawer>

    <el-drawer v-model="bookingDrawerVisible" title="预约名单" size="560px" append-to-body lock-scroll modal-class="activity-modal-mask">
      <div class="booking-filter">
        <el-input v-model="bookingQuery.keyword" clearable placeholder="搜索姓名/手机号" @keyup.enter="loadBookings" />
        <el-select v-model="bookingQuery.bookingStatus" clearable placeholder="状态" @change="loadBookings">
          <el-option label="已预约" value="BOOKED" />
          <el-option label="候补" value="WAITING" />
          <el-option label="已取消" value="CANCELLED" />
        </el-select>
        <el-button :icon="Search" @click="loadBookings">查询</el-button>
      </div>
      <el-table :data="bookings.records" v-loading="bookingLoading">
        <el-table-column prop="userName" label="姓名" min-width="100" />
        <el-table-column prop="userMobile" label="手机号" min-width="130" />
        <el-table-column prop="bookingStatus" label="状态" width="100" />
        <el-table-column prop="createdAt" label="预约时间" min-width="150">
          <template #default="{ row }">{{ formatDateTime(row.bookedAt) }}</template>
        </el-table-column>
      </el-table>
      <el-pagination
        v-model:current-page="bookingQuery.page"
        :page-size="bookingQuery.size"
        :total="bookings.total"
        layout="prev, pager, next, total"
        @current-change="loadBookings"
      />
    </el-drawer>

    <el-dialog v-model="rescheduleDialogVisible" title="改期" width="620px" append-to-body lock-scroll modal-class="activity-modal-mask">
      <el-form label-position="top">
        <el-form-item label="新场地">
          <el-select v-model="rescheduleForm.newVenueId" filterable>
            <el-option v-for="venue in venues" :key="venue.id" :label="formatVenue(venue)" :value="venue.id" />
          </el-select>
        </el-form-item>
        <div class="form-grid two">
          <el-form-item label="新开始时间">
            <el-date-picker v-model="rescheduleForm.newStartTime" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" />
          </el-form-item>
          <el-form-item label="新结束时间">
            <el-date-picker v-model="rescheduleForm.newEndTime" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" />
          </el-form-item>
        </div>
        <el-form-item label="原因">
          <el-input v-model="rescheduleForm.reason" type="textarea" :rows="2" />
        </el-form-item>
        <el-switch v-model="rescheduleForm.notifyUsers" active-text="通知已预约用户" />
      </el-form>
      <template #footer>
        <el-button @click="rescheduleDialogVisible = false">取消</el-button>
        <el-button type="primary" @click="saveReschedule">确认改期</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="replaceDialogVisible" title="替换场次" width="680px" append-to-body lock-scroll modal-class="activity-modal-mask">
      <el-form label-position="top">
        <div class="form-grid two">
          <el-form-item label="新活动模板">
            <el-select v-model="replaceForm.templateId" filterable>
              <el-option v-for="template in activityTemplates" :key="template.id" :label="template.name" :value="template.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="新场次名称">
            <el-input v-model="replaceForm.title" />
          </el-form-item>
          <el-form-item label="新场地">
            <el-select v-model="replaceForm.venueId" filterable>
              <el-option v-for="venue in venues" :key="venue.id" :label="formatVenue(venue)" :value="venue.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="容量">
            <el-input-number v-model="replaceForm.capacityTotal" :min="1" :max="10000" />
          </el-form-item>
          <el-form-item label="开始时间">
            <el-date-picker v-model="replaceForm.startTime" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" />
          </el-form-item>
          <el-form-item label="结束时间">
            <el-date-picker v-model="replaceForm.endTime" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" />
          </el-form-item>
        </div>
        <el-form-item label="替换原因">
          <el-input v-model="replaceForm.reason" type="textarea" :rows="2" />
        </el-form-item>
        <el-switch v-model="replaceForm.notifyUsers" active-text="迁移预约并通知用户" />
      </el-form>
      <template #footer>
        <el-button @click="replaceDialogVisible = false">取消</el-button>
        <el-button type="primary" @click="saveReplace">生成替换场次</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="conflictDrawerVisible" title="冲突检查结果" size="520px" append-to-body lock-scroll modal-class="activity-modal-mask">
      <div class="conflict-drawer">
        <div class="conflict-meters large">
          <span><b>{{ conflictResult.previewCount }}</b> 预计场次</span>
          <span :class="{ danger: conflictResult.conflictCount }"><b>{{ conflictResult.conflictCount }}</b> 冲突日期</span>
        </div>
        <div v-if="conflictResult.conflicts?.length" class="conflict-list">
          <div v-for="(item, index) in conflictResult.conflicts" :key="index" class="conflict-row">
            <strong>{{ item.conflictType }}</strong>
            <span>{{ formatDateTime(item.startTime) }} - {{ formatDateTime(item.endTime) }}</span>
            <em>{{ item.relatedOccurrenceTitle || item.relatedReason || '已有占用' }}</em>
          </div>
        </div>
        <el-empty v-else description="未发现冲突，可直接发布" />
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.activity-schedule-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
  min-width: 0;
  color: #16231f;
}

.module-head,
.workspace-panel,
.template-manager,
.recurring-page {
  background: #f8faf9;
  border: 1px solid #dfe8e4;
  border-radius: 8px;
}

.module-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 24px;
  padding: 18px 20px;
}

.module-head.compact {
  padding: 14px 18px;
}

.module-head h2,
.section-title h3 {
  margin: 0;
  color: #13241f;
  font-size: 22px;
  font-weight: 700;
}

.head-note,
.section-title p {
  margin: 6px 0 0;
  color: #687a73;
  font-size: 13px;
}

.head-actions,
.detail-actions,
.preview-actions,
.date-cluster {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.workspace-panel {
  padding: 16px;
}

.schedule-filter-bar {
  display: grid;
  gap: 18px;
  padding: 26px 30px 18px;
  margin-bottom: 16px;
  border: 1px solid rgba(226, 232, 240, .92);
  border-radius: 24px;
  background: rgba(255, 255, 255, .9);
  box-shadow: 0 18px 42px rgba(15, 23, 42, .07);
}

.schedule-map-head,
.schedule-map-filter,
.schedule-status-strip,
.schedule-map-summary {
  display: flex;
  align-items: center;
}

.schedule-map-head {
  justify-content: space-between;
  gap: 18px;
  flex-wrap: wrap;
}

.schedule-map-title {
  display: flex;
  align-items: center;
  gap: 18px;
  min-width: 0;
}

.schedule-map-icon {
  width: 42px;
  height: 42px;
  flex: 0 0 42px;
  border-radius: 16px;
  display: grid;
  place-items: center;
  color: #0f766e;
  background: #ccfbf1;
  font-size: 22px;
}

.schedule-map-title h3 {
  margin: 0;
  color: #0f172a;
  font-family: var(--oa-font-serif);
  font-size: 31px;
  line-height: 1.05;
  font-weight: 900;
  letter-spacing: 0;
}

.schedule-map-title p {
  margin: 8px 0 0;
  color: #64748b;
  font-size: 15px;
  font-weight: 750;
}

.schedule-map-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 12px;
  min-width: 0;
  flex: 0 1 auto;
  flex-wrap: wrap;
}

.building-select {
  width: 190px;
}

.view-switch {
  height: 40px;
  display: inline-flex;
  align-items: center;
  gap: 2px;
  border-radius: 999px;
  padding: 4px;
  background: #edf4fb;
}

.view-switch button {
  width: 32px;
  height: 32px;
  border: 0;
  border-radius: 50%;
  display: grid;
  place-items: center;
  color: #7890aa;
  background: transparent;
  cursor: pointer;
  transition: .18s ease;
}

.view-switch button.active {
  color: #0f172a;
  background: #ffffff;
  box-shadow: 0 4px 12px rgba(15, 23, 42, .14);
}

.schedule-dark-button.el-button {
  min-width: 128px;
  height: 40px;
  border: 0;
  border-radius: 999px;
  color: #fff;
  background: #071126;
  box-shadow: 0 12px 22px rgba(7, 17, 38, .18);
  font-weight: 800;
}

.schedule-ghost-button.el-button {
  height: 40px;
  border-radius: 999px;
  border-color: rgba(15, 118, 110, .18);
  color: #0f766e;
  background: rgba(240, 253, 250, .82);
  font-weight: 780;
}

.schedule-map-filter {
  gap: 16px;
  flex-wrap: wrap;
}

.schedule-map-filter .el-input {
  max-width: 420px;
  flex: 1 1 260px;
}

.schedule-map-filter .el-input__wrapper,
.schedule-map-filter .el-select__wrapper,
.building-select :deep(.el-select__wrapper) {
  min-height: 46px;
  border-radius: 18px;
  background: #f8fafc;
  box-shadow: inset 0 0 0 1px #e2e8f0;
}

.schedule-map-filter .el-select {
  width: 136px;
}

.schedule-map-filter .filter-venue {
  width: 240px;
}

.schedule-map-filter .filter-template {
  width: 190px;
}

.status-pill-group {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-left: auto;
}

.status-filter-pill {
  min-height: 40px;
  border: 0;
  border-radius: 999px;
  padding: 0 18px;
  display: inline-flex;
  align-items: center;
  gap: 7px;
  font-size: 14px;
  font-weight: 850;
  cursor: pointer;
  transition: transform .18s ease, box-shadow .18s ease;
}

.status-filter-pill:hover,
.schedule-status-metric:hover {
  transform: translateY(-2px);
}

.status-filter-pill.active {
  box-shadow: 0 10px 22px rgba(15, 23, 42, .12);
}

.status-filter-pill.is-open {
  color: #08796f;
  background: #bff8eb;
}

.status-filter-pill.is-using {
  color: #1555d5;
  background: #dbeafe;
}

.status-filter-pill.is-maintenance {
  color: #bc6400;
  background: #fff0bf;
}

.status-filter-pill.is-disabled {
  color: #d71920;
  background: #ffe0e0;
}

.schedule-status-strip {
  min-height: 108px;
  border: 1px solid #e2e8f0;
  border-radius: 24px;
  justify-content: space-between;
  gap: 20px;
  flex-wrap: wrap;
  background: linear-gradient(180deg, #fbfdff 0%, #f8fafc 100%);
  padding: 24px 36px;
}

.schedule-status-metric {
  min-width: 130px;
  border: 0;
  background: transparent;
  display: grid;
  grid-template-columns: 54px auto;
  grid-template-rows: auto auto;
  column-gap: 17px;
  text-align: left;
  cursor: pointer;
  color: #0f172a;
}

.schedule-status-metric .metric-color {
  grid-row: 1 / span 2;
  width: 48px;
  height: 48px;
  border-radius: 16px;
  box-shadow: 0 12px 18px rgba(15, 23, 42, .08);
}

.schedule-status-metric span:not(.metric-color) {
  align-self: end;
  color: #64748b;
  font-size: 15px;
  font-weight: 850;
}

.schedule-status-metric strong {
  align-self: start;
  color: #0f172a;
  font-family: var(--oa-font-number);
  font-size: 35px;
  line-height: 1;
  font-weight: 900;
}

.schedule-status-metric.is-open .metric-color,
.legend-dot.empty {
  background: #0aa195;
}

.schedule-status-metric.is-using .metric-color,
.legend-dot.recurring {
  background: #2563eb;
}

.schedule-status-metric.is-maintenance .metric-color,
.legend-dot.oneoff {
  background: #ed8b00;
}

.schedule-status-metric.is-disabled .metric-color,
.legend-dot.block {
  background: #ef1010;
}

.schedule-map-summary {
  gap: 16px;
  justify-content: flex-end;
  flex-wrap: wrap;
  color: #64748b;
  font-size: 13px;
  font-weight: 800;
}

.schedule-map-summary button {
  height: 30px;
  border: 0;
  border-radius: 999px;
  display: inline-flex;
  align-items: center;
  gap: 5px;
  color: #334155;
  background: #eef4f8;
  padding: 0 12px;
  cursor: pointer;
}

.date-cluster {
  justify-content: space-between;
  padding-top: 14px;
  border-top: 1px solid rgba(226, 232, 240, .82);
}

@media (min-width: 1440px) {
  .schedule-map-head,
  .schedule-map-filter,
  .schedule-status-strip,
  .schedule-map-summary {
    flex-wrap: nowrap;
  }

  .schedule-pill-group {
    flex-wrap: nowrap;
  }
}

.date-cluster .el-button {
  border-radius: 999px;
  font-weight: 780;
}

.icon-right {
  margin-left: 4px;
}

.board-context {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
  padding: 10px 12px;
  margin-bottom: 12px;
  border: 1px solid #e2ebe7;
  border-radius: 8px;
  background: #ffffff;
}

.board-context strong {
  display: block;
  color: #18302a;
}

.board-context span {
  color: #6b7d76;
  font-size: 13px;
}

.legend {
  display: flex;
  gap: 14px;
  flex-wrap: wrap;
}

.legend span {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.legend-dot {
  width: 10px;
  height: 10px;
  border-radius: 50%;
  display: inline-block;
}

.legend-dot.recurring {
  background: #0f766e;
}

.legend-dot.oneoff {
  background: #d97706;
}

.legend-dot.block {
  background: #9f6b6b;
}

.legend-dot.empty {
  background: #cbd5d1;
}

.schedule-board {
  overflow-x: auto;
  border: 1px solid #dfe8e4;
  border-radius: 8px;
  background: #ffffff;
}

.board-grid {
  display: grid;
  grid-template-columns: 148px repeat(var(--day-count), minmax(164px, 1fr));
  min-width: calc(148px + var(--day-count) * 164px);
}

.schedule-board.is-day .board-grid {
  grid-template-columns: 148px minmax(620px, 1fr);
}

.board-header {
  position: sticky;
  top: 0;
  z-index: 2;
  background: #edf4f1;
}

.slot-head,
.day-head,
.slot-label,
.slot-cell {
  border-right: 1px solid #e3ece8;
  border-bottom: 1px solid #e3ece8;
}

.slot-head,
.day-head {
  padding: 12px;
  color: #29413a;
  font-size: 13px;
  font-weight: 700;
}

.day-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.day-head.today {
  background: #e2f3ee;
  color: #0f766e;
}

.slot-label {
  padding: 12px;
  background: #fbfcfb;
}

.slot-label span,
.slot-label em {
  display: block;
  color: #6b7d76;
  font-size: 12px;
  font-style: normal;
}

.slot-label strong {
  display: block;
  margin: 5px 0;
  color: #1a312b;
  font-size: 14px;
}

.slot-cell {
  min-height: 112px;
  padding: 8px;
  background: #ffffff;
}

.schedule-item,
.empty-cell,
.template-row,
.slot-choice {
  width: 100%;
  border: 0;
  font: inherit;
  text-align: left;
  cursor: pointer;
}

.schedule-item {
  display: flex;
  flex-direction: column;
  gap: 8px;
  min-height: 88px;
  padding: 10px 12px;
  border-radius: 8px;
  border: 1px solid transparent;
  color: #14312b;
}

.schedule-item + .schedule-item {
  margin-top: 8px;
}

.schedule-item.is-recurring {
  background: #e5f4f1;
  border-color: #a9d8d1;
}

.schedule-item.is-oneoff {
  background: #fff3df;
  border-color: #f4c77c;
}

.schedule-item.is-block {
  color: #6b3c3c;
  background:
    repeating-linear-gradient(135deg, rgba(158, 88, 88, 0.16) 0 8px, rgba(255, 255, 255, 0.34) 8px 16px),
    #fff5f5;
  border-color: #e7b2b2;
}

.schedule-item.is-cancelled {
  opacity: 0.65;
}

.schedule-item.is-full {
  border-color: #6b7280;
  box-shadow: inset 0 0 0 1px #6b7280;
}

.schedule-item strong {
  line-height: 1.35;
  color: #102620;
  font-size: 15px;
  font-weight: 800;
}

.item-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  color: #52665f;
  font-size: 12px;
}

.item-top b {
  color: #35514a;
  font-weight: 700;
}

.capacity-chip {
  flex: 0 0 auto;
  color: #24443b;
  font-weight: 700;
}

.empty-cell {
  display: flex;
  height: 94px;
  align-items: center;
  justify-content: center;
  gap: 6px;
  border-radius: 8px;
  border: 1px dashed #cbd8d3;
  color: #6d8078;
  background: #f8fbfa;
}

.empty-cell:hover {
  color: #0f766e;
  border-color: #69b3a7;
  background: #edf8f5;
}

.template-manager {
  display: grid;
  grid-template-columns: 360px minmax(0, 1fr);
  gap: 0;
  min-height: 680px;
}

.template-list {
  padding: 16px;
  border-right: 1px solid #dfe8e4;
}

.template-detail,
.recurring-form-panel,
.recurring-preview {
  padding: 16px;
}

.section-title {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  align-items: flex-start;
  margin-bottom: 14px;
}

.list-filter {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 112px;
  gap: 8px;
  margin-bottom: 12px;
}

.template-list-body {
  display: flex;
  flex-direction: column;
  gap: 8px;
  max-height: 590px;
  overflow: auto;
}

.template-row {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  padding: 12px;
  border-radius: 8px;
  border: 1px solid #dfe8e4;
  background: #ffffff;
}

.template-row.active {
  border-color: #0f766e;
  box-shadow: inset 3px 0 0 #0f766e;
}

.template-row strong,
.template-row em {
  display: block;
}

.template-row em {
  margin-top: 4px;
  color: #6b7d76;
  font-size: 12px;
  font-style: normal;
}

.row-side {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 8px;
  color: #61746c;
  font-size: 12px;
}

.template-form {
  padding-bottom: 4px;
  border-bottom: 1px solid #e3ece8;
}

.form-grid {
  display: grid;
  gap: 12px;
}

.form-grid.two {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.form-grid.three {
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

.form-grid.compact {
  gap: 8px;
}

:global(.activity-modal-mask) {
  position: fixed !important;
  inset: 0 !important;
  width: 100vw !important;
  height: 100vh !important;
  min-height: 100vh !important;
  overflow: auto !important;
  z-index: 2000 !important;
  background: rgba(15, 23, 42, .58) !important;
  backdrop-filter: blur(2px);
}

:global(body.el-popup-parent--hidden) {
  overflow: hidden !important;
  width: 100% !important;
}

:global(.activity-oneoff-dialog) {
  --el-dialog-border-radius: 18px;
  display: flex;
  flex-direction: column;
  max-height: calc(100vh - 48px);
  margin: 24px auto !important;
  overflow: hidden;
  box-shadow: 0 28px 80px rgba(15, 23, 42, .28);
}

:global(.activity-oneoff-dialog .el-dialog__header) {
  flex: 0 0 auto;
  padding: 22px 26px 10px;
  margin: 0;
  border-bottom: 1px solid #eef3f5;
}

:global(.activity-oneoff-dialog .el-dialog__title) {
  color: #0f172a;
  font-family: var(--oa-font-serif);
  font-size: 24px;
  line-height: 1.2;
  font-weight: 900;
  letter-spacing: 0;
}

:global(.activity-oneoff-dialog .el-dialog__body) {
  flex: 1 1 auto;
  min-height: 0;
  padding: 16px 26px 10px;
  overflow-y: auto;
}

:global(.activity-oneoff-dialog .el-dialog__footer) {
  flex: 0 0 auto;
  padding: 14px 26px 22px;
  border-top: 1px solid #eef3f5;
  background: #fff;
}

:global(.activity-oneoff-dialog .el-form-item__label) {
  color: #243447;
  font-size: 13px;
  font-weight: 900;
  line-height: 1.2;
  margin-bottom: 8px;
}

:global(.activity-oneoff-dialog .el-input__wrapper),
:global(.activity-oneoff-dialog .el-select__wrapper),
:global(.activity-oneoff-dialog .el-textarea__inner) {
  border-radius: 12px;
  box-shadow: inset 0 0 0 1px #dbe4ea;
}

:global(.activity-oneoff-dialog .el-button) {
  height: 36px;
  border-radius: 999px;
  font-weight: 800;
}

:global(.activity-oneoff-dialog .el-button--primary) {
  border-color: #0f766e;
  background: #0f766e;
}

.oneoff-form {
  color: #172033;
}

.slot-config-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin: 14px 0 10px;
}

.slot-groups {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.slot-group {
  border: 1px solid #e1e9e5;
  border-radius: 8px;
  background: #ffffff;
}

.slot-group h4 {
  margin: 0;
  padding: 10px 12px;
  border-bottom: 1px solid #e1e9e5;
  color: #29413a;
}

.slot-lines {
  display: flex;
  flex-direction: column;
}

.slot-edit-line {
  display: grid;
  grid-template-columns: 92px 120px 132px 24px 132px 104px 40px;
  gap: 8px;
  align-items: center;
  padding: 10px 12px;
  border-bottom: 1px solid #edf2f0;
}

.slot-edit-line:last-child {
  border-bottom: 0;
}

.time-separator {
  color: #71827b;
  text-align: center;
}

.recurring-page {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 360px;
  gap: 0;
}

.recurring-form-panel {
  border-right: 1px solid #dfe8e4;
}

.form-chapter {
  margin: 8px 0 12px;
  color: #18302a;
  font-size: 15px;
}

.week-checks {
  grid-column: span 2;
}

.slot-choice-list {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px;
  width: 100%;
}

.slot-choice {
  padding: 12px;
  border-radius: 8px;
  border: 1px solid #dce7e2;
  background: #ffffff;
}

.slot-choice span,
.slot-choice strong {
  display: block;
}

.slot-choice span {
  color: #60736c;
  font-size: 12px;
}

.slot-choice strong {
  margin-top: 6px;
  color: #1d352f;
}

.slot-choice.active {
  border-color: #0f766e;
  background: #e9f6f3;
}

.recurring-preview {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.preview-card,
.preview-block {
  border: 1px solid #dfe8e4;
  border-radius: 8px;
  background: #ffffff;
}

.preview-card {
  padding: 16px;
}

.preview-card.primary {
  background: #12372f;
  color: #ffffff;
}

.preview-card span,
.preview-card em {
  display: block;
  color: rgba(255, 255, 255, 0.72);
  font-style: normal;
}

.preview-card strong {
  display: block;
  margin: 6px 0;
  font-size: 44px;
  line-height: 1;
}

.preview-block {
  padding: 14px;
}

.preview-block h4 {
  margin: 0 0 10px;
  color: #203832;
}

.preview-block dl,
.detail-list {
  display: grid;
  grid-template-columns: 84px minmax(0, 1fr);
  gap: 8px 12px;
  margin: 0;
}

.preview-block dt,
.detail-list dt {
  color: #73847e;
}

.preview-block dd,
.detail-list dd {
  margin: 0;
  color: #223a34;
}

.date-pills {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.date-pills span,
.date-pills em {
  padding: 5px 8px;
  border-radius: 6px;
  background: #eef5f2;
  color: #2d4740;
  font-style: normal;
  font-size: 12px;
}

.conflict-meters {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
  margin-bottom: 10px;
}

.conflict-meters span {
  padding: 10px;
  border-radius: 8px;
  background: #eef5f2;
  color: #29413a;
}

.conflict-meters.large span {
  padding: 14px;
}

.conflict-meters b {
  display: block;
  font-size: 24px;
}

.conflict-meters .danger {
  background: #fff1f1;
  color: #b42318;
}

.slot-summary {
  margin-bottom: 14px;
  padding: 12px;
  border-radius: 8px;
  background: #f2f7f5;
}

.oneoff-summary {
  position: relative;
  margin-bottom: 20px;
  padding: 18px 20px 18px 24px;
  border: 1px solid #e1ebe7;
  border-left: 5px solid #0f766e;
  border-radius: 16px;
  background:
    linear-gradient(135deg, rgba(204, 251, 241, .62), rgba(248, 250, 252, .98));
  box-shadow: 0 14px 32px rgba(15, 118, 110, .08);
}

.slot-summary span,
.slot-summary strong,
.slot-summary em {
  display: block;
}

.slot-summary span {
  color: #64756e;
  font-size: 12px;
}

.slot-summary strong {
  margin-top: 4px;
  color: #18302a;
}

.oneoff-summary .summary-venue {
  color: #475569;
  font-size: 13px;
  line-height: 1.35;
  font-weight: 850;
}

.oneoff-summary strong {
  margin-top: 8px;
  color: #0f172a;
  font-family: var(--oa-font-serif);
  font-size: 24px;
  line-height: 1.15;
  font-weight: 900;
  letter-spacing: 0;
}

.oneoff-summary em {
  margin-top: 8px;
  color: #0f766e;
  font-family: var(--oa-font-number);
  font-size: 30px;
  line-height: 1;
  font-style: normal;
  font-weight: 900;
}

.occurrence-detail {
  min-height: 260px;
}

.detail-title {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  align-items: flex-start;
  margin-bottom: 12px;
}

.detail-title strong,
.detail-title em {
  display: block;
}

.detail-title strong {
  color: #172c27;
  font-size: 18px;
}

.detail-title em {
  margin-top: 4px;
  color: #70817a;
  font-style: normal;
}

.detail-timebar {
  padding: 12px;
  border-radius: 8px;
  background: #eaf5f2;
}

.detail-timebar b,
.detail-timebar span,
.detail-timebar em {
  display: block;
}

.detail-timebar span,
.detail-timebar em {
  margin-top: 4px;
  color: #52665f;
  font-style: normal;
}

.metrics {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px;
  margin: 12px 0;
}

.metrics span {
  padding: 10px 8px;
  border: 1px solid #e1e9e5;
  border-radius: 8px;
  text-align: center;
}

.metrics b {
  display: block;
  color: #12372f;
  font-size: 20px;
}

.detail-list {
  padding: 12px 0;
  border-top: 1px solid #e5ece9;
  border-bottom: 1px solid #e5ece9;
}

.occurrence-detail .detail-actions {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
  margin-top: 16px;
}

.occurrence-detail .detail-actions :deep(.el-button) {
  width: 100%;
  height: 36px;
  margin-left: 0;
  justify-content: center;
}

.occurrence-detail .detail-actions .cancel-action {
  grid-column: 1 / -1;
}

.booking-filter {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 120px auto;
  gap: 8px;
  margin-bottom: 12px;
}

.conflict-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.conflict-row {
  padding: 12px;
  border: 1px solid #f1c7c7;
  border-radius: 8px;
  background: #fff7f7;
}

.conflict-row strong,
.conflict-row span,
.conflict-row em {
  display: block;
}

.conflict-row span,
.conflict-row em {
  margin-top: 4px;
  color: #755353;
  font-style: normal;
}

:deep(.el-form-item) {
  margin-bottom: 14px;
}

:deep(.el-select),
:deep(.el-date-editor.el-input),
:deep(.el-input-number) {
  width: 100%;
}

@media (max-width: 1280px) {
  .toolbar-line,
  .module-head,
  .board-context {
    align-items: flex-start;
    flex-direction: column;
  }

  .template-manager,
  .recurring-page {
    grid-template-columns: 1fr;
  }

  .template-list,
  .recurring-form-panel {
    border-right: 0;
    border-bottom: 1px solid #dfe8e4;
  }

  .slot-choice-list {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 820px) {
  :global(.activity-oneoff-dialog) {
    max-height: calc(100vh - 24px);
    margin: 12px auto !important;
  }

  :global(.activity-oneoff-dialog .el-dialog__header),
  :global(.activity-oneoff-dialog .el-dialog__body),
  :global(.activity-oneoff-dialog .el-dialog__footer) {
    padding-left: 18px;
    padding-right: 18px;
  }

  .oneoff-summary strong {
    font-size: 21px;
  }

  .oneoff-summary em {
    font-size: 26px;
  }

  .form-grid.two,
  .form-grid.three,
  .booking-filter,
  .list-filter,
  .metrics {
    grid-template-columns: 1fr;
  }

  .week-checks {
    grid-column: span 1;
  }

  .slot-edit-line {
    grid-template-columns: 1fr;
  }

  .slot-choice-list {
    grid-template-columns: 1fr;
  }
}
</style>

