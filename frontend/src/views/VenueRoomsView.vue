<script setup>
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  ArrowUp,
  Box,
  Delete,
  EditPen,
  Grid,
  Lock,
  Menu,
  OfficeBuilding,
  Plus,
  Refresh,
  Search,
  Setting,
  User
} from '@element-plus/icons-vue'
import http from '../api/http'
import { useAuthStore } from '../stores/auth'
import {
  binaryText,
  blockTypeOptions,
  formatTimeRange,
  messageOf,
  normalizeFilter,
  pageCurrent,
  pageRecords,
  pageSize,
  pageTotal,
  requestHeaders,
  venueStatusClass,
  venueStatusText
} from './venueResource'
import './venueResource.css'

const authStore = useAuthStore()
const route = useRoute()
const router = useRouter()

const loading = ref(false)
const buildingLoading = ref(false)
const detailVisible = ref(false)
const equipmentVisible = ref(false)
const equipmentAddDialog = ref(false)
const buildingDialog = ref(false)
const venueDialog = ref(false)
const venueTypeDialog = ref(false)
const blockDialog = ref(false)
const equipmentLoading = ref(false)
const equipmentCatalogLoading = ref(false)
const savingEquipment = ref(false)
const selectedBuildingId = ref('')
const selectedRoom = ref(null)
const buildings = ref([])
const venues = ref([])
const venueTypes = ref([])
const venueTypeList = ref([])
const venueTypeLoading = ref(false)
const overviewData = ref(null)
const allEquipmentItems = ref([])
const boundEquipmentItems = ref([])
const equipmentCatalogRows = ref([])
const equipmentAddSelection = ref([])
const editingEquipmentId = ref(null)
const equipmentCatalogTableRef = ref(null)
const viewMode = ref(localStorage.getItem('oa-venue-room-view') || 'grid')

const query = reactive({
  keyword: '',
  floorNo: '',
  type: '',
  visualStatus: 'ALL',
  page: 1,
  size: 200,
  total: 0
})

const buildingForm = reactive({
  id: null,
  buildingCode: '',
  buildingName: '',
  campusCode: '',
  address: '',
  floorCount: 3,
  status: 1,
  description: ''
})

const venueForm = reactive({
  id: null,
  buildingId: null,
  floorNo: 3,
  roomNo: '',
  doorplateNo: '',
  name: '',
  type: '',
  capacity: 30,
  areaSquareMeters: null,
  location: '',
  openTime: '08:30',
  closeTime: '18:30',
  status: 1,
  supportsRecurring: 1,
  minBookingMinutes: null,
  maxBookingMinutes: null,
  managerUserId: null,
  description: ''
})

const venueTypeForm = reactive({
  id: null,
  itemCode: '',
  itemName: '',
  itemValue: '',
  sortNo: 1,
  status: 1,
  remark: ''
})

const blockForm = reactive({
  venueId: null,
  blockType: 'MAINTENANCE',
  blockName: '',
  timeRange: [],
  reason: ''
})

const equipmentFilter = reactive({
  keyword: '',
  category: '',
  reservableFlag: '',
  conflictFlag: '',
  status: ''
})

const equipmentCatalogQuery = reactive({
  keyword: '',
  equipmentCategory: '',
  status: 1,
  page: 1,
  size: 10,
  total: 0
})

const canManageBuilding = computed(() => authStore.roleCode === 'ADMIN')
const canManageVenue = computed(() => authStore.canOperate)
const canDeleteVenue = computed(() => authStore.roleCode === 'ADMIN')
const canManageVenueType = computed(() => authStore.roleCode === 'ADMIN')
const selectedBuilding = computed(() => buildings.value.find((item) => String(item.id) === String(selectedBuildingId.value)))
const activeBuildings = computed(() => buildings.value.filter((item) => Number(item.status) === 1))
const dictionaryKey = (item) => item?.itemCode || item?.itemName || item?.itemValue || ''
const mergeVenueTypeItems = (...sources) => {
  const map = new Map()
  sources.flat().filter(Boolean).forEach((item) => {
    const key = dictionaryKey(item)
    if (!key) return
    map.set(key, { ...map.get(key), ...item })
  })
  return [...map.values()].sort((a, b) => Number(a.sortNo || 0) - Number(b.sortNo || 0))
}
const activeVenueTypes = computed(() => mergeVenueTypeItems(venueTypes.value, venueTypeList.value).filter((item) => Number(item.status) === 1))
const typeOptions = computed(() => {
  const options = new Map()
  activeVenueTypes.value.forEach((item) => {
    options.set(item.itemCode, {
      label: item.itemName,
      value: item.itemCode,
      status: item.status
    })
  })
  venues.value.map((item) => item.type).filter(Boolean).forEach((type) => {
    if (!options.has(type)) {
      options.set(type, {
        label: displayVenueType(type),
        value: type,
        status: 1
      })
    }
  })
  return [...options.values()]
})
const floorOptions = computed(() => [...new Set(venues.value.map((item) => item.floorNo).filter((item) => item !== null && item !== undefined))]
  .sort((a, b) => Number(b) - Number(a)))
const timeOptions = computed(() => {
  const options = []
  for (let minutes = 0; minutes <= 24 * 60; minutes += 30) {
    const hour = String(Math.floor(minutes / 60)).padStart(2, '0')
    const minute = String(minutes % 60).padStart(2, '0')
    options.push(`${hour}:${minute}`)
  }
  return options
})

const equipmentCategories = computed(() => {
  const values = [
    ...allEquipmentItems.value.map((item) => item.equipmentCategory),
    ...equipmentCatalogRows.value.map((item) => item.equipmentCategory)
  ].filter(Boolean)
  return [...new Set(values)].sort((a, b) => String(a).localeCompare(String(b), 'zh-CN'))
})

const boundEquipmentIds = computed(() => new Set(boundEquipmentItems.value.map((item) => Number(item.equipmentId))))

const filteredBoundEquipmentItems = computed(() => {
  const keyword = equipmentFilter.keyword.trim().toLowerCase()
  return boundEquipmentItems.value
    .filter((item) => {
      if (!keyword) return true
      return [item.equipmentName, item.equipmentCode, item.remark]
        .some((value) => String(value || '').toLowerCase().includes(keyword))
    })
    .filter((item) => !equipmentFilter.category || item.equipmentCategory === equipmentFilter.category)
    .filter((item) => equipmentFilter.reservableFlag === '' || Number(item.reservableFlag) === Number(equipmentFilter.reservableFlag))
    .filter((item) => equipmentFilter.conflictFlag === '' || Number(item.conflictFlag) === Number(equipmentFilter.conflictFlag))
    .filter((item) => equipmentFilter.status === '' || Number(item.status) === Number(equipmentFilter.status))
})

const availableEquipmentCatalogRows = computed(() => equipmentCatalogRows.value
  .filter((item) => !boundEquipmentIds.value.has(Number(item.id))))

const overviewRooms = computed(() => {
  const map = new Map()
  const floors = overviewData.value?.floors || []
  floors.forEach((floor) => {
    ;(floor.rooms || []).forEach((room) => {
      if (room.venueId) map.set(Number(room.venueId), room)
    })
  })
  return map
})

const normalizeVisualStatus = (room) => {
  if (Number(room.status) === 0) return 'DISABLED'
  const liveStatus = overviewRooms.value.get(Number(room.id))?.status
  if (liveStatus === 'RUNNING' || liveStatus === 'UPCOMING') return 'USING'
  if (liveStatus === 'ABNORMAL') return 'MAINTENANCE'
  if (liveStatus === 'DISABLED') return 'DISABLED'
  return 'OPEN'
}

const visualStatusText = (status) => ({
  OPEN: '开放',
  USING: '使用中',
  MAINTENANCE: '维护',
  DISABLED: '停用'
}[status] || '开放')

const visualStatusClass = (status) => ({
  OPEN: 'is-open',
  USING: 'is-using',
  MAINTENANCE: 'is-maintenance',
  DISABLED: 'is-disabled'
}[status] || 'is-open')

const enrichedVenues = computed(() => venues.value.map((room) => {
  const visualStatus = normalizeVisualStatus(room)
  const live = overviewRooms.value.get(Number(room.id))
  return {
    ...room,
    visualStatus,
    visualStatusLabel: visualStatusText(visualStatus),
    live
  }
}))

const basicFilteredVenues = computed(() => enrichedVenues.value
  .filter((item) => query.floorNo === '' || String(item.floorNo) === String(query.floorNo))
  .filter((item) => !query.type || item.type === query.type)
  .filter((item) => {
    const keyword = query.keyword.trim().toLowerCase()
    if (!keyword) return true
    return [
      item.name,
      item.roomNo,
      item.doorplateNo,
      item.roomCode,
      item.type,
      item.equipmentSummary
    ].some((value) => String(value || '').toLowerCase().includes(keyword))
  }))

const visibleVenues = computed(() => basicFilteredVenues.value
  .filter((item) => query.visualStatus === 'ALL' || item.visualStatus === query.visualStatus))

const statusCounts = computed(() => {
  const counts = { OPEN: 0, USING: 0, MAINTENANCE: 0, DISABLED: 0 }
  basicFilteredVenues.value.forEach((room) => {
    counts[room.visualStatus] = (counts[room.visualStatus] || 0) + 1
  })
  return counts
})

const statusFilters = computed(() => [
  { key: 'OPEN', label: '开放', count: statusCounts.value.OPEN, icon: true },
  { key: 'USING', label: '使用中', count: statusCounts.value.USING },
  { key: 'MAINTENANCE', label: '维护', count: statusCounts.value.MAINTENANCE },
  { key: 'DISABLED', label: '停用', count: statusCounts.value.DISABLED }
])

const totalCapacity = computed(() => visibleVenues.value.reduce((sum, item) => sum + (Number(item.capacity) || 0), 0))
const totalEquipment = computed(() => visibleVenues.value.reduce((sum, item) => sum + equipmentCount(item), 0))
const floorRangeText = computed(() => {
  const floors = floorOptions.value.map(Number).filter((item) => !Number.isNaN(item)).sort((a, b) => a - b)
  if (!floors.length) return '--'
  if (floors.length === 1) return `${floors[0]}层`
  return `${floors[0]}-${floors[floors.length - 1]}层`
})

const floorGroups = computed(() => {
  const groups = new Map()
  visibleVenues.value.forEach((item) => {
    const key = String(item.floorNo ?? 'unknown')
    if (!groups.has(key)) groups.set(key, [])
    groups.get(key).push(item)
  })
  return [...groups.entries()].map(([key, rooms]) => ({
    key,
    floorNo: rooms[0]?.floorNo ?? 0,
    label: floorDisplay(rooms[0]?.floorNo, rooms[0]?.floorLabel),
    rooms: [...rooms].sort((a, b) => String(a.roomNo || a.doorplateNo || '').localeCompare(String(b.roomNo || b.doorplateNo || ''), 'zh-CN')),
    counts: rooms.reduce((acc, room) => {
      acc[room.visualStatus] = (acc[room.visualStatus] || 0) + 1
      return acc
    }, { OPEN: 0, USING: 0, MAINTENANCE: 0, DISABLED: 0 })
  })).sort((a, b) => Number(b.floorNo) - Number(a.floorNo))
})

const resetBuildingForm = () => {
  Object.assign(buildingForm, {
    id: null,
    buildingCode: '',
    buildingName: '',
    campusCode: '',
    address: '',
    floorCount: 3,
    status: 1,
    description: ''
  })
}

const resetVenueForm = () => {
  Object.assign(venueForm, {
    id: null,
    buildingId: selectedBuildingId.value || activeBuildings.value[0]?.id || buildings.value[0]?.id || null,
    floorNo: 3,
    roomNo: '',
    doorplateNo: '',
    name: '',
    type: activeVenueTypes.value[0]?.itemCode || '',
    capacity: 30,
    areaSquareMeters: null,
    location: '',
    openTime: '08:30',
    closeTime: '18:30',
    status: 1,
    supportsRecurring: 1,
    minBookingMinutes: null,
    maxBookingMinutes: null,
    managerUserId: null,
    description: ''
  })
}

const resetVenueTypeForm = () => {
  Object.assign(venueTypeForm, {
    id: null,
    itemCode: '',
    itemName: '',
    itemValue: '',
    sortNo: Math.max(1, venueTypeList.value.length + 1),
    status: 1,
    remark: ''
  })
}

const resetBlockForm = (room = selectedRoom.value) => {
  Object.assign(blockForm, {
    venueId: room?.id || null,
    blockType: 'MAINTENANCE',
    blockName: room ? `${room.name}封场` : '',
    timeRange: [],
    reason: ''
  })
}

const venuePayload = () => ({
  buildingId: venueForm.buildingId,
  floorNo: venueForm.floorNo,
  roomNo: venueForm.roomNo,
  doorplateNo: venueForm.doorplateNo,
  name: venueForm.name,
  type: venueForm.type,
  capacity: venueForm.capacity,
  areaSquareMeters: venueForm.areaSquareMeters,
  location: venueForm.location,
  openTime: venueForm.openTime,
  closeTime: venueForm.closeTime,
  status: venueForm.status,
  supportsRecurring: venueForm.supportsRecurring,
  minBookingMinutes: venueForm.minBookingMinutes,
  maxBookingMinutes: venueForm.maxBookingMinutes,
  managerUserId: venueForm.managerUserId,
  description: venueForm.description
})

const loadBuildings = async () => {
  buildingLoading.value = true
  try {
    const res = await http.get('/admin/buildings', { params: { page: 1, pageSize: 200 } })
    buildings.value = pageRecords(res)
    if (!selectedBuildingId.value && buildings.value.length) {
      selectedBuildingId.value = String(activeBuildings.value[0]?.id || buildings.value[0].id)
    }
  } finally {
    buildingLoading.value = false
  }
}

const loadOverview = async () => {
  if (!selectedBuildingId.value) return
  try {
    const res = await http.get('/dashboard/overview', {
      params: {
        buildingId: normalizeFilter(selectedBuildingId.value),
        status: 'ALL'
      }
    })
    overviewData.value = res.data || null
  } catch (_) {
    overviewData.value = null
  }
}

const loadVenues = async () => {
  loading.value = true
  try {
    const res = await http.get('/venues', {
      params: {
        page: query.page,
        pageSize: query.size,
        buildingId: normalizeFilter(selectedBuildingId.value)
      }
    })
    venues.value = pageRecords(res)
    query.total = pageTotal(res)
    query.page = pageCurrent(res, query.page)
    query.size = pageSize(res, query.size)
    await loadOverview()
  } finally {
    loading.value = false
  }
}

const loadVenueTypes = async () => {
  try {
    const [byTypeResult, listResult] = await Promise.allSettled([
      http.get('/dictionaries/by-type/VENUE_TYPE'),
      http.get('/dictionaries', { params: { typeCode: 'VENUE_TYPE', page: 1, size: 500 } })
    ])
    const byTypeData = byTypeResult.status === 'fulfilled' ? (byTypeResult.value.data || []) : []
    const listData = listResult.status === 'fulfilled'
      ? pageRecords(listResult.value).filter((item) => item.typeCode === 'VENUE_TYPE')
      : []
    venueTypes.value = mergeVenueTypeItems(byTypeData, listData)
  } catch (error) {
    venueTypes.value = []
    ElMessage.error(messageOf(error, '读取房间类型失败'))
  }
}

const loadVenueTypeList = async () => {
  venueTypeLoading.value = true
  try {
    const res = await http.get('/dictionaries', {
      params: {
        typeCode: 'VENUE_TYPE',
        page: 1,
        size: 200
      }
    })
    venueTypeList.value = pageRecords(res).filter((item) => item.typeCode === 'VENUE_TYPE')
    venueTypes.value = mergeVenueTypeItems(venueTypes.value, venueTypeList.value)
  } catch (error) {
    venueTypeList.value = []
    ElMessage.error(messageOf(error, '读取房间类型失败'))
  } finally {
    venueTypeLoading.value = false
  }
}

const refreshAll = async () => {
  await Promise.all([loadBuildings(), loadVenueTypes()])
  await loadVenues()
}

const search = async () => {
  query.page = 1
  await loadVenues()
}

const resetQuery = async () => {
  Object.assign(query, {
    keyword: '',
    floorNo: '',
    type: '',
    visualStatus: 'ALL',
    page: 1,
    size: 200,
    total: 0
  })
  await loadVenues()
}

const changeBuilding = async (id) => {
  selectedBuildingId.value = String(id)
  query.page = 1
  await loadVenues()
}

const setViewMode = (mode) => {
  viewMode.value = mode
  localStorage.setItem('oa-venue-room-view', mode)
}

const selectVisualStatus = (status) => {
  query.visualStatus = query.visualStatus === status ? 'ALL' : status
}

const openBuildingDialog = (row = null) => {
  resetBuildingForm()
  if (row) Object.assign(buildingForm, row)
  buildingDialog.value = true
}

const saveBuilding = async () => {
  try {
    const payload = {
      buildingCode: buildingForm.buildingCode,
      buildingName: buildingForm.buildingName,
      campusCode: buildingForm.campusCode,
      address: buildingForm.address,
      floorCount: buildingForm.floorCount,
      status: buildingForm.status,
      description: buildingForm.description
    }
    if (buildingForm.id) {
      await http.put(`/admin/buildings/${buildingForm.id}`, payload)
      ElMessage.success('楼栋已更新')
    } else {
      const res = await http.post('/admin/buildings', payload, requestHeaders('building-create'))
      selectedBuildingId.value = String(res.data?.id || selectedBuildingId.value)
      ElMessage.success('楼栋已新增')
    }
    buildingDialog.value = false
    await refreshAll()
  } catch (error) {
    ElMessage.error(messageOf(error, '保存楼栋失败'))
  }
}

const removeBuilding = async (row) => {
  try {
    await ElMessageBox.confirm(`确认删除楼栋“${row.buildingName}”吗？如果楼栋下已有房间，后端会拒绝删除。`, '删除确认', { type: 'warning' })
    await http.delete(`/admin/buildings/${row.id}`)
    ElMessage.success('楼栋已删除')
    if (String(selectedBuildingId.value) === String(row.id)) selectedBuildingId.value = ''
    await refreshAll()
  } catch (error) {
    if (error === 'cancel') return
    ElMessage.error(messageOf(error, '删除楼栋失败'))
  }
}

const openVenueDialog = async (row = null) => {
  await loadVenueTypes()
  resetVenueForm()
  if (row) Object.assign(venueForm, row)
  venueDialog.value = true
}

const openVenueTypeDialog = async () => {
  if (!canManageVenueType.value) return
  resetVenueTypeForm()
  venueTypeDialog.value = true
  await loadVenueTypeList()
}

const editVenueType = (row) => {
  Object.assign(venueTypeForm, {
    id: row.id,
    itemCode: row.itemCode || '',
    itemName: row.itemName || '',
    itemValue: row.itemValue || '',
    sortNo: row.sortNo || 1,
    status: row.status ?? 1,
    remark: row.remark || ''
  })
}

const saveVenueType = async () => {
  const itemCode = venueTypeForm.itemCode.trim().toUpperCase()
  const itemName = venueTypeForm.itemName.trim()
  if (!itemCode || !itemName) {
    ElMessage.warning('请填写类型编码和类型名称')
    return
  }
  const payload = {
    typeCode: 'VENUE_TYPE',
    itemCode,
    itemName,
    itemValue: venueTypeForm.itemValue.trim() || itemCode.toLowerCase(),
    sortNo: Number(venueTypeForm.sortNo || 1),
    status: venueTypeForm.status,
    remark: venueTypeForm.remark
  }
  try {
    if (venueTypeForm.id) {
      await http.put(`/dictionaries/${venueTypeForm.id}`, payload)
      ElMessage.success('房间类型已更新')
    } else {
      await http.post('/dictionaries', payload)
      ElMessage.success('房间类型已新增')
    }
    resetVenueTypeForm()
    await Promise.all([loadVenueTypes(), loadVenueTypeList()])
  } catch (error) {
    ElMessage.error(messageOf(error, '保存房间类型失败'))
  }
}

const removeVenueType = async (row) => {
  try {
    await ElMessageBox.confirm(`确认删除房间类型“${row.itemName}”吗？如果已有房间使用该类型，系统会拒绝删除；不再新增使用时建议改为停用。`, '删除确认', { type: 'warning' })
    await http.delete(`/dictionaries/${row.id}`)
    ElMessage.success('房间类型已删除')
    await Promise.all([loadVenueTypes(), loadVenueTypeList()])
  } catch (error) {
    if (error === 'cancel') return
    ElMessage.error(messageOf(error, '删除房间类型失败'))
  }
}

const openVenueEditorFromDetail = async () => {
  if (!selectedRoom.value) return
  const room = { ...selectedRoom.value }
  detailVisible.value = false
  await nextTick()
  openVenueDialog(room)
}

const saveVenue = async () => {
  try {
    if (venueForm.id) {
      await http.put(`/venues/${venueForm.id}`, venuePayload())
      ElMessage.success('房间已更新')
    } else {
      await http.post('/venues', venuePayload(), requestHeaders('venue-create'))
      ElMessage.success('房间已新增')
    }
    venueDialog.value = false
    await loadVenues()
  } catch (error) {
    ElMessage.error(messageOf(error, '保存房间失败'))
  }
}

const setAllDayOpen = () => {
  venueForm.openTime = '00:00'
  venueForm.closeTime = '24:00'
}

const removeVenue = async (row) => {
  try {
    await ElMessageBox.confirm(`确认删除房间“${row.name}”吗？已被活动或预约引用的房间不能删除。`, '删除确认', { type: 'warning' })
    await http.delete(`/venues/${row.id}`)
    ElMessage.success('房间已删除')
    detailVisible.value = false
    await loadVenues()
  } catch (error) {
    if (error === 'cancel') return
    ElMessage.error(messageOf(error, '删除房间失败'))
  }
}

const openDetail = (room) => {
  selectedRoom.value = room
  detailVisible.value = true
}

const openEquipment = async (room = selectedRoom.value) => {
  if (!room) return
  selectedRoom.value = room
  equipmentVisible.value = true
  equipmentLoading.value = true
  equipmentAddDialog.value = false
  editingEquipmentId.value = null
  try {
    const res = await http.get(`/admin/venues/${room.id}/equipment`)
    allEquipmentItems.value = (res.data || []).map((item) => normalizeEquipmentBinding(item))
    boundEquipmentItems.value = allEquipmentItems.value.filter((item) => Number(item.quantityTotal || 0) > 0)
  } catch (error) {
    allEquipmentItems.value = []
    boundEquipmentItems.value = []
    ElMessage.error(messageOf(error, '读取房间设备失败'))
  } finally {
    equipmentLoading.value = false
  }
}

const normalizeEquipmentBinding = (item) => ({
  ...item,
  quantityTotal: Number(item.quantityTotal || 0) > 0 ? 1 : 0,
  quantityAvailable: Number(item.quantityTotal || 0) > 0 ? 1 : 0,
  reservableFlag: item.reservableFlag ?? 1,
  conflictFlag: item.conflictFlag ?? 1,
  status: item.status ?? 1,
  remark: item.remark || ''
})

const resetEquipmentFilter = () => {
  Object.assign(equipmentFilter, {
    keyword: '',
    category: '',
    reservableFlag: '',
    conflictFlag: '',
    status: ''
  })
}

const removeBoundEquipment = async (row) => {
  try {
    await ElMessageBox.confirm(`确认从当前房间移除“${row.equipmentName}”吗？保存配置后才会正式生效。`, '移除设备', { type: 'warning' })
    boundEquipmentItems.value = boundEquipmentItems.value.filter((item) => Number(item.equipmentId) !== Number(row.equipmentId))
    if (editingEquipmentId.value === row.equipmentId) editingEquipmentId.value = null
  } catch (error) {
    if (error !== 'cancel') ElMessage.error(messageOf(error, '移除设备失败'))
  }
}

const startEditEquipment = (row) => {
  editingEquipmentId.value = row.equipmentId
}

const finishEditEquipment = () => {
  editingEquipmentId.value = null
}

const loadEquipmentCatalog = async () => {
  equipmentCatalogLoading.value = true
  try {
    const res = await http.get('/admin/equipment-catalog', {
      params: {
        keyword: equipmentCatalogQuery.keyword,
        equipmentCategory: equipmentCatalogQuery.equipmentCategory,
        status: normalizeFilter(equipmentCatalogQuery.status),
        page: equipmentCatalogQuery.page,
        pageSize: equipmentCatalogQuery.size
      }
    })
    equipmentCatalogRows.value = pageRecords(res)
    equipmentCatalogQuery.total = pageTotal(res)
    equipmentCatalogQuery.page = pageCurrent(res, equipmentCatalogQuery.page)
    equipmentCatalogQuery.size = pageSize(res, equipmentCatalogQuery.size)
  } catch (error) {
    equipmentCatalogRows.value = []
    ElMessage.error(messageOf(error, '读取设备目录失败'))
  } finally {
    equipmentCatalogLoading.value = false
  }
}

const openAddEquipmentDialog = async () => {
  equipmentAddSelection.value = []
  equipmentCatalogQuery.page = 1
  equipmentAddDialog.value = true
  await loadEquipmentCatalog()
  await nextTick()
  equipmentCatalogTableRef.value?.clearSelection?.()
}

const searchEquipmentCatalog = async () => {
  equipmentCatalogQuery.page = 1
  equipmentAddSelection.value = []
  await loadEquipmentCatalog()
  await nextTick()
  equipmentCatalogTableRef.value?.clearSelection?.()
}

const resetEquipmentCatalogQuery = async () => {
  equipmentAddSelection.value = []
  Object.assign(equipmentCatalogQuery, {
    keyword: '',
    equipmentCategory: '',
    status: 1,
    page: 1,
    size: 10,
    total: 0
  })
  await loadEquipmentCatalog()
  await nextTick()
  equipmentCatalogTableRef.value?.clearSelection?.()
}

const closeAddEquipmentDialog = () => {
  equipmentAddDialog.value = false
  equipmentAddSelection.value = []
  equipmentCatalogTableRef.value?.clearSelection?.()
}

const changeEquipmentCatalogPage = async (current) => {
  equipmentCatalogQuery.page = current
  await loadEquipmentCatalog()
}

const changeEquipmentCatalogSize = async (size) => {
  equipmentCatalogQuery.size = size
  equipmentCatalogQuery.page = 1
  await loadEquipmentCatalog()
}

const handleEquipmentCatalogSelection = (selection) => {
  equipmentAddSelection.value = selection
}

const addSelectedEquipment = () => {
  if (!equipmentAddSelection.value.length) {
    ElMessage.warning('请先选择要添加的设备')
    return
  }
  const existing = boundEquipmentIds.value
  const nextRows = equipmentAddSelection.value
    .filter((item) => !existing.has(Number(item.id)))
    .map((item) => normalizeEquipmentBinding({
      venueId: selectedRoom.value?.id,
      venueName: selectedRoom.value?.name,
      equipmentId: item.id,
      equipmentCode: item.equipmentCode,
      equipmentName: item.equipmentName,
      equipmentCategory: item.equipmentCategory,
      unitName: item.unitName,
      quantityTotal: 1,
      quantityAvailable: 1,
      reservableFlag: item.reservableFlag,
      conflictFlag: item.conflictFlag,
      status: 1,
      remark: ''
    }))
  boundEquipmentItems.value = [...boundEquipmentItems.value, ...nextRows]
  equipmentAddDialog.value = false
  equipmentAddSelection.value = []
  equipmentCatalogTableRef.value?.clearSelection?.()
  ElMessage.success(`已添加 ${nextRows.length} 个设备，请保存配置后生效`)
}

const saveVenueEquipment = async () => {
  if (!selectedRoom.value) return
  savingEquipment.value = true
  try {
    await http.put(`/admin/venues/${selectedRoom.value.id}/equipment`, {
      items: boundEquipmentItems.value.map((item) => ({
        equipmentId: item.equipmentId,
        quantityTotal: 1,
        quantityAvailable: 1,
        reservableFlag: item.reservableFlag,
        conflictFlag: item.conflictFlag,
        status: item.status,
        remark: item.remark
      }))
    })
    ElMessage.success('设备配置已保存')
    equipmentVisible.value = false
    await loadVenues()
  } catch (error) {
    ElMessage.error(messageOf(error, '保存设备配置失败'))
  } finally {
    savingEquipment.value = false
  }
}

const openBlockDialog = (room = selectedRoom.value) => {
  resetBlockForm(room)
  blockDialog.value = true
}

const openBlockDialogFromDetail = async () => {
  if (!selectedRoom.value) return
  const room = { ...selectedRoom.value }
  detailVisible.value = false
  await nextTick()
  openBlockDialog(room)
}

const createBlock = async () => {
  if (!blockForm.venueId || !blockForm.timeRange?.length) {
    ElMessage.warning('请选择场地和封场时间')
    return
  }
  try {
    await http.post('/admin/venue-blocks', {
      venueId: blockForm.venueId,
      blockType: blockForm.blockType,
      blockName: blockForm.blockName,
      startTime: blockForm.timeRange[0],
      endTime: blockForm.timeRange[1],
      reason: blockForm.reason,
      clientRequestId: `block-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`
    })
    ElMessage.success('封场记录已创建')
    blockDialog.value = false
    router.push({ path: '/venues/blocks', query: { venueId: blockForm.venueId } })
  } catch (error) {
    ElMessage.error(messageOf(error, '创建封场失败'))
  }
}

function floorDisplay(floorNo, fallback) {
  if (floorNo !== null && floorNo !== undefined && floorNo !== '') return `${floorNo}F`
  return fallback || '未分层'
}

function equipmentCount(room) {
  const text = room.equipmentSummary || ''
  if (!text.trim()) return 0
  return text.split(/[；;,，、]/).map((item) => item.trim()).filter(Boolean).length || 1
}

function roomNoText(room) {
  return room.roomNo || room.doorplateNo || room.roomCode || '--'
}

function displayVenueType(value) {
  if (!value) return '--'
  const matched = venueTypes.value.find((item) => [item.itemCode, item.itemName, item.itemValue].includes(value))
  return matched?.itemName || value
}

function liveMeta(room) {
  const live = room.live
  if (!live) return ''
  if (room.visualStatus === 'USING' && live.timeRange) return live.timeRange
  if (room.visualStatus === 'MAINTENANCE') return live.description || live.activityName || ''
  return ''
}

watch(selectedBuildingId, () => {
  resetVenueForm()
})

onMounted(async () => {
  if (route.query.keyword) query.keyword = String(route.query.keyword)
  await refreshAll()
})
</script>

<template>
  <div class="venue-resource-page venue-map-page">
    <section class="venue-map-shell" v-loading="loading || buildingLoading">
      <header class="venue-map-head">
        <div class="venue-map-title">
          <span class="venue-map-icon">
            <el-icon><OfficeBuilding /></el-icon>
          </span>
          <div>
            <h2>资源地图</h2>
            <p>{{ selectedBuilding?.buildingName || '主楼' }} · {{ floorRangeText }} · {{ basicFilteredVenues.length }} 间房间</p>
          </div>
        </div>

        <div class="venue-map-actions">
          <el-select
            v-if="buildings.length > 1"
            v-model="selectedBuildingId"
            class="building-select"
            size="large"
            @change="changeBuilding"
          >
            <el-option v-for="item in buildings" :key="item.id" :label="item.buildingName" :value="String(item.id)" />
          </el-select>
          <div class="view-switch" aria-label="切换布局">
            <button :class="{ active: viewMode === 'grid' }" type="button" title="卡片视图" @click="setViewMode('grid')">
              <el-icon><Grid /></el-icon>
            </button>
            <button :class="{ active: viewMode === 'list' }" type="button" title="列表视图" @click="setViewMode('list')">
              <el-icon><Menu /></el-icon>
            </button>
          </div>
          <el-button v-if="canManageVenueType" class="venue-ghost-button" @click="openVenueTypeDialog">房间类型</el-button>
          <el-button v-if="canManageVenue" class="venue-dark-button" :icon="Plus" @click="openVenueDialog()">新增房间</el-button>
        </div>
      </header>

      <section class="venue-map-filter">
        <el-input
          v-model="query.keyword"
          :prefix-icon="Search"
          clearable
          placeholder="搜索房间名称或编号..."
          @keyup.enter="search"
        />
        <el-select v-model="query.floorNo" clearable placeholder="全部楼层">
          <el-option v-for="item in floorOptions" :key="item" :label="floorDisplay(item)" :value="item" />
        </el-select>
        <el-select v-model="query.type" clearable placeholder="全部类型">
          <el-option v-for="item in typeOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
        <div class="status-pill-group">
          <button
            v-for="item in statusFilters"
            :key="item.key"
            class="status-filter-pill"
            :class="[visualStatusClass(item.key), { active: query.visualStatus === item.key }]"
            type="button"
            @click="selectVisualStatus(item.key)"
          >
            <el-icon v-if="item.icon"><Search /></el-icon>
            {{ item.label }} ({{ item.count }})
          </button>
        </div>
      </section>

      <section class="venue-status-strip">
        <button
          v-for="item in statusFilters"
          :key="`metric-${item.key}`"
          class="venue-status-metric"
          :class="visualStatusClass(item.key)"
          type="button"
          @click="selectVisualStatus(item.key)"
        >
          <span class="metric-color" />
          <span>{{ item.label }}</span>
          <strong>{{ item.count }}</strong>
        </button>
      </section>

      <section class="venue-map-summary">
        <span>容量 {{ totalCapacity }}</span>
        <span>设备 {{ totalEquipment }}</span>
        <span>楼层 {{ floorGroups.length }}</span>
        <button type="button" @click="refreshAll">
          <el-icon><Refresh /></el-icon>
          刷新
        </button>
      </section>

      <main v-if="floorGroups.length" class="floor-map-stack" :class="`is-${viewMode}`">
        <section v-for="floor in floorGroups" :key="floor.key" class="floor-map-panel">
          <header class="floor-map-head">
            <div class="floor-map-name">
              <strong>{{ floor.label }}</strong>
              <span>{{ floor.rooms.length }} 间</span>
            </div>
            <div class="floor-dot-row">
              <span v-if="floor.counts.OPEN" class="floor-dot is-open" /> <b v-if="floor.counts.OPEN">{{ floor.counts.OPEN }}</b>
              <span v-if="floor.counts.USING" class="floor-dot is-using" /> <b v-if="floor.counts.USING">{{ floor.counts.USING }}</b>
              <span v-if="floor.counts.MAINTENANCE" class="floor-dot is-maintenance" /> <b v-if="floor.counts.MAINTENANCE">{{ floor.counts.MAINTENANCE }}</b>
              <span v-if="floor.counts.DISABLED" class="floor-dot is-disabled" /> <b v-if="floor.counts.DISABLED">{{ floor.counts.DISABLED }}</b>
            </div>
            <el-icon class="floor-collapse-icon"><ArrowUp /></el-icon>
          </header>

          <div class="room-map-grid">
            <article
              v-for="room in floor.rooms"
              :key="room.id"
              class="room-map-card"
              :class="visualStatusClass(room.visualStatus)"
              tabindex="0"
              @click="openDetail(room)"
              @keyup.enter="openDetail(room)"
            >
              <span class="room-status-bar" />
              <div class="room-map-main">
                <div class="room-name-row">
                  <strong>{{ room.name }}</strong>
                  <span>{{ roomNoText(room) }}</span>
                </div>
                <span class="room-state">{{ room.visualStatusLabel }}</span>
                <p v-if="liveMeta(room)" class="room-live-meta">{{ liveMeta(room) }}</p>
              </div>
              <div class="room-map-stats">
                <span>
                  <el-icon><User /></el-icon>
                  <b>{{ room.capacity || 0 }}</b>
                </span>
                <span>
                  <el-icon><Box /></el-icon>
                  <b>{{ equipmentCount(room) }}</b>
                </span>
                <small v-if="viewMode === 'list' && room.openTime">开放时段 {{ formatTimeRange(room.openTime, room.closeTime) }}</small>
              </div>
              <button class="room-expand" type="button" title="查看详情" @click.stop="openDetail(room)">↗</button>
            </article>
          </div>
        </section>
      </main>

      <el-empty v-else class="venue-map-empty" description="当前筛选下暂无房间" />
    </section>

    <el-drawer
      v-model="detailVisible"
      size="min(520px, calc(100vw - 28px))"
      :with-header="false"
      append-to-body
      modal-class="venue-drawer-overlay"
      body-class="venue-drawer-body"
      class="venue-side-drawer venue-detail-drawer"
    >
      <div v-if="selectedRoom" class="drawer-title">
        <div>
          <h2>{{ selectedRoom.name }}</h2>
          <p>{{ selectedRoom.buildingName }} · {{ selectedRoom.floorLabel }} · {{ roomNoText(selectedRoom) }}</p>
        </div>
        <span class="resource-tag" :class="venueStatusClass(selectedRoom.status)">{{ venueStatusText(selectedRoom.status) }}</span>
      </div>

      <div v-if="selectedRoom" class="detail-grid">
        <div class="detail-item"><span>房间编码</span><strong>{{ selectedRoom.roomCode || '--' }}</strong></div>
        <div class="detail-item"><span>门牌号</span><strong>{{ selectedRoom.doorplateNo || roomNoText(selectedRoom) }}</strong></div>
        <div class="detail-item"><span>房间类型</span><strong>{{ displayVenueType(selectedRoom.type) }}</strong></div>
        <div class="detail-item"><span>容量</span><strong>{{ selectedRoom.capacity || 0 }} 人</strong></div>
        <div class="detail-item"><span>面积</span><strong>{{ selectedRoom.areaSquareMeters || '--' }} ㎡</strong></div>
        <div class="detail-item"><span>开放时间</span><strong>{{ formatTimeRange(selectedRoom.openTime, selectedRoom.closeTime) }}</strong></div>
        <div class="detail-item"><span>周期排课</span><strong>{{ binaryText(selectedRoom.supportsRecurring) }}</strong></div>
        <div class="detail-item" style="grid-column: 1 / -1;"><span>设备摘要</span><strong>{{ selectedRoom.equipmentSummary || '暂无设备摘要' }}</strong></div>
        <div class="detail-item" style="grid-column: 1 / -1;"><span>位置说明</span><strong>{{ selectedRoom.location || selectedRoom.description || '--' }}</strong></div>
      </div>

      <div v-if="selectedRoom" class="drawer-actions">
        <el-button v-if="canManageVenue" :icon="EditPen" @click="openVenueEditorFromDetail">编辑房间</el-button>
        <el-button :icon="Setting" @click="openEquipment(selectedRoom)">设备配置</el-button>
        <el-button v-if="canManageVenue" :icon="Lock" @click="openBlockDialogFromDetail">新建封场</el-button>
        <el-button v-if="canDeleteVenue" type="danger" plain @click="removeVenue(selectedRoom)">删除</el-button>
      </div>
    </el-drawer>

    <el-drawer
      v-model="equipmentVisible"
      size="min(1040px, calc(100vw - 28px))"
      :with-header="false"
      append-to-body
      modal-class="venue-drawer-overlay"
      body-class="venue-drawer-body"
      class="venue-side-drawer venue-equipment-drawer"
    >
      <div class="drawer-title">
        <div>
          <h2>房间设备配置</h2>
          <p>{{ selectedRoom?.name || '--' }} · 已绑定 {{ boundEquipmentItems.length }} 个设备</p>
        </div>
        <el-button v-if="canManageVenue" class="venue-dark-button" :icon="Plus" @click="openAddEquipmentDialog">添加设备</el-button>
      </div>

      <section class="equipment-bound-filter">
        <el-input
          v-model="equipmentFilter.keyword"
          :prefix-icon="Search"
          clearable
          placeholder="搜索设备名称、编码或备注"
        />
        <el-select v-model="equipmentFilter.category" clearable placeholder="全部分类">
          <el-option v-for="item in equipmentCategories" :key="item" :label="item" :value="item" />
        </el-select>
        <el-select v-model="equipmentFilter.reservableFlag" clearable placeholder="可预约">
          <el-option label="可预约" :value="1" />
          <el-option label="不可预约" :value="0" />
        </el-select>
        <el-select v-model="equipmentFilter.conflictFlag" clearable placeholder="冲突判断">
          <el-option label="参与冲突" :value="1" />
          <el-option label="不参与" :value="0" />
        </el-select>
        <el-select v-model="equipmentFilter.status" clearable placeholder="配置状态">
          <el-option label="启用" :value="1" />
          <el-option label="停用" :value="0" />
        </el-select>
        <el-button @click="resetEquipmentFilter">重置</el-button>
      </section>

      <el-table
        v-if="boundEquipmentItems.length"
        class="equipment-editor-table"
        :data="filteredBoundEquipmentItems"
        v-loading="equipmentLoading"
        height="calc(100vh - 300px)"
        table-layout="fixed"
        empty-text="暂无绑定设备"
      >
        <el-table-column label="设备" min-width="220" show-overflow-tooltip>
          <template #default="{ row }">
            <div class="equipment-name-cell">
              <strong>{{ row.equipmentName }}</strong>
              <span>{{ row.equipmentCode || '--' }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="分类" width="132">
          <template #default="{ row }">
            <div class="equipment-meta-cell">
              <span>{{ row.equipmentCategory || '--' }}</span>
              <small>{{ row.unitName || '台' }}</small>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="可预约" width="100">
          <template #default="{ row }">
            <el-switch
              v-if="editingEquipmentId === row.equipmentId"
              v-model="row.reservableFlag"
              :active-value="1"
              :inactive-value="0"
            />
            <span v-else class="resource-tag" :class="Number(row.reservableFlag) === 1 ? 'is-success' : 'is-muted'">
              {{ binaryText(row.reservableFlag) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="冲突" width="100">
          <template #default="{ row }">
            <el-switch
              v-if="editingEquipmentId === row.equipmentId"
              v-model="row.conflictFlag"
              :active-value="1"
              :inactive-value="0"
            />
            <span v-else class="resource-tag" :class="Number(row.conflictFlag) === 1 ? 'is-info' : 'is-muted'">
              {{ Number(row.conflictFlag) === 1 ? '参与' : '不参与' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="92">
          <template #default="{ row }">
            <el-switch
              v-if="editingEquipmentId === row.equipmentId"
              v-model="row.status"
              :active-value="1"
              :inactive-value="0"
            />
            <span v-else class="resource-tag" :class="Number(row.status) === 1 ? 'is-success' : 'is-muted'">
              {{ Number(row.status) === 1 ? '启用' : '停用' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="备注" min-width="150" show-overflow-tooltip>
          <template #default="{ row }">
            <el-input v-if="editingEquipmentId === row.equipmentId" v-model="row.remark" placeholder="当前房间内的设备备注" />
            <span v-else>{{ row.remark || '--' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <template v-if="canManageVenue">
              <el-button
                v-if="editingEquipmentId !== row.equipmentId"
                link
                type="primary"
                :icon="EditPen"
                @click="startEditEquipment(row)"
              >
                编辑
              </el-button>
              <el-button v-else link type="success" @click="finishEditEquipment">完成</el-button>
              <el-button link type="danger" :icon="Delete" @click="removeBoundEquipment(row)">移除</el-button>
            </template>
            <span v-else class="resource-tag is-muted">只读</span>
          </template>
        </el-table-column>
      </el-table>

      <el-empty
        v-if="!equipmentLoading && !boundEquipmentItems.length"
        class="equipment-empty"
        description="当前房间暂无绑定设备"
      >
        <el-button v-if="canManageVenue" class="venue-dark-button" :icon="Plus" @click="openAddEquipmentDialog">添加设备</el-button>
      </el-empty>

      <div class="drawer-actions">
        <el-button @click="equipmentVisible = false">取消</el-button>
        <el-button v-if="canManageVenue" type="primary" :loading="savingEquipment" @click="saveVenueEquipment">保存配置</el-button>
      </div>
    </el-drawer>

    <el-dialog
      v-model="equipmentAddDialog"
      title="添加设备"
      width="920px"
      append-to-body
      class="venue-form-dialog equipment-add-dialog"
    >
      <section class="equipment-add-filter">
        <el-input
          v-model="equipmentCatalogQuery.keyword"
          :prefix-icon="Search"
          clearable
          placeholder="搜索设备名称、编码或说明"
          @keyup.enter="searchEquipmentCatalog"
        />
        <el-select v-model="equipmentCatalogQuery.equipmentCategory" clearable placeholder="全部分类">
          <el-option v-for="item in equipmentCategories" :key="item" :label="item" :value="item" />
        </el-select>
        <el-select v-model="equipmentCatalogQuery.status" clearable placeholder="设备状态">
          <el-option label="启用" :value="1" />
          <el-option label="停用" :value="0" />
        </el-select>
        <el-button :icon="Search" @click="searchEquipmentCatalog">查询</el-button>
        <el-button @click="resetEquipmentCatalogQuery">重置</el-button>
      </section>

      <el-table
        ref="equipmentCatalogTableRef"
        class="equipment-catalog-picker-table"
        :data="availableEquipmentCatalogRows"
        v-loading="equipmentCatalogLoading"
        height="360"
        table-layout="fixed"
        row-key="id"
        @selection-change="handleEquipmentCatalogSelection"
      >
        <el-table-column type="selection" width="48" fixed="left" reserve-selection />
        <el-table-column label="设备" min-width="220" show-overflow-tooltip>
          <template #default="{ row }">
            <div class="equipment-name-cell">
              <strong>{{ row.equipmentName }}</strong>
              <span>{{ row.equipmentCode || '--' }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="分类" width="132">
          <template #default="{ row }">
            <div class="equipment-meta-cell">
              <span>{{ row.equipmentCategory || '--' }}</span>
              <small>{{ row.unitName || '台' }}</small>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="可预约" width="92">
          <template #default="{ row }">
            <span class="resource-tag" :class="Number(row.reservableFlag) === 1 ? 'is-success' : 'is-muted'">
              {{ binaryText(row.reservableFlag) }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="冲突" width="92">
          <template #default="{ row }">
            <span class="resource-tag" :class="Number(row.conflictFlag) === 1 ? 'is-info' : 'is-muted'">
              {{ Number(row.conflictFlag) === 1 ? '参与' : '不参与' }}
            </span>
          </template>
        </el-table-column>
        <el-table-column prop="description" label="说明" min-width="160" show-overflow-tooltip />
      </el-table>

      <div class="equipment-add-pagination">
        <el-pagination
          :total="equipmentCatalogQuery.total"
          :current-page="equipmentCatalogQuery.page"
          :page-size="equipmentCatalogQuery.size"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          @current-change="changeEquipmentCatalogPage"
          @size-change="changeEquipmentCatalogSize"
        />
      </div>

      <template #footer>
        <span class="equipment-add-summary">已选择 {{ equipmentAddSelection.length }} 个设备</span>
        <el-button @click="closeAddEquipmentDialog">取消</el-button>
        <el-button type="primary" :disabled="!equipmentAddSelection.length" @click="addSelectedEquipment">批量绑定</el-button>
      </template>
    </el-dialog>

    <el-dialog v-if="canManageBuilding" v-model="buildingDialog" :title="buildingForm.id ? '编辑楼栋' : '新增楼栋'" width="620px">
      <el-form label-width="96px">
        <el-form-item label="楼栋编码"><el-input v-model="buildingForm.buildingCode" placeholder="例如 CENTER_MAIN" /></el-form-item>
        <el-form-item label="楼栋名称"><el-input v-model="buildingForm.buildingName" placeholder="例如 老干部活动中心主楼" /></el-form-item>
        <el-form-item label="园区编码"><el-input v-model="buildingForm.campusCode" /></el-form-item>
        <el-form-item label="地址"><el-input v-model="buildingForm.address" /></el-form-item>
        <el-form-item label="总楼层"><el-input-number v-model="buildingForm.floorCount" :min="0" :max="200" /></el-form-item>
        <el-form-item label="状态"><el-switch v-model="buildingForm.status" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item label="说明"><el-input v-model="buildingForm.description" type="textarea" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="buildingDialog = false">取消</el-button>
        <el-button type="primary" @click="saveBuilding">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-if="canManageVenue"
      v-model="venueDialog"
      :title="venueForm.id ? '编辑房间' : '新增房间'"
      width="760px"
      append-to-body
      class="venue-form-dialog"
    >
      <el-form label-width="106px">
        <el-form-item label="所属楼栋">
          <el-select v-model="venueForm.buildingId" style="width: 100%" placeholder="选择楼栋">
            <el-option v-for="item in activeBuildings" :key="item.id" :label="`${item.buildingName} (${item.buildingCode})`" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="楼层">
          <el-input-number v-model="venueForm.floorNo" :min="0" :max="200" />
        </el-form-item>
        <el-form-item label="房间号"><el-input v-model="venueForm.roomNo" placeholder="例如 301" /></el-form-item>
        <el-form-item label="门牌号"><el-input v-model="venueForm.doorplateNo" placeholder="例如 301" /></el-form-item>
        <el-form-item label="房间名称"><el-input v-model="venueForm.name" placeholder="例如 舞蹈活动室" /></el-form-item>
        <el-form-item label="房间类型">
          <div class="venue-type-row">
            <el-select v-model="venueForm.type" filterable placeholder="选择房间类型">
              <el-option
                v-for="item in activeVenueTypes"
                :key="item.itemCode"
                :label="item.itemName"
                :value="item.itemCode"
              />
              <el-option
                v-if="venueForm.type && !activeVenueTypes.some((item) => item.itemCode === venueForm.type)"
                :label="displayVenueType(venueForm.type)"
                :value="venueForm.type"
              />
            </el-select>
            <el-button v-if="canManageVenueType" class="venue-ghost-button" @click="openVenueTypeDialog">房间类型</el-button>
          </div>
        </el-form-item>
        <el-form-item label="容量"><el-input-number v-model="venueForm.capacity" :min="1" :max="1000" /></el-form-item>
        <el-form-item label="面积"><el-input-number v-model="venueForm.areaSquareMeters" :min="0" :precision="2" /></el-form-item>
        <el-form-item label="位置说明"><el-input v-model="venueForm.location" /></el-form-item>
        <el-form-item label="开放时间">
          <div class="venue-time-row">
            <el-select v-model="venueForm.openTime" filterable placeholder="开始时间">
              <el-option v-for="item in timeOptions" :key="`open-${item}`" :label="item" :value="item" />
            </el-select>
            <span class="time-separator">至</span>
            <el-select v-model="venueForm.closeTime" filterable placeholder="结束时间">
              <el-option v-for="item in timeOptions" :key="`close-${item}`" :label="item" :value="item" />
            </el-select>
            <el-button class="venue-ghost-button" @click="setAllDayOpen">全天开放</el-button>
          </div>
        </el-form-item>
        <el-form-item label="周期排课"><el-switch v-model="venueForm.supportsRecurring" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item label="状态"><el-switch v-model="venueForm.status" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item label="说明"><el-input v-model="venueForm.description" type="textarea" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="venueDialog = false">取消</el-button>
        <el-button type="primary" @click="saveVenue">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-if="canManageVenueType"
      v-model="venueTypeDialog"
      title="房间类型"
      width="860px"
      append-to-body
      class="venue-form-dialog venue-type-dialog"
    >
      <section class="venue-type-manager">
        <el-form class="venue-type-form" label-width="76px">
          <el-form-item label="类型名称">
            <el-input v-model="venueTypeForm.itemName" placeholder="例如 书画学习" />
          </el-form-item>
          <el-form-item label="类型编码">
            <el-input v-model="venueTypeForm.itemCode" placeholder="例如 PAINTING_STUDY" />
          </el-form-item>
          <el-form-item label="排序">
            <el-input-number v-model="venueTypeForm.sortNo" :min="1" :max="999" />
          </el-form-item>
          <el-form-item label="状态">
            <el-switch v-model="venueTypeForm.status" :active-value="1" :inactive-value="0" active-text="启用" inactive-text="停用" />
          </el-form-item>
          <el-form-item label="备注" class="is-wide">
            <el-input v-model="venueTypeForm.remark" placeholder="可填写使用场景" />
          </el-form-item>
          <div class="venue-type-actions">
            <el-button @click="resetVenueTypeForm">清空</el-button>
            <el-button type="primary" @click="saveVenueType">{{ venueTypeForm.id ? '保存修改' : '新增类型' }}</el-button>
          </div>
        </el-form>

        <el-table class="venue-type-table" :data="venueTypeList" v-loading="venueTypeLoading" max-height="360">
          <el-table-column prop="itemName" label="类型名称" min-width="140" />
          <el-table-column prop="itemCode" label="类型编码" min-width="150" />
          <el-table-column prop="sortNo" label="排序" width="80" />
          <el-table-column label="状态" width="92">
            <template #default="{ row }">
              <span class="resource-tag" :class="Number(row.status) === 1 ? 'is-success' : 'is-muted'">
                {{ Number(row.status) === 1 ? '启用' : '停用' }}
              </span>
            </template>
          </el-table-column>
          <el-table-column prop="remark" label="备注" min-width="160" show-overflow-tooltip />
          <el-table-column label="操作" width="150" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" :icon="EditPen" @click="editVenueType(row)">编辑</el-button>
              <el-button link type="danger" :icon="Delete" @click="removeVenueType(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </section>
      <template #footer>
        <el-button @click="venueTypeDialog = false">关闭</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-if="canManageVenue"
      v-model="blockDialog"
      title="新建封场"
      width="560px"
      append-to-body
      class="venue-form-dialog"
    >
      <el-form label-width="92px">
        <el-form-item label="场地">
          <el-select v-model="blockForm.venueId" style="width: 100%" filterable>
            <el-option v-for="item in venues" :key="item.id" :label="`${item.name} · ${item.floorLabel || ''} ${item.roomNo || ''}`" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="类型">
          <el-select v-model="blockForm.blockType" style="width: 100%">
            <el-option v-for="item in blockTypeOptions.filter((i) => i.value)" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="名称"><el-input v-model="blockForm.blockName" /></el-form-item>
        <el-form-item label="时间">
          <el-date-picker
            v-model="blockForm.timeRange"
            type="datetimerange"
            value-format="YYYY-MM-DDTHH:mm:ss"
            start-placeholder="开始时间"
            end-placeholder="结束时间"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="原因"><el-input v-model="blockForm.reason" type="textarea" :rows="3" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="blockDialog = false">取消</el-button>
        <el-button type="primary" @click="createBlock">确认封场</el-button>
      </template>
    </el-dialog>
  </div>
</template>
