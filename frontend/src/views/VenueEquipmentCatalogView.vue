<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Box, Plus, Refresh, Search, Tools } from '@element-plus/icons-vue'
import http from '../api/http'
import { useAuthStore } from '../stores/auth'
import {
  binaryText,
  messageOf,
  normalizeFilter,
  pageCurrent,
  pageRecords,
  pageSize,
  pageTotal,
  requestHeaders,
  venueStatusClass
} from './venueResource'
import './venueResource.css'

const authStore = useAuthStore()
const loading = ref(false)
const dialogVisible = ref(false)
const saving = ref(false)
const list = ref([])
const categoryRows = ref([])
const summary = reactive({
  total: 0,
  enabledCount: 0,
  disabledCount: 0,
  reservableCount: 0,
  conflictCount: 0,
  categoryCount: 0
})

const query = reactive({
  keyword: '',
  equipmentCategory: '',
  status: '',
  reservableFlag: '',
  conflictFlag: '',
  dateShortcut: '',
  dateRange: [],
  page: 1,
  size: 10,
  total: 0
})

const form = reactive({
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

const canManage = computed(() => authStore.roleCode === 'ADMIN')
const categories = computed(() => {
  const values = [
    ...categoryRows.value.map((item) => item.equipmentCategory),
    ...list.value.map((item) => item.equipmentCategory)
  ].filter(Boolean)
  return [...new Set(values)].sort((a, b) => String(a).localeCompare(String(b), 'zh-CN'))
})

const todayText = () => {
  const now = new Date()
  const y = now.getFullYear()
  const m = String(now.getMonth() + 1).padStart(2, '0')
  const d = String(now.getDate()).padStart(2, '0')
  return `${y}-${m}-${d}`
}

const yearRange = () => {
  const y = new Date().getFullYear()
  return [`${y}-01-01`, `${y}-12-31`]
}

const displayDate = (value) => {
  if (!value) return '--'
  return String(value).replace('T', ' ').slice(0, 16)
}

const venueNamesText = (row) => (row.venueNames || []).filter(Boolean).join('、')

const shortVenueText = (row) => {
  const names = (row.venueNames || []).filter(Boolean)
  if (!names.length) return ''
  if (names.length === 1) return names[0]
  return `${names[0]} 等 ${names.length} 间`
}

const quickFilters = computed(() => [
  {
    key: 'enabled',
    label: `启用 (${summary.enabledCount})`,
    tone: 'is-open',
    active: query.status === 1,
    apply: () => Object.assign(query, { status: 1 })
  },
  {
    key: 'disabled',
    label: `停用 (${summary.disabledCount})`,
    tone: 'is-disabled',
    active: query.status === 0,
    apply: () => Object.assign(query, { status: 0 })
  },
  {
    key: 'reservable',
    label: `可预约 (${summary.reservableCount})`,
    tone: 'is-using',
    active: query.reservableFlag === 1,
    apply: () => Object.assign(query, { reservableFlag: 1 })
  },
  {
    key: 'conflict',
    label: `参与冲突 (${summary.conflictCount})`,
    tone: 'is-maintenance',
    active: query.conflictFlag === 1,
    apply: () => Object.assign(query, { conflictFlag: 1 })
  }
])

const datePills = computed(() => [
  { key: 'today', label: '今日入库' },
  { key: 'year', label: '今年入库' }
])

const queryDateParams = () => {
  if (query.dateShortcut === 'today') {
    const today = todayText()
    return { createdStart: today, createdEnd: today }
  }
  if (query.dateShortcut === 'year') {
    const [createdStart, createdEnd] = yearRange()
    return { createdStart, createdEnd }
  }
  const range = query.dateRange || []
  return {
    createdStart: range[0] || undefined,
    createdEnd: range[1] || undefined
  }
}

const summaryParams = () => ({
  keyword: query.keyword || undefined,
  equipmentCategory: query.equipmentCategory || undefined,
  ...queryDateParams()
})

const loadCategoryOptions = async () => {
  const res = await http.get('/admin/equipment-catalog', {
    params: {
      page: 1,
      pageSize: 200
    }
  })
  categoryRows.value = pageRecords(res)
}

const loadSummary = async () => {
  const res = await http.get('/admin/equipment-catalog/summary', {
    params: summaryParams()
  })
  Object.assign(summary, res.data || {})
}

const resetForm = () => {
  Object.assign(form, {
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

const load = async () => {
  loading.value = true
  try {
    await loadSummary()
    const res = await http.get('/admin/equipment-catalog', {
      params: {
        page: query.page,
        pageSize: query.size,
        keyword: query.keyword || undefined,
        equipmentCategory: query.equipmentCategory || undefined,
        status: normalizeFilter(query.status),
        reservableFlag: normalizeFilter(query.reservableFlag),
        conflictFlag: normalizeFilter(query.conflictFlag),
        ...queryDateParams()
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
  await Promise.all([load(), loadCategoryOptions()])
}

const search = async () => {
  query.page = 1
  await load()
}

const applyQuickFilter = async (item) => {
  if (item.active) {
    if (item.key === 'enabled' || item.key === 'disabled') query.status = ''
    if (item.key === 'reservable') query.reservableFlag = ''
    if (item.key === 'conflict') query.conflictFlag = ''
  } else {
    item.apply()
  }
  await search()
}

const applyDateShortcut = async (key) => {
  query.dateShortcut = query.dateShortcut === key ? '' : key
  query.dateRange = []
  await search()
}

const changeDateRange = async () => {
  query.dateShortcut = ''
  await search()
}

const resetQuery = async () => {
  Object.assign(query, {
    keyword: '',
    equipmentCategory: '',
    status: '',
    reservableFlag: '',
    conflictFlag: '',
    dateShortcut: '',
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

const openDialog = (row = null) => {
  resetForm()
  if (row) Object.assign(form, row)
  dialogVisible.value = true
}

const save = async () => {
  saving.value = true
  try {
    const payload = {
      equipmentCode: form.equipmentCode,
      equipmentName: form.equipmentName,
      equipmentCategory: form.equipmentCategory,
      unitName: form.unitName,
      reservableFlag: form.reservableFlag,
      conflictFlag: form.conflictFlag,
      status: form.status,
      description: form.description
    }
    if (form.id) {
      await http.put(`/admin/equipment-catalog/${form.id}`, payload)
      ElMessage.success('设备已更新')
    } else {
      await http.post('/admin/equipment-catalog', payload, requestHeaders('equipment-create'))
      ElMessage.success('设备已新增')
    }
    dialogVisible.value = false
    await refresh()
  } catch (error) {
    ElMessage.error(messageOf(error, '保存设备失败'))
  } finally {
    saving.value = false
  }
}

const remove = async (row) => {
  try {
    await ElMessageBox.confirm(`确认删除设备“${row.equipmentName}”吗？已被房间引用的设备不能删除。`, '删除确认', { type: 'warning' })
    await http.delete(`/admin/equipment-catalog/${row.id}`)
    ElMessage.success('设备已删除')
    await refresh()
  } catch (error) {
    if (error === 'cancel') return
    ElMessage.error(messageOf(error, '删除设备失败'))
  }
}

onMounted(refresh)
</script>

<template>
  <div class="venue-resource-page equipment-catalog-page">
    <section class="venue-map-shell equipment-catalog-shell">
      <header class="venue-map-head">
        <div class="venue-map-title">
          <div class="venue-map-icon">
            <el-icon><Box /></el-icon>
          </div>
          <div>
            <h2>设备目录</h2>
            <p>{{ summary.total }} 个设备 · {{ summary.categoryCount || categories.length }} 类设备分类</p>
          </div>
        </div>
        <div class="venue-map-actions">
          <el-button :icon="Refresh" @click="refresh">刷新</el-button>
          <el-button v-if="canManage" class="venue-dark-button" :icon="Plus" @click="openDialog()">新增设备</el-button>
        </div>
      </header>

      <section class="equipment-catalog-filter">
        <div class="equipment-search-row">
          <el-input v-model="query.keyword" :prefix-icon="Search" clearable placeholder="搜索设备名称、编码或说明..." @keyup.enter="search" />
          <el-select v-model="query.equipmentCategory" clearable filterable placeholder="全部分类" @change="search">
            <el-option v-for="item in categories" :key="item" :label="item" :value="item" />
          </el-select>
          <el-select v-model="query.status" clearable placeholder="全部状态" @change="search">
            <el-option label="启用" :value="1" />
            <el-option label="停用" :value="0" />
          </el-select>
          <el-date-picker
            v-model="query.dateRange"
            type="daterange"
            value-format="YYYY-MM-DD"
            start-placeholder="入库开始"
            end-placeholder="入库结束"
            range-separator="至"
            @change="changeDateRange"
          />
          <el-button type="primary" @click="search">查询</el-button>
          <el-button @click="resetQuery">重置</el-button>
        </div>

        <div class="equipment-pill-row">
          <button
            v-for="item in quickFilters"
            :key="item.key"
            class="status-filter-pill"
            :class="[item.tone, { active: item.active }]"
            type="button"
            @click="applyQuickFilter(item)"
          >
            {{ item.label }}
          </button>
          <span class="equipment-pill-divider" />
          <button
            v-for="item in datePills"
            :key="item.key"
            class="equipment-date-pill"
            :class="{ active: query.dateShortcut === item.key }"
            type="button"
            @click="applyDateShortcut(item.key)"
          >
            {{ item.label }}
          </button>
        </div>
      </section>

      <section class="equipment-catalog-status-strip">
        <button class="venue-status-metric is-open" type="button" @click="applyQuickFilter(quickFilters[0])">
          <span class="metric-color"></span>
          <strong>{{ summary.enabledCount }}</strong>
          <span>启用</span>
        </button>
        <button class="venue-status-metric is-disabled" type="button" @click="applyQuickFilter(quickFilters[1])">
          <span class="metric-color"></span>
          <strong>{{ summary.disabledCount }}</strong>
          <span>停用</span>
        </button>
        <button class="venue-status-metric is-using" type="button" @click="applyQuickFilter(quickFilters[2])">
          <span class="metric-color"></span>
          <strong>{{ summary.reservableCount }}</strong>
          <span>可预约</span>
        </button>
        <button class="venue-status-metric is-maintenance" type="button" @click="applyQuickFilter(quickFilters[3])">
          <span class="metric-color"></span>
          <strong>{{ summary.conflictCount }}</strong>
          <span>参与冲突</span>
        </button>
      </section>

      <section class="equipment-catalog-panel">
        <div class="venue-map-summary">
          <span>当前页 {{ list.length }} 条</span>
          <span>分类 {{ categories.length }}</span>
          <button type="button" @click="refresh">
            <el-icon><Refresh /></el-icon>
            刷新
          </button>
        </div>

        <el-table class="equipment-catalog-table" :data="list" v-loading="loading" table-layout="fixed">
          <el-table-column label="设备" min-width="170" show-overflow-tooltip>
            <template #default="{ row }">
              <div class="equipment-name-cell">
                <strong>{{ row.equipmentName }}</strong>
                <span>{{ row.equipmentCode }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="分类" width="112">
            <template #default="{ row }">
              <div class="equipment-meta-cell">
                <span>{{ row.equipmentCategory || '--' }}</span>
                <small>{{ row.unitName || '台' }}</small>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="可预约" width="82">
            <template #default="{ row }">
              <span class="resource-tag" :class="Number(row.reservableFlag) === 1 ? 'is-success' : 'is-muted'">{{ binaryText(row.reservableFlag) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="冲突判断" width="94">
            <template #default="{ row }">
              <span class="resource-tag" :class="Number(row.conflictFlag) === 1 ? 'is-warning' : 'is-muted'">{{ Number(row.conflictFlag) === 1 ? '参与' : '不参与' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="78">
            <template #default="{ row }">
              <span class="resource-tag" :class="venueStatusClass(row.status)">{{ Number(row.status) === 1 ? '启用' : '停用' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="归属房间" min-width="150">
            <template #default="{ row }">
              <el-tooltip
                v-if="row.venueCount"
                :content="venueNamesText(row)"
                placement="top-start"
                popper-class="equipment-description-tooltip"
                :show-after="180"
              >
                <span class="equipment-room-cell">{{ shortVenueText(row) }}</span>
              </el-tooltip>
              <span v-else class="equipment-empty-cell"></span>
            </template>
          </el-table-column>
          <el-table-column label="入库时间" width="126">
            <template #default="{ row }">{{ displayDate(row.createdAt) }}</template>
          </el-table-column>
          <el-table-column label="说明" min-width="140">
            <template #default="{ row }">
              <el-tooltip
                v-if="row.description"
                :content="row.description"
                placement="top-start"
                popper-class="equipment-description-tooltip"
                :show-after="180"
              >
                <span class="equipment-description-cell">{{ row.description }}</span>
              </el-tooltip>
              <span v-else class="equipment-empty-cell"></span>
            </template>
          </el-table-column>
          <el-table-column v-if="canManage" label="操作" width="112">
            <template #default="{ row }">
              <el-button link type="primary" @click="openDialog(row)">编辑</el-button>
              <el-button link type="danger" @click="remove(row)">删除</el-button>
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

    <el-dialog v-if="canManage" v-model="dialogVisible" :title="form.id ? '编辑设备' : '新增设备'" width="640px" class="venue-form-dialog">
      <el-form label-width="104px">
        <el-form-item label="设备编码"><el-input v-model="form.equipmentCode" placeholder="例如 PROJECTOR" /></el-form-item>
        <el-form-item label="设备名称"><el-input v-model="form.equipmentName" placeholder="例如 投影仪" /></el-form-item>
        <el-form-item label="设备分类">
          <el-select v-model="form.equipmentCategory" filterable allow-create default-first-option placeholder="选择或输入设备分类">
            <el-option v-for="item in categories" :key="item" :label="item" :value="item" />
          </el-select>
        </el-form-item>
        <el-form-item label="单位"><el-input v-model="form.unitName" placeholder="台 / 套 / 张" /></el-form-item>
        <el-form-item label="可预约展示"><el-switch v-model="form.reservableFlag" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item label="参与冲突"><el-switch v-model="form.conflictFlag" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item label="状态"><el-switch v-model="form.status" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item label="说明"><el-input v-model="form.description" type="textarea" :rows="3" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :icon="Tools" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>
