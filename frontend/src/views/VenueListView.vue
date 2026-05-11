<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import http from '../api/http'
import { useAuthStore } from '../stores/auth'
import { DataLine, Grid, OfficeBuilding, SetUp } from '@element-plus/icons-vue'

const authStore = useAuthStore()
const loading = ref(false)
const activeTab = ref('buildings')

const buildings = ref([])
const buildingOptions = ref([])
const venues = ref([])
const equipmentCatalog = ref([])

const buildingQuery = reactive({
  keyword: '',
  status: ''
})

const venueQuery = reactive({
  keyword: '',
  buildingId: null,
  status: ''
})

const equipmentQuery = reactive({
  keyword: '',
  equipmentCategory: '',
  status: ''
})

const buildingPage = reactive({ current: 1, size: 10, total: 0 })
const venuePage = reactive({ current: 1, size: 10, total: 0 })
const equipmentPage = reactive({ current: 1, size: 10, total: 0 })

const buildingDialog = ref(false)
const buildingForm = reactive({
  id: null,
  buildingCode: '',
  buildingName: '',
  campusCode: '',
  address: '',
  floorCount: 6,
  status: 1,
  description: ''
})

const venueDialog = ref(false)
const venueForm = reactive({
  id: null,
  buildingId: null,
  floorNo: 3,
  floorLabel: '3层',
  roomNo: '',
  roomCode: '',
  doorplateNo: '',
  name: '',
  type: '',
  capacity: 30,
  areaSquareMeters: null,
  location: '',
  openTime: '08:00',
  closeTime: '18:00',
  status: 1,
  supportsRecurring: 1,
  minBookingMinutes: null,
  maxBookingMinutes: null,
  managerUserId: null,
  description: ''
})

const equipmentDialog = ref(false)
const equipmentForm = reactive({
  id: null,
  equipmentCode: '',
  equipmentName: '',
  equipmentCategory: '',
  unitName: '台',
  reservableFlag: 1,
  conflictFlag: 1,
  status: 1,
  description: ''
})

const venueEquipmentDialog = ref(false)
const equipmentEditingVenue = ref(null)
const venueEquipmentItems = ref([])

const buildingCount = computed(() => buildingPage.total)
const activeBuildingCount = computed(() => buildingOptions.value.length)
const roomCount = computed(() => venuePage.total)
const equipmentCount = computed(() => equipmentPage.total)
const totalCapacity = computed(() => venues.value.reduce((sum, item) => sum + (Number(item.capacity) || 0), 0))

const statusOptions = [
  { label: '全部状态', value: '' },
  { label: '启用', value: 1 },
  { label: '停用', value: 0 }
]

const buildRequestId = (prefix) => `${prefix}-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`

const requestHeaders = (prefix) => ({
  headers: {
    'X-Request-Id': buildRequestId(prefix)
  }
})

const normalizeFilter = (value) => value === '' || value === null ? undefined : value

const pageRecords = (res) => res.data?.records || []

const resetBuildingForm = () => {
  Object.assign(buildingForm, {
    id: null,
    buildingCode: '',
    buildingName: '',
    campusCode: '',
    address: '',
    floorCount: 6,
    status: 1,
    description: ''
  })
}

const resetVenueForm = () => {
  Object.assign(venueForm, {
    id: null,
    buildingId: buildingOptions.value[0]?.id || buildings.value[0]?.id || null,
    floorNo: 3,
    floorLabel: '3层',
    roomNo: '',
    roomCode: '',
    doorplateNo: '',
    name: '',
    type: '',
    capacity: 30,
    areaSquareMeters: null,
    location: '',
    openTime: '08:00',
    closeTime: '18:00',
    status: 1,
    supportsRecurring: 1,
    minBookingMinutes: null,
    maxBookingMinutes: null,
    managerUserId: null,
    description: ''
  })
}

const resetEquipmentForm = () => {
  Object.assign(equipmentForm, {
    id: null,
    equipmentCode: '',
    equipmentName: '',
    equipmentCategory: '',
    unitName: '台',
    reservableFlag: 1,
    conflictFlag: 1,
    status: 1,
    description: ''
  })
}

const loadBuildingOptions = async () => {
  const res = await http.get('/admin/buildings', { params: { page: 1, pageSize: 500, status: 1 } })
  buildingOptions.value = pageRecords(res)
}

const loadBuildings = async () => {
  const res = await http.get('/admin/buildings', {
    params: {
      page: buildingPage.current,
      pageSize: buildingPage.size,
      keyword: buildingQuery.keyword || undefined,
      status: normalizeFilter(buildingQuery.status)
    }
  })
  buildings.value = pageRecords(res)
  buildingPage.total = res.data?.total || 0
}

const loadVenues = async () => {
  const res = await http.get('/venues', {
    params: {
      page: venuePage.current,
      pageSize: venuePage.size,
      keyword: venueQuery.keyword || undefined,
      buildingId: normalizeFilter(venueQuery.buildingId),
      status: normalizeFilter(venueQuery.status)
    }
  })
  venues.value = pageRecords(res)
  venuePage.total = res.data?.total || 0
}

const loadEquipmentCatalog = async () => {
  const res = await http.get('/admin/equipment-catalog', {
    params: {
      page: equipmentPage.current,
      pageSize: equipmentPage.size,
      keyword: equipmentQuery.keyword || undefined,
      equipmentCategory: equipmentQuery.equipmentCategory || undefined,
      status: normalizeFilter(equipmentQuery.status)
    }
  })
  equipmentCatalog.value = pageRecords(res)
  equipmentPage.total = res.data?.total || 0
}

const loadAll = async () => {
  loading.value = true
  try {
    await Promise.all([loadBuildings(), loadBuildingOptions(), loadVenues(), loadEquipmentCatalog()])
  } finally {
    loading.value = false
  }
}

const searchBuildings = async () => {
  buildingPage.current = 1
  await loadBuildings()
}

const resetBuildingQuery = async () => {
  Object.assign(buildingQuery, { keyword: '', status: '' })
  await searchBuildings()
}

const searchVenues = async () => {
  venuePage.current = 1
  await loadVenues()
}

const resetVenueQuery = async () => {
  Object.assign(venueQuery, { keyword: '', buildingId: null, status: '' })
  await searchVenues()
}

const searchEquipmentCatalog = async () => {
  equipmentPage.current = 1
  await loadEquipmentCatalog()
}

const resetEquipmentQuery = async () => {
  Object.assign(equipmentQuery, { keyword: '', equipmentCategory: '', status: '' })
  await searchEquipmentCatalog()
}

const changeBuildingPage = async (current) => {
  buildingPage.current = current
  await loadBuildings()
}

const changeVenuePage = async (current) => {
  venuePage.current = current
  await loadVenues()
}

const changeEquipmentPage = async (current) => {
  equipmentPage.current = current
  await loadEquipmentCatalog()
}

const editBuilding = (row) => {
  Object.assign(buildingForm, { ...row })
  buildingDialog.value = true
}

const saveBuilding = async () => {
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
    ElMessage.success('楼栋更新成功')
  } else {
    await http.post('/admin/buildings', payload, requestHeaders('building-create'))
    ElMessage.success('楼栋新增成功')
  }
  buildingDialog.value = false
  resetBuildingForm()
  await loadAll()
}

const removeBuilding = async (row) => {
  await ElMessageBox.confirm(`确认删除楼栋“${row.buildingName}”吗？`, '删除确认', { type: 'warning' })
  await http.delete(`/admin/buildings/${row.id}`)
  ElMessage.success('删除成功')
  await loadAll()
}

const openVenueDialog = (row = null) => {
  resetVenueForm()
  if (row) {
    Object.assign(venueForm, { ...row })
  }
  venueDialog.value = true
}

const saveVenue = async () => {
  const payload = {
    buildingId: venueForm.buildingId,
    floorNo: venueForm.floorNo,
    floorLabel: venueForm.floorLabel,
    roomNo: venueForm.roomNo,
    roomCode: venueForm.roomCode,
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
  }
  if (venueForm.id) {
    await http.put(`/venues/${venueForm.id}`, payload)
    ElMessage.success('房间更新成功')
  } else {
    await http.post('/venues', payload, requestHeaders('venue-create'))
    ElMessage.success('房间新增成功')
  }
  venueDialog.value = false
  resetVenueForm()
  await loadAll()
}

const removeVenue = async (row) => {
  await ElMessageBox.confirm(`确认删除房间“${row.name}”吗？`, '删除确认', { type: 'warning' })
  await http.delete(`/venues/${row.id}`)
  ElMessage.success('删除成功')
  await loadAll()
}

const editEquipment = (row) => {
  Object.assign(equipmentForm, { ...row })
  equipmentDialog.value = true
}

const saveEquipment = async () => {
  const payload = {
    equipmentCode: equipmentForm.equipmentCode,
    equipmentName: equipmentForm.equipmentName,
    equipmentCategory: equipmentForm.equipmentCategory,
    unitName: equipmentForm.unitName,
    reservableFlag: equipmentForm.reservableFlag,
    conflictFlag: equipmentForm.conflictFlag,
    status: equipmentForm.status,
    description: equipmentForm.description
  }
  if (equipmentForm.id) {
    await http.put(`/admin/equipment-catalog/${equipmentForm.id}`, payload)
    ElMessage.success('设备更新成功')
  } else {
    await http.post('/admin/equipment-catalog', payload, requestHeaders('equipment-create'))
    ElMessage.success('设备新增成功')
  }
  equipmentDialog.value = false
  resetEquipmentForm()
  await loadAll()
}

const removeEquipment = async (row) => {
  await ElMessageBox.confirm(`确认删除设备“${row.equipmentName}”吗？`, '删除确认', { type: 'warning' })
  await http.delete(`/admin/equipment-catalog/${row.id}`)
  ElMessage.success('删除成功')
  await loadAll()
}

const configureVenueEquipment = async (row) => {
  equipmentEditingVenue.value = row
  const res = await http.get(`/admin/venues/${row.id}/equipment`)
  venueEquipmentItems.value = res.data.map((item) => ({ ...item }))
  venueEquipmentDialog.value = true
}

const saveVenueEquipment = async () => {
  if (!equipmentEditingVenue.value) return
  await http.put(`/admin/venues/${equipmentEditingVenue.value.id}/equipment`, {
    items: venueEquipmentItems.value
      .filter((item) => Number(item.quantityTotal || 0) > 0)
      .map((item) => ({
        equipmentId: item.equipmentId,
        quantityTotal: Number(item.quantityTotal || 0),
        quantityAvailable: Number(item.quantityAvailable ?? item.quantityTotal ?? 0),
        reservableFlag: item.reservableFlag,
        conflictFlag: item.conflictFlag,
        status: item.status,
        remark: item.remark
      }))
  })
  ElMessage.success('房间设备保存成功')
  venueEquipmentDialog.value = false
  await loadAll()
}

onMounted(async () => {
  await loadAll()
  resetVenueForm()
})
</script>

<template>
  <div>
    <div class="oa-toolbar">
      <div>
        <h3 class="oa-title">设施资源管理</h3>
        <p class="oa-subtitle">统一维护楼栋、楼层、房间与设备资源，为后续活动编排和小程序展示提供稳定数据基础</p>
      </div>
      <el-tag type="success" effect="plain">楼栋 {{ buildingCount }} / 房间 {{ roomCount }} / 设备 {{ equipmentCount }}</el-tag>
    </div>

    <div class="oa-summary-grid">
      <div class="oa-summary-card">
        <div class="oa-summary-label"><el-icon><OfficeBuilding /></el-icon>楼栋总数</div>
        <div class="oa-summary-value">{{ buildingCount }}</div>
        <div class="oa-summary-hint">已启用 {{ activeBuildingCount }} 个楼栋</div>
      </div>
      <div class="oa-summary-card">
        <div class="oa-summary-label"><el-icon><Grid /></el-icon>房间总数</div>
        <div class="oa-summary-value">{{ roomCount }}</div>
        <div class="oa-summary-hint">支持按楼栋、楼层、门牌号组织</div>
      </div>
      <div class="oa-summary-card">
        <div class="oa-summary-label"><el-icon><DataLine /></el-icon>本页容量</div>
        <div class="oa-summary-value">{{ totalCapacity }}</div>
        <div class="oa-summary-hint">当前房间列表页可承载人数</div>
      </div>
      <div class="oa-summary-card">
        <div class="oa-summary-label"><el-icon><SetUp /></el-icon>设备种类</div>
        <div class="oa-summary-value">{{ equipmentCount }}</div>
        <div class="oa-summary-hint">房间设备资源目录总数</div>
      </div>
    </div>

    <div class="oa-panel">
      <el-tabs v-model="activeTab">
        <el-tab-pane label="楼栋管理" name="buildings">
          <div class="resource-header">
            <div class="resource-hint">维护楼栋基础信息，用于房间归属、筛选和展示</div>
            <el-button v-if="authStore.canManageUsers" type="primary" @click="resetBuildingForm(); buildingDialog = true">新增楼栋</el-button>
          </div>
          <div class="resource-filters">
            <el-input v-model="buildingQuery.keyword" clearable placeholder="楼栋编码 / 名称 / 地址" @keyup.enter="searchBuildings" />
            <el-select v-model="buildingQuery.status" placeholder="状态" clearable>
              <el-option v-for="item in statusOptions" :key="item.label" :label="item.label" :value="item.value" />
            </el-select>
            <el-button type="primary" @click="searchBuildings">查询</el-button>
            <el-button @click="resetBuildingQuery">重置</el-button>
          </div>
          <el-table class="oa-table-animated" :data="buildings" v-loading="loading" border table-layout="auto">
            <el-table-column prop="buildingCode" label="楼栋编码" width="120" />
            <el-table-column prop="buildingName" label="楼栋名称" width="150" />
            <el-table-column prop="campusCode" label="园区编码" width="120" />
            <el-table-column prop="address" label="地址" min-width="180" />
            <el-table-column prop="floorCount" label="总楼层" width="100" />
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag :type="row.status === 1 ? 'success' : 'info'">{{ row.status === 1 ? '启用' : '停用' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="description" label="说明" min-width="180" show-overflow-tooltip />
            <el-table-column v-if="authStore.canManageUsers" label="操作" width="150" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" @click="editBuilding(row)">编辑</el-button>
                <el-button link type="danger" @click="removeBuilding(row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="resource-pagination">
            <el-pagination
              :total="buildingPage.total"
              :current-page="buildingPage.current"
              :page-size="buildingPage.size"
              layout="total, prev, pager, next"
              @current-change="changeBuildingPage"
            />
          </div>
        </el-tab-pane>

        <el-tab-pane label="房间场地" name="venues">
          <div class="resource-header">
            <div class="resource-hint">房间场地是排课和预约的真正落点，必须维护到楼栋、楼层、房间号和门牌号</div>
            <el-button v-if="authStore.canOperate" type="primary" @click="openVenueDialog()">新增房间</el-button>
          </div>
          <div class="resource-filters">
            <el-input v-model="venueQuery.keyword" clearable placeholder="房间名称 / 类型 / 门牌 / 设备" @keyup.enter="searchVenues" />
            <el-select v-model="venueQuery.buildingId" placeholder="所属楼栋" clearable>
              <el-option v-for="item in buildingOptions" :key="item.id" :label="`${item.buildingName} (${item.buildingCode})`" :value="item.id" />
            </el-select>
            <el-select v-model="venueQuery.status" placeholder="状态" clearable>
              <el-option v-for="item in statusOptions" :key="item.label" :label="item.label" :value="item.value" />
            </el-select>
            <el-button type="primary" @click="searchVenues">查询</el-button>
            <el-button @click="resetVenueQuery">重置</el-button>
          </div>
          <el-table class="oa-table-animated" :data="venues" v-loading="loading" border table-layout="auto">
            <el-table-column prop="buildingName" label="楼栋" width="120" />
            <el-table-column prop="floorLabel" label="楼层" width="100" />
            <el-table-column prop="roomNo" label="房间号" width="110" />
            <el-table-column prop="doorplateNo" label="门牌号" width="120" />
            <el-table-column prop="name" label="房间名称" width="160" />
            <el-table-column prop="type" label="类型" width="130" />
            <el-table-column prop="capacity" label="容量" width="90" />
            <el-table-column prop="location" label="位置说明" min-width="160" show-overflow-tooltip />
            <el-table-column prop="equipmentSummary" label="设备摘要" min-width="220" show-overflow-tooltip />
            <el-table-column label="开放时间" width="160">
              <template #default="{ row }">{{ row.openTime }} - {{ row.closeTime }}</template>
            </el-table-column>
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag :type="row.status === 1 ? 'success' : 'info'">{{ row.status === 1 ? '启用' : '停用' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column v-if="authStore.canOperate" label="操作" width="220" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" @click="openVenueDialog(row)">编辑</el-button>
                <el-button link type="success" @click="configureVenueEquipment(row)">设备配置</el-button>
                <el-button v-if="authStore.canManageUsers" link type="danger" @click="removeVenue(row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="resource-pagination">
            <el-pagination
              :total="venuePage.total"
              :current-page="venuePage.current"
              :page-size="venuePage.size"
              layout="total, prev, pager, next"
              @current-change="changeVenuePage"
            />
          </div>
        </el-tab-pane>

        <el-tab-pane label="设备目录" name="equipment">
          <div class="resource-header">
            <div class="resource-hint">维护标准设备目录，供房间绑定和后续设备使用码扩展</div>
            <el-button v-if="authStore.canManageUsers" type="primary" @click="resetEquipmentForm(); equipmentDialog = true">新增设备</el-button>
          </div>
          <div class="resource-filters">
            <el-input v-model="equipmentQuery.keyword" clearable placeholder="设备编码 / 名称 / 说明" @keyup.enter="searchEquipmentCatalog" />
            <el-input v-model="equipmentQuery.equipmentCategory" clearable placeholder="设备分类" @keyup.enter="searchEquipmentCatalog" />
            <el-select v-model="equipmentQuery.status" placeholder="状态" clearable>
              <el-option v-for="item in statusOptions" :key="item.label" :label="item.label" :value="item.value" />
            </el-select>
            <el-button type="primary" @click="searchEquipmentCatalog">查询</el-button>
            <el-button @click="resetEquipmentQuery">重置</el-button>
          </div>
          <el-table class="oa-table-animated" :data="equipmentCatalog" v-loading="loading" border table-layout="auto">
            <el-table-column prop="equipmentCode" label="设备编码" width="140" />
            <el-table-column prop="equipmentName" label="设备名称" width="150" />
            <el-table-column prop="equipmentCategory" label="设备分类" width="140" />
            <el-table-column prop="unitName" label="单位" width="80" />
            <el-table-column label="可预约" width="90">
              <template #default="{ row }">
                <el-tag :type="row.reservableFlag === 1 ? 'success' : 'info'">{{ row.reservableFlag === 1 ? '是' : '否' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="参与冲突" width="100">
              <template #default="{ row }">
                <el-tag :type="row.conflictFlag === 1 ? 'warning' : 'info'">{{ row.conflictFlag === 1 ? '是' : '否' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag :type="row.status === 1 ? 'success' : 'info'">{{ row.status === 1 ? '启用' : '停用' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="description" label="说明" min-width="200" show-overflow-tooltip />
            <el-table-column v-if="authStore.canManageUsers" label="操作" width="150" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" @click="editEquipment(row)">编辑</el-button>
                <el-button link type="danger" @click="removeEquipment(row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="resource-pagination">
            <el-pagination
              :total="equipmentPage.total"
              :current-page="equipmentPage.current"
              :page-size="equipmentPage.size"
              layout="total, prev, pager, next"
              @current-change="changeEquipmentPage"
            />
          </div>
        </el-tab-pane>
      </el-tabs>
    </div>

    <el-dialog v-if="authStore.canManageUsers" v-model="buildingDialog" :title="buildingForm.id ? '编辑楼栋' : '新增楼栋'" width="620px">
      <el-form label-width="100px">
        <el-form-item label="楼栋编码"><el-input v-model="buildingForm.buildingCode" placeholder="例如 A / B / MAIN" /></el-form-item>
        <el-form-item label="楼栋名称"><el-input v-model="buildingForm.buildingName" placeholder="例如 A座" /></el-form-item>
        <el-form-item label="园区编码"><el-input v-model="buildingForm.campusCode" /></el-form-item>
        <el-form-item label="地址"><el-input v-model="buildingForm.address" /></el-form-item>
        <el-form-item label="总楼层"><el-input-number v-model="buildingForm.floorCount" :min="1" :max="100" /></el-form-item>
        <el-form-item label="楼栋状态"><el-switch v-model="buildingForm.status" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item label="说明"><el-input v-model="buildingForm.description" type="textarea" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="buildingDialog = false">取消</el-button>
        <el-button type="primary" @click="saveBuilding">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-if="authStore.canOperate" v-model="venueDialog" :title="venueForm.id ? '编辑房间' : '新增房间'" width="760px">
      <el-form label-width="110px">
        <el-form-item label="所属楼栋">
          <el-select v-model="venueForm.buildingId" placeholder="选择楼栋" style="width: 100%">
            <el-option v-for="item in buildingOptions" :key="item.id" :label="`${item.buildingName} (${item.buildingCode})`" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="楼层">
          <el-input-number v-model="venueForm.floorNo" :min="0" :max="200" />
          <el-input v-model="venueForm.floorLabel" style="margin-left: 12px" placeholder="例如 3层" />
        </el-form-item>
        <el-form-item label="房间号"><el-input v-model="venueForm.roomNo" placeholder="例如 A303" /></el-form-item>
        <el-form-item label="门牌号"><el-input v-model="venueForm.doorplateNo" placeholder="例如 A303" /></el-form-item>
        <el-form-item label="房间编码"><el-input v-model="venueForm.roomCode" placeholder="留空则自动生成" /></el-form-item>
        <el-form-item label="房间名称"><el-input v-model="venueForm.name" placeholder="例如 综合活动室" /></el-form-item>
        <el-form-item label="房间类型"><el-input v-model="venueForm.type" placeholder="例如 DANCE_ROOM / MULTI_ROOM" /></el-form-item>
        <el-form-item label="容量"><el-input-number v-model="venueForm.capacity" :min="1" :max="1000" /></el-form-item>
        <el-form-item label="面积(㎡)"><el-input-number v-model="venueForm.areaSquareMeters" :min="0" :precision="2" /></el-form-item>
        <el-form-item label="位置说明"><el-input v-model="venueForm.location" /></el-form-item>
        <el-form-item label="开放时间">
          <el-time-picker v-model="venueForm.openTime" value-format="HH:mm" format="HH:mm" />
          <el-time-picker v-model="venueForm.closeTime" value-format="HH:mm" format="HH:mm" style="margin-left: 12px" />
        </el-form-item>
        <el-form-item label="排课支持">
          <el-switch v-model="venueForm.supportsRecurring" :active-value="1" :inactive-value="0" />
          <span class="field-hint">是否支持长期重复课程</span>
        </el-form-item>
        <el-form-item label="房间状态"><el-switch v-model="venueForm.status" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item label="时长限制">
          <el-input-number v-model="venueForm.minBookingMinutes" :min="0" placeholder="最短时长" />
          <el-input-number v-model="venueForm.maxBookingMinutes" :min="0" placeholder="最长时长" style="margin-left: 12px" />
        </el-form-item>
        <el-form-item label="房间说明"><el-input v-model="venueForm.description" type="textarea" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="venueDialog = false">取消</el-button>
        <el-button type="primary" @click="saveVenue">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-if="authStore.canManageUsers" v-model="equipmentDialog" :title="equipmentForm.id ? '编辑设备' : '新增设备'" width="620px">
      <el-form label-width="100px">
        <el-form-item label="设备编码"><el-input v-model="equipmentForm.equipmentCode" placeholder="例如 TABLE_TENNIS" /></el-form-item>
        <el-form-item label="设备名称"><el-input v-model="equipmentForm.equipmentName" placeholder="例如 乒乓球台" /></el-form-item>
        <el-form-item label="设备分类"><el-input v-model="equipmentForm.equipmentCategory" placeholder="例如 SPORTS / AV" /></el-form-item>
        <el-form-item label="单位"><el-input v-model="equipmentForm.unitName" placeholder="台 / 套 / 面" /></el-form-item>
        <el-form-item label="可预约展示"><el-switch v-model="equipmentForm.reservableFlag" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item label="参与冲突"><el-switch v-model="equipmentForm.conflictFlag" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item label="设备状态"><el-switch v-model="equipmentForm.status" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item label="说明"><el-input v-model="equipmentForm.description" type="textarea" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="equipmentDialog = false">取消</el-button>
        <el-button type="primary" @click="saveEquipment">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-if="authStore.canOperate" v-model="venueEquipmentDialog" width="920px" :title="equipmentEditingVenue ? `配置房间设备 - ${equipmentEditingVenue.name}` : '配置房间设备'">
      <el-table class="oa-table-animated" :data="venueEquipmentItems" border table-layout="auto" max-height="460">
        <el-table-column prop="equipmentName" label="设备名称" width="160" />
        <el-table-column prop="equipmentCategory" label="分类" width="120" />
        <el-table-column prop="unitName" label="单位" width="80" />
        <el-table-column label="总数量" width="120">
          <template #default="{ row }">
            <el-input-number v-model="row.quantityTotal" :min="0" :max="999" />
          </template>
        </el-table-column>
        <el-table-column label="可用数量" width="120">
          <template #default="{ row }">
            <el-input-number v-model="row.quantityAvailable" :min="0" :max="999" />
          </template>
        </el-table-column>
        <el-table-column label="可预约" width="100">
          <template #default="{ row }">
            <el-switch v-model="row.reservableFlag" :active-value="1" :inactive-value="0" />
          </template>
        </el-table-column>
        <el-table-column label="参与冲突" width="120">
          <template #default="{ row }">
            <el-switch v-model="row.conflictFlag" :active-value="1" :inactive-value="0" />
          </template>
        </el-table-column>
        <el-table-column label="备注" min-width="160">
          <template #default="{ row }">
            <el-input v-model="row.remark" />
          </template>
        </el-table-column>
      </el-table>
      <template #footer>
        <el-button @click="venueEquipmentDialog = false">取消</el-button>
        <el-button type="primary" @click="saveVenueEquipment">保存设备配置</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.resource-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 16px;
}

.resource-filters {
  display: grid;
  grid-template-columns: minmax(220px, 1fr) minmax(160px, 220px) minmax(140px, 180px) auto auto;
  gap: 12px;
  align-items: center;
  margin-bottom: 16px;
}

.resource-pagination {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

.resource-hint {
  color: #6a8b81;
  font-size: 14px;
}

.field-hint {
  margin-left: 12px;
  color: #6a8b81;
  font-size: 13px;
}

@media (max-width: 900px) {
  .resource-header {
    align-items: flex-start;
    flex-direction: column;
    gap: 12px;
  }

  .resource-filters {
    grid-template-columns: 1fr;
  }
}
</style>
