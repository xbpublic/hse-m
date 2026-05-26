<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Lock, Plus, Refresh, Search } from '@element-plus/icons-vue'
import http from '../api/http'
import { useAuthStore } from '../stores/auth'
import {
  blockStatusClass,
  blockStatusOptions,
  blockStatusText,
  blockTypeOptions,
  blockTypeText,
  formatDateTime,
  messageOf,
  normalizeFilter,
  pageCurrent,
  pageRecords,
  pageSize,
  pageTotal
} from './venueResource'
import './venueResource.css'

const route = useRoute()
const authStore = useAuthStore()
const loading = ref(false)
const venuesLoading = ref(false)
const dialogVisible = ref(false)
const cancelVisible = ref(false)
const editingBlock = ref(null)
const dialogMode = ref('create')
const list = ref([])
const venues = ref([])
const currentCancel = ref(null)

const query = reactive({
  keyword: '',
  venueId: '',
  blockType: '',
  status: '',
  datePreset: '',
  dateRange: [],
  page: 1,
  size: 10,
  total: 0
})

const form = reactive({
  venueId: null,
  blockType: 'MAINTENANCE',
  blockName: '',
  timeRange: [],
  reason: ''
})

const cancelForm = reactive({
  reason: ''
})

const canOperate = computed(() => authStore.canOperate)
const isEditing = computed(() => dialogMode.value === 'edit' && !!editingBlock.value?.id)
const typeButtons = computed(() => blockTypeOptions.filter((item) => item.value))
const dateButtons = [
  { label: '今日', value: 'today' },
  { label: '本周', value: 'week' },
  { label: '本月', value: 'month' }
]

const pad = (value) => String(value).padStart(2, '0')

const dateText = (date) => `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`

const presetRange = (preset) => {
  const now = new Date()
  if (preset === 'today') {
    const today = dateText(now)
    return [today, today]
  }
  if (preset === 'week') {
    const mondayOffset = (now.getDay() + 6) % 7
    const start = new Date(now)
    start.setDate(now.getDate() - mondayOffset)
    const end = new Date(start)
    end.setDate(start.getDate() + 6)
    return [dateText(start), dateText(end)]
  }
  if (preset === 'month') {
    const start = new Date(now.getFullYear(), now.getMonth(), 1)
    const end = new Date(now.getFullYear(), now.getMonth() + 1, 0)
    return [dateText(start), dateText(end)]
  }
  return []
}

const dateParams = () => {
  const range = query.datePreset ? presetRange(query.datePreset) : (query.dateRange || [])
  return {
    startDate: range[0] || undefined,
    endDate: range[1] || undefined
  }
}

const venueLabel = (item) => {
  if (!item) return '--'
  return [
    item.name || item.venueName || '未命名场地',
    item.buildingName,
    item.floorLabel,
    item.roomNo
  ].filter(Boolean).join(' · ')
}

const blockVenueMeta = (row) => [
  row.venueName,
  row.buildingName,
  row.roomNo
].filter(Boolean).join(' · ') || '--'

const loadVenues = async () => {
  venuesLoading.value = true
  try {
    const res = await http.get('/venues', { params: { page: 1, pageSize: 200, status: 1 } })
    venues.value = pageRecords(res)
  } finally {
    venuesLoading.value = false
  }
}

const ensureVenuesLoaded = async () => {
  if (venuesLoading.value || venues.value.length) return
  await loadVenues()
}

const load = async () => {
  loading.value = true
  try {
    const res = await http.get('/admin/venue-blocks', {
      params: {
        page: query.page,
        pageSize: query.size,
        keyword: query.keyword || undefined,
        venueId: normalizeFilter(query.venueId),
        blockType: query.blockType || undefined,
        status: normalizeFilter(query.status),
        ...dateParams()
      }
    })
    list.value = pageRecords(res)
    query.total = pageTotal(res)
    query.page = pageCurrent(res, query.page)
    query.size = pageSize(res, query.size)
  } finally {
    loading.value = false
  }
}

const refresh = async () => {
  await Promise.all([loadVenues(), load()])
}

const search = async () => {
  query.page = 1
  await load()
}

const resetQuery = async () => {
  Object.assign(query, {
    keyword: '',
    venueId: route.query.venueId ? String(route.query.venueId) : '',
    blockType: '',
    status: '',
    datePreset: '',
    dateRange: [],
    page: 1,
    size: 10,
    total: 0
  })
  await load()
}

const changePage = async (current) => {
  query.page = current
  await load()
}

const changeSize = async (size) => {
  query.size = size
  query.page = 1
  await load()
}

const applyStatus = async (value) => {
  query.status = query.status === value ? '' : value
  await search()
}

const applyType = async (value) => {
  query.blockType = query.blockType === value ? '' : value
  await search()
}

const applyDatePreset = async (value) => {
  query.datePreset = query.datePreset === value ? '' : value
  query.dateRange = []
  await search()
}

const changeDateRange = async () => {
  query.datePreset = ''
  await search()
}

const resetForm = () => {
  const selectedVenue = venues.value.find((item) => String(item.id) === String(query.venueId)) || venues.value[0]
  editingBlock.value = null
  dialogMode.value = 'create'
  Object.assign(form, {
    venueId: selectedVenue?.id || null,
    blockType: 'MAINTENANCE',
    blockName: selectedVenue ? `${selectedVenue.name || '场地'}维护封场` : '',
    timeRange: [],
    reason: ''
  })
}

const openDialog = async () => {
  await ensureVenuesLoaded()
  resetForm()
  dialogVisible.value = true
}

const openEditDialog = async (row) => {
  await ensureVenuesLoaded()
  editingBlock.value = row
  dialogMode.value = 'edit'
  if (row.venueId && !venues.value.some((item) => String(item.id) === String(row.venueId))) {
    venues.value = [
      {
        id: row.venueId,
        name: row.venueName || '当前场地',
        buildingName: row.buildingName,
        roomNo: row.roomNo
      },
      ...venues.value
    ]
  }
  Object.assign(form, {
    venueId: row.venueId,
    blockType: row.blockType || 'MAINTENANCE',
    blockName: row.blockName || '',
    timeRange: [row.startTime, row.endTime].filter(Boolean),
    reason: row.reason || ''
  })
  dialogVisible.value = true
}

const createBlock = async () => {
  if (!form.venueId || !form.timeRange?.length) {
    ElMessage.warning('请选择场地和封场时间')
    return
  }
  try {
    const selectedVenue = venues.value.find((item) => String(item.id) === String(form.venueId))
    const payload = {
      venueId: form.venueId,
      blockType: form.blockType,
      blockName: form.blockName || `${selectedVenue?.name || '场地'}${blockTypeText(form.blockType)}封场`,
      startTime: form.timeRange[0],
      endTime: form.timeRange[1],
      reason: form.reason
    }
    if (isEditing.value) {
      await http.put(`/admin/venue-blocks/${editingBlock.value.id}`, payload)
      ElMessage.success('封场记录已更新')
    } else {
      await http.post('/admin/venue-blocks', {
        ...payload,
        clientRequestId: `block-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`
      })
      ElMessage.success('封场记录已创建')
    }
    dialogVisible.value = false
    editingBlock.value = null
    dialogMode.value = 'create'
    await load()
  } catch (error) {
    const conflicts = error?.responsePayload?.data?.conflicts
    if (conflicts?.length) {
      ElMessage.error(`${messageOf(error, '创建封场失败')}：${conflicts[0].suggestion || conflicts[0].reason || '存在时间冲突'}`)
      return
    }
    ElMessage.error(messageOf(error, '创建封场失败'))
  }
}

const openCancel = (row) => {
  currentCancel.value = row
  cancelForm.reason = ''
  cancelVisible.value = true
}

const cancelBlock = async () => {
  if (!currentCancel.value) return
  if (!cancelForm.reason.trim()) {
    ElMessage.warning('请填写取消原因')
    return
  }
  try {
    await http.patch(`/admin/venue-blocks/${currentCancel.value.id}/cancel`, { reason: cancelForm.reason })
    ElMessage.success('封场记录已取消')
    cancelVisible.value = false
    await load()
  } catch (error) {
    ElMessage.error(messageOf(error, '取消封场失败'))
  }
}

const confirmCancel = async (row) => {
  try {
    await ElMessageBox.confirm(`确认取消“${row.blockName}”吗？`, '取消封场', { type: 'warning' })
    openCancel(row)
  } catch (error) {
    if (error !== 'cancel') ElMessage.error(messageOf(error, '操作失败'))
  }
}

onMounted(async () => {
  if (route.query.venueId) query.venueId = String(route.query.venueId)
  await refresh()
})
</script>

<template>
  <div class="venue-resource-page venue-blocks-page">
    <section class="venue-map-shell venue-blocks-shell">
      <header class="venue-map-head venue-blocks-head">
        <div class="venue-map-title">
          <div class="venue-map-icon">
            <el-icon><Lock /></el-icon>
          </div>
          <div>
            <h2>封场管理</h2>
            <p>场地停用、维护和临时占用</p>
          </div>
        </div>
        <div class="venue-map-actions">
          <el-button :icon="Refresh" @click="refresh">刷新</el-button>
          <el-button v-if="canOperate" class="venue-dark-button" :icon="Plus" @click="openDialog">新建封场</el-button>
        </div>
      </header>

      <section class="venue-blocks-filter">
        <div class="venue-blocks-search-row">
          <el-input v-model="query.keyword" :prefix-icon="Search" clearable placeholder="搜索场地、名称或原因..." @keyup.enter="search" />
          <el-select v-model="query.venueId" filterable clearable placeholder="全部场地" :loading="venuesLoading" @change="search">
            <el-option v-for="item in venues" :key="item.id" :label="venueLabel(item)" :value="item.id" />
          </el-select>
          <el-select v-model="query.blockType" clearable placeholder="封场类型" @change="search">
            <el-option v-for="item in blockTypeOptions" :key="item.label" :label="item.label" :value="item.value" />
          </el-select>
          <el-select v-model="query.status" clearable placeholder="全部状态" @change="search">
            <el-option v-for="item in blockStatusOptions" :key="item.label" :label="item.label" :value="item.value" />
          </el-select>
        </div>

        <div class="venue-blocks-date-row">
          <el-date-picker
            v-model="query.dateRange"
            class="venue-block-date-picker"
            type="daterange"
            value-format="YYYY-MM-DD"
            range-separator="至"
            start-placeholder="开始日期"
            end-placeholder="结束日期"
            @change="changeDateRange"
          />
          <div class="venue-blocks-search-actions">
            <el-button type="primary" @click="search">查询</el-button>
            <el-button @click="resetQuery">重置</el-button>
          </div>
        </div>

        <div class="venue-blocks-chip-row">
          <button
            v-for="item in blockStatusOptions"
            :key="`status-${item.value}`"
            class="venue-block-chip"
            :class="{ active: query.status === item.value || (!query.status && item.value === '') }"
            type="button"
            @click="applyStatus(item.value)"
          >
            {{ item.label }}
          </button>
          <span class="equipment-pill-divider" />
          <button
            v-for="item in typeButtons"
            :key="`type-${item.value}`"
            class="venue-block-chip"
            :class="{ active: query.blockType === item.value }"
            type="button"
            @click="applyType(item.value)"
          >
            {{ item.label }}
          </button>
          <span class="equipment-pill-divider" />
          <button
            v-for="item in dateButtons"
            :key="item.value"
            class="venue-block-chip is-date"
            :class="{ active: query.datePreset === item.value }"
            type="button"
            @click="applyDatePreset(item.value)"
          >
            {{ item.label }}
          </button>
        </div>
      </section>

      <section class="venue-blocks-panel">
        <div class="venue-blocks-toolbar">
          <h3>封场记录</h3>
          <span>共 {{ query.total }} 条</span>
        </div>

        <el-table class="venue-blocks-table" :data="list" v-loading="loading" table-layout="fixed" empty-text="暂无封场记录">
          <el-table-column label="封场名称" min-width="190">
            <template #default="{ row }">
              <div class="block-name-cell">
                <strong>{{ row.blockName || '未命名封场' }}</strong>
                <span>{{ blockVenueMeta(row) }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="类型" width="86">
            <template #default="{ row }">
              <span class="resource-tag is-info">{{ blockTypeText(row.blockType) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="封场时间" width="176">
            <template #default="{ row }">
              <div class="block-time-cell">
                <strong>{{ formatDateTime(row.startTime) }}</strong>
                <span>至</span>
                <strong>{{ formatDateTime(row.endTime) }}</strong>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="76">
            <template #default="{ row }">
              <span class="resource-tag" :class="blockStatusClass(row.status)">{{ blockStatusText(row.status) }}</span>
            </template>
          </el-table-column>
          <el-table-column prop="reason" label="原因" min-width="134" show-overflow-tooltip />
          <el-table-column prop="cancelReason" label="取消原因" min-width="116" show-overflow-tooltip />
          <el-table-column v-if="canOperate" label="操作" width="112" align="center">
            <template #default="{ row }">
              <div v-if="Number(row.status) === 1" class="venue-block-actions">
                <el-button link type="primary" @click="openEditDialog(row)">编辑</el-button>
                <el-button link type="danger" @click="confirmCancel(row)">取消</el-button>
              </div>
              <span v-else class="oa-muted">已取消</span>
            </template>
          </el-table-column>
        </el-table>

        <div class="venue-pagination">
          <el-pagination
            :total="query.total"
            :current-page="query.page"
            :page-size="query.size"
            :page-sizes="[10, 20, 50]"
            layout="total, sizes, prev, pager, next"
            @current-change="changePage"
            @size-change="changeSize"
          />
        </div>
      </section>
    </section>

    <el-dialog
      v-if="canOperate"
      v-model="dialogVisible"
      :title="isEditing ? '编辑封场' : '新建封场'"
      width="640px"
      append-to-body
      align-center
      destroy-on-close
      class="venue-form-dialog venue-block-dialog"
      @closed="editingBlock = null; dialogMode = 'create'"
    >
      <el-form label-width="92px">
        <el-form-item label="场地">
          <el-select
            v-model="form.venueId"
            style="width: 100%"
            filterable
            placeholder="选择场地"
            :loading="venuesLoading"
            @visible-change="(visible) => visible && ensureVenuesLoaded()"
          >
            <el-option v-for="item in venues" :key="item.id" :label="venueLabel(item)" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="类型">
          <el-select v-model="form.blockType" style="width: 100%">
            <el-option v-for="item in typeButtons" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="名称"><el-input v-model="form.blockName" placeholder="可自动生成，也可填写具体原因名称" /></el-form-item>
        <el-form-item label="时间">
          <el-date-picker
            v-model="form.timeRange"
            type="datetimerange"
            value-format="YYYY-MM-DDTHH:mm:ss"
            range-separator="至"
            start-placeholder="开始时间"
            end-placeholder="结束时间"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="原因"><el-input v-model="form.reason" type="textarea" :rows="3" placeholder="填写维护、停用或占用原因" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :icon="Lock" @click="createBlock">{{ isEditing ? '保存修改' : '确认封场' }}</el-button>
      </template>
    </el-dialog>

    <el-dialog v-if="canOperate" v-model="cancelVisible" title="取消封场" width="480px" append-to-body align-center class="venue-form-dialog">
      <el-form label-width="92px">
        <el-form-item label="取消原因">
          <el-input v-model="cancelForm.reason" type="textarea" :rows="4" placeholder="请填写取消原因" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="cancelVisible = false">返回</el-button>
        <el-button type="danger" @click="cancelBlock">确认取消</el-button>
      </template>
    </el-dialog>
  </div>
</template>
