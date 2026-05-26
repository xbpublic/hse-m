<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import {
  ArrowRight,
  OfficeBuilding,
  Refresh,
  Timer,
  TrendCharts,
  WarningFilled
} from '@element-plus/icons-vue'
import http from '../api/http'

const router = useRouter()

const loading = ref(false)
const errorMessage = ref('')
const overview = ref({
  buildings: [],
  statusFilters: [],
  metrics: {},
  floors: [],
  focusItems: []
})
const selectedBuildingId = ref('')
const selectedStatus = ref('ALL')

const metricCards = computed(() => {
  const metrics = overview.value.metrics || {}
  return [
    {
      key: 'openVenueCount',
      label: '开放场地',
      value: metrics.openVenueCount ?? 0,
      unit: '处',
      tone: 'teal',
      icon: OfficeBuilding
    },
    {
      key: 'runningVenueCount',
      label: '正在使用',
      value: metrics.runningVenueCount ?? 0,
      unit: '间',
      tone: 'blue',
      icon: TrendCharts
    },
    {
      key: 'upcomingVenueCount',
      label: '即将开始',
      value: metrics.upcomingVenueCount ?? 0,
      unit: '场',
      tone: 'amber',
      icon: Timer
    },
    {
      key: 'abnormalVenueCount',
      label: '异常提醒',
      value: metrics.abnormalVenueCount ?? 0,
      unit: '条',
      tone: 'red',
      icon: WarningFilled
    }
  ]
})

const statusFilters = computed(() => {
  const fallback = [
    { key: 'ALL', label: '全部', count: 0 },
    { key: 'RUNNING', label: '进行中', count: 0 },
    { key: 'UPCOMING', label: '即将开始', count: 0 },
    { key: 'IDLE', label: '空闲', count: 0 },
    { key: 'DISABLED', label: '停用', count: 0 },
    { key: 'ABNORMAL', label: '异常', count: 0 }
  ]
  return overview.value.statusFilters?.length ? overview.value.statusFilters : fallback
})

const selectedBuilding = computed(() => {
  return overview.value.buildings?.find((item) => String(item.id) === String(selectedBuildingId.value))
})

const syncTime = computed(() => formatDateTime(overview.value.updatedAt))

function formatDateTime(value) {
  if (!value) return ''
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return ''
  return new Intl.DateTimeFormat('zh-CN', {
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false
  }).format(date)
}

function roomTone(status) {
  return `status-${String(status || 'IDLE').toLowerCase()}`
}

function metricTone(tone) {
  return `metric-${tone}`
}

function peopleLabel(room) {
  if (!room?.people || room.people === '--') return room?.people || '--'
  return room.people.includes('/') ? room.people : `${room.people}人`
}

function setStatus(status) {
  selectedStatus.value = status || 'ALL'
}

async function loadOverview() {
  loading.value = true
  errorMessage.value = ''
  try {
    const params = {}
    if (selectedBuildingId.value) params.buildingId = selectedBuildingId.value
    if (selectedStatus.value && selectedStatus.value !== 'ALL') params.status = selectedStatus.value
    const res = await http.get('/dashboard/overview', { params })
    const data = res.data || {}
    overview.value = data
    if (!selectedBuildingId.value && data.selectedBuildingId) {
      selectedBuildingId.value = data.selectedBuildingId
    }
    if (data.selectedStatus && data.selectedStatus !== selectedStatus.value) {
      selectedStatus.value = data.selectedStatus
    }
  } catch (error) {
    errorMessage.value = error.message || '总览数据加载失败'
  } finally {
    loading.value = false
  }
}

function openVenue(room) {
  if (!room?.venueId) return
  router.push(`/venues?keyword=${encodeURIComponent(room.name || '')}`)
}

function openOccurrence(item) {
  if (item?.occurrenceId) {
    router.push(`/activity-schedules?occurrenceId=${item.occurrenceId}`)
  } else if (item?.venueId) {
    router.push(`/venues?keyword=${encodeURIComponent(item.roomName || '')}`)
  }
}

watch([selectedBuildingId, selectedStatus], () => {
  loadOverview()
})

onMounted(loadOverview)
</script>

<template>
  <div class="overview-page">
    <header class="overview-toolbar">
      <div class="live-chip">
        <span />
        实时刷新
      </div>
      <p>{{ syncTime ? `数据同步 ${syncTime}` : '等待同步' }}</p>
      <button class="refresh-button" type="button" :disabled="loading" @click="loadOverview">
        <el-icon><Refresh /></el-icon>
        {{ loading ? '同步中' : '刷新' }}
      </button>
    </header>

    <el-alert
      v-if="errorMessage"
      class="overview-alert"
      type="error"
      :title="errorMessage"
      :closable="false"
      show-icon
    />

    <section class="overview-metrics" aria-label="场地实时指标">
      <article
        v-for="item in metricCards"
        :key="item.key"
        class="metric-card"
        :class="metricTone(item.tone)"
      >
        <div class="metric-icon">
          <el-icon><component :is="item.icon" /></el-icon>
        </div>
        <div>
          <p>{{ item.label }}</p>
          <strong>{{ item.value }}</strong>
          <span>{{ item.unit }}</span>
        </div>
      </article>
    </section>

    <section class="overview-grid">
      <aside class="building-panel">
        <div class="panel-title">
          <h2>楼栋</h2>
        </div>

        <div v-if="overview.buildings?.length" class="building-list">
          <button
            v-for="building in overview.buildings"
            :key="building.id"
            class="building-item"
            :class="{ active: String(building.id) === String(selectedBuildingId) }"
            type="button"
            @click="selectedBuildingId = building.id"
          >
            <strong>{{ building.name }}</strong>
            <span>{{ building.summary || `${building.activeVenueCount || 0} / ${building.venueCount || 0}` }}</span>
          </button>
        </div>

        <el-empty v-else :image-size="88" description="暂无楼栋" />
      </aside>

      <main class="floor-panel">
        <div class="floor-panel-head">
          <div>
            <h2>{{ selectedBuilding?.name || overview.selectedBuildingName || '活动中心' }}</h2>
            <p>按楼层查看场地实时使用状态</p>
          </div>

          <div class="status-filter" aria-label="状态筛选">
            <button
              v-for="item in statusFilters"
              :key="item.key"
              type="button"
              :class="{ active: selectedStatus === item.key }"
              @click="setStatus(item.key)"
            >
              <span>{{ item.label }}</span>
              <b>{{ item.count }}</b>
            </button>
          </div>
        </div>

        <div v-if="loading && !overview.floors?.length" class="floor-loading">
          <el-skeleton v-for="index in 3" :key="index" animated :rows="4" />
        </div>

        <div v-else-if="overview.floors?.length" class="floor-stack">
          <section v-for="floor in overview.floors" :key="floor.floorNo || floor.label" class="floor-board">
            <header>
              <div>
                <h3>{{ floor.floorNo ? `${floor.floorNo}F` : floor.label }}</h3>
                <span>{{ floor.label }}</span>
              </div>
              <p>{{ floor.summary }}</p>
            </header>

            <div class="room-grid">
              <button
                v-for="room in floor.rooms"
                :key="room.venueId"
                class="room-card"
                :class="roomTone(room.status)"
                type="button"
                @click="openVenue(room)"
              >
                <span class="room-status-dot" />
                <strong>{{ room.name }}</strong>
                <small>{{ room.activityName || room.description || '暂无活动' }}</small>
                <div>
                  <span>{{ room.statusLabel }}</span>
                  <b>{{ peopleLabel(room) }}</b>
                </div>
              </button>
            </div>
          </section>
        </div>

        <el-empty v-else :image-size="96" description="当前筛选下暂无场地" />
      </main>

      <aside class="focus-panel">
        <div class="panel-title">
          <div>
            <h2>重点关注</h2>
            <p>筛选后同步变化</p>
          </div>
          <span>{{ statusFilters.find((item) => item.key === selectedStatus)?.label || '全部' }}</span>
        </div>

        <div v-if="overview.focusItems?.length" class="focus-list">
          <button
            v-for="item in overview.focusItems"
            :key="`${item.venueId}-${item.occurrenceId || item.status}`"
            class="focus-item"
            :class="roomTone(item.status)"
            type="button"
            @click="openOccurrence(item)"
          >
            <span class="focus-dot" />
            <strong>{{ item.roomName }}</strong>
            <em>{{ item.statusLabel }}</em>
            <p>{{ item.title || item.description }}</p>
            <small>{{ item.timeRange || item.meta || item.floorLabel }}</small>
            <el-icon><ArrowRight /></el-icon>
          </button>
        </div>

        <el-empty v-else :image-size="84" description="暂无关注项" />
      </aside>
    </section>
  </div>
</template>

<style>
.overview-page {
  min-width: 0;
  height: 100%;
  min-height: 0;
  display: flex;
  flex-direction: column;
  gap: 16px;
  color: #0b1321;
  overflow: hidden;
}

.admin-workspace:has(.overview-page) {
  overflow: hidden;
}

.overview-toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  min-height: 38px;
}

.overview-toolbar p {
  margin: 0;
  color: #94a3b8;
  font-family: var(--oa-font-number);
  font-size: 14px;
  font-weight: 750;
}

.live-chip,
.refresh-button {
  height: 36px;
  border: 0;
  border-radius: 18px;
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 0 15px;
  font-size: 14px;
  font-weight: 800;
}

.live-chip {
  color: #0e776e;
  background: #ccfbf1;
}

.live-chip span {
  width: 8px;
  height: 8px;
  border-radius: 999px;
  background: #14b8a6;
  box-shadow: 0 0 0 5px rgba(20, 184, 166, .14);
}

.refresh-button {
  margin-left: auto;
  border: 1px solid rgba(226, 232, 240, .92);
  color: #475569;
  background: rgba(255, 255, 255, .74);
  cursor: pointer;
  transition: transform .18s ease, border-color .18s ease, color .18s ease;
}

.refresh-button:hover:not(:disabled) {
  border-color: rgba(14, 119, 110, .28);
  color: #0e776e;
  transform: translateY(-1px);
}

.refresh-button:disabled {
  cursor: default;
  opacity: .68;
}

.overview-alert {
  margin-top: -8px;
}

.overview-metrics {
  display: grid;
  grid-template-columns: repeat(4, minmax(180px, 1fr));
  gap: 16px;
}

.metric-card {
  min-height: 100px;
  border: 1px solid rgba(255, 255, 255, .9);
  border-radius: 18px;
  background: rgba(255, 255, 255, .9);
  box-shadow: 0 8px 22px rgba(15, 23, 42, .045);
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 16px 18px;
  position: relative;
  overflow: hidden;
}

.metric-card::after {
  content: '';
  position: absolute;
  left: 18px;
  right: 18px;
  bottom: 15px;
  height: 2px;
  border-radius: 999px;
  background: var(--metric-color);
  opacity: .92;
}

.metric-icon {
  width: 42px;
  height: 42px;
  border-radius: 14px;
  display: grid;
  place-items: center;
  color: var(--metric-color);
  background: var(--metric-bg);
  font-size: 20px;
}

.metric-card p {
  margin: 0 0 6px;
  color: #64748b;
  font-size: 14px;
  font-weight: 800;
}

.metric-card strong {
  font-family: var(--oa-font-number);
  font-size: 36px;
  font-weight: 900;
  line-height: 1;
  color: #0b1321;
  font-variant-numeric: tabular-nums;
}

.metric-card span {
  margin-left: 6px;
  color: #64748b;
  font-size: 14px;
  font-weight: 800;
}

.metric-teal {
  --metric-color: #0e776e;
  --metric-bg: #ccfbf1;
}

.metric-blue {
  --metric-color: #2563eb;
  --metric-bg: #dbeaff;
}

.metric-amber {
  --metric-color: #db7a14;
  --metric-bg: #ffefd1;
}

.metric-red {
  --metric-color: #d12e29;
  --metric-bg: #ffe3e0;
}

.overview-grid {
  flex: 1 1 auto;
  min-height: 0;
  display: grid;
  grid-template-columns: minmax(138px, 160px) minmax(0, 1fr) minmax(216px, 252px);
  gap: 14px;
}

.building-panel,
.floor-panel,
.focus-panel {
  min-width: 0;
  border: 1px solid rgba(255, 255, 255, .9);
  border-radius: 20px;
  background: rgba(255, 255, 255, .84);
  box-shadow: 0 8px 24px rgba(15, 23, 42, .045);
}

.building-panel,
.focus-panel {
  padding: 14px;
  min-height: 0;
  max-height: 100%;
  overflow: auto;
}

.panel-title {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 12px;
}

.panel-title h2,
.floor-panel-head h2 {
  margin: 0;
  font-family: var(--oa-font-serif);
  color: #0b1321;
  font-size: 20px;
  line-height: 1.2;
  font-weight: 700;
  letter-spacing: .01em;
}

.panel-title p,
.floor-panel-head p {
  margin: 4px 0 0;
  color: #64748b;
  font-size: 13px;
  font-weight: 700;
}

.panel-title > span {
  min-width: 52px;
  height: 28px;
  border-radius: 14px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: #2563eb;
  background: #dbeaff;
  font-size: 12px;
  font-weight: 900;
}

.building-list {
  display: grid;
  gap: 7px;
}

.building-item {
  min-height: 60px;
  border: 1px solid transparent;
  border-radius: 14px;
  background: #f8fafc;
  color: #0b1321;
  text-align: left;
  padding: 10px 12px;
  cursor: pointer;
  transition: background .18s ease, color .18s ease, transform .18s ease;
}

.building-item strong,
.building-item span {
  display: block;
}

.building-item strong {
  font-size: 14px;
  line-height: 18px;
  font-weight: 850;
}

.building-item span {
  margin-top: 5px;
  color: #64748b;
  font-family: var(--oa-font-number);
  font-size: 13px;
  font-weight: 800;
}

.building-item.active {
  color: #ffffff;
  background: #0e1828;
  box-shadow: 0 14px 26px rgba(15, 23, 42, .15);
}

.building-item.active span {
  color: rgba(255, 255, 255, .78);
}

.building-item:hover {
  transform: translateY(-1px);
}

.floor-panel {
  padding: 14px 16px 16px;
  min-height: 0;
  max-height: 100%;
  overflow: auto;
}

.floor-panel-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 14px;
  margin-bottom: 14px;
}

.floor-panel-head > div:first-child {
  min-width: 0;
}

.floor-panel-head h2 {
  max-width: 360px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.status-filter {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  flex-wrap: wrap;
  gap: 7px;
  max-width: 520px;
}

.status-filter button {
  height: 30px;
  border: 1px solid #e2e8f0;
  border-radius: 15px;
  background: #ffffff;
  color: #475569;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 0 11px;
  font-size: 13px;
  font-weight: 850;
  cursor: pointer;
}

.status-filter button.active {
  border-color: rgba(37, 99, 235, .08);
  color: #2563eb;
  background: #eef6ff;
}

.status-filter b {
  font-family: var(--oa-font-number);
  font-size: 12px;
  font-weight: 900;
}

.floor-loading,
.floor-stack {
  display: grid;
  gap: 12px;
}

.floor-board {
  border-radius: 16px;
  background: #fcfdfe;
  padding: 13px 15px 15px;
}

.floor-board header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 10px;
}

.floor-board header div {
  display: flex;
  align-items: baseline;
  gap: 10px;
}

.floor-board h3 {
  margin: 0;
  color: #0b1321;
  font-family: var(--oa-font-number);
  font-size: 20px;
  line-height: 1;
  font-weight: 900;
}

.floor-board header span {
  color: #64748b;
  font-size: 14px;
  font-weight: 800;
}

.floor-board header p {
  min-width: 86px;
  height: 28px;
  margin: 0;
  border-radius: 14px;
  background: #ccfbf1;
  color: #0e776e;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 0 10px;
  font-size: 12px;
  font-weight: 900;
}

.room-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(138px, 158px));
  justify-content: start;
  gap: 9px;
}

.room-card {
  min-width: 0;
  min-height: 68px;
  border: 1.3px solid var(--room-border);
  border-radius: 13px;
  background: #ffffff;
  position: relative;
  overflow: hidden;
  display: grid;
  grid-template-rows: auto auto 1fr;
  align-content: start;
  gap: 3px;
  padding: 12px 11px 10px;
  text-align: left;
  cursor: pointer;
  box-shadow: 0 6px 14px rgba(15, 23, 42, .03);
  transition: transform .16s ease, box-shadow .16s ease;
}

.room-card::before {
  content: '';
  position: absolute;
  inset: 0 0 auto;
  height: 4px;
  background: var(--room-color);
}

.room-card:hover {
  transform: translateY(-2px);
  box-shadow: 0 12px 20px rgba(15, 23, 42, .07);
}

.room-status-dot {
  position: absolute;
  right: 11px;
  top: 15px;
  width: 8px;
  height: 8px;
  border-radius: 999px;
  background: var(--room-color);
}

.room-card strong {
  max-width: calc(100% - 18px);
  color: #0b1321;
  font-size: 14px;
  line-height: 18px;
  font-weight: 900;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.room-card small {
  color: #64748b;
  font-size: 11px;
  line-height: 15px;
  font-weight: 750;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.room-card div {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 7px;
  margin-top: 1px;
}

.room-card div span,
.room-card div b {
  font-size: 11px;
  line-height: 15px;
  font-weight: 900;
}

.room-card div span {
  color: var(--room-color);
}

.room-card div b {
  color: #94a3b8;
  font-family: var(--oa-font-number);
  white-space: nowrap;
}

.focus-list {
  display: grid;
  gap: 8px;
}

.focus-item {
  min-height: 66px;
  border: 1px solid var(--focus-border);
  border-radius: 15px;
  background: #fafcfd;
  position: relative;
  display: grid;
  grid-template-columns: 11px minmax(0, 1fr) auto;
  grid-template-rows: auto auto auto;
  column-gap: 7px;
  padding: 11px 12px;
  text-align: left;
  cursor: pointer;
  transition: transform .16s ease, box-shadow .16s ease;
}

.focus-item:hover {
  transform: translateY(-1px);
  box-shadow: 0 10px 18px rgba(15, 23, 42, .06);
}

.focus-dot {
  grid-row: 1 / 4;
  width: 8px;
  height: 8px;
  border-radius: 999px;
  margin-top: 5px;
  background: var(--room-color);
}

.focus-item strong,
.focus-item em,
.focus-item p,
.focus-item small {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.focus-item strong {
  color: #0b1321;
  font-size: 14px;
  line-height: 18px;
  font-weight: 900;
}

.focus-item em {
  color: var(--room-color);
  font-style: normal;
  font-size: 12px;
  line-height: 18px;
  font-weight: 900;
}

.focus-item p {
  grid-column: 2 / 4;
  margin: 3px 0 0;
  color: #64748b;
  font-size: 12px;
  line-height: 15px;
  font-weight: 750;
}

.focus-item small {
  grid-column: 2 / 3;
  margin-top: 2px;
  color: #94a3b8;
  font-family: var(--oa-font-number);
  font-size: 11px;
  line-height: 15px;
  font-weight: 850;
}

.focus-item .el-icon {
  grid-column: 3;
  grid-row: 3;
  align-self: center;
  color: #cbd5e1;
}

.status-running {
  --room-color: #0e776e;
  --room-border: rgba(14, 119, 110, .72);
  --focus-border: rgba(14, 119, 110, .12);
}

.status-upcoming {
  --room-color: #db7a14;
  --room-border: rgba(219, 122, 20, .72);
  --focus-border: rgba(219, 122, 20, .14);
}

.status-idle {
  --room-color: #94a3b8;
  --room-border: rgba(148, 163, 184, .3);
  --focus-border: rgba(148, 163, 184, .14);
}

.status-disabled,
.status-abnormal {
  --room-color: #d12e29;
  --room-border: rgba(209, 46, 41, .72);
  --focus-border: rgba(209, 46, 41, .14);
}

html.oa-dark .overview-page,
html.oa-dark .panel-title h2,
html.oa-dark .floor-panel-head h2,
html.oa-dark .metric-card strong,
html.oa-dark .floor-board h3,
html.oa-dark .room-card strong,
html.oa-dark .focus-item strong {
  color: #e5e7eb;
}

html.oa-dark .metric-card,
html.oa-dark .building-panel,
html.oa-dark .floor-panel,
html.oa-dark .focus-panel,
html.oa-dark .room-card {
  border-color: rgba(148, 163, 184, .18);
  background: rgba(15, 23, 42, .72);
}

html.oa-dark .floor-board,
html.oa-dark .building-item,
html.oa-dark .focus-item {
  background: rgba(15, 23, 42, .58);
}

@media (max-width: 1360px) {
  .overview-metrics {
    gap: 14px;
  }

  .overview-grid {
    grid-template-columns: 144px minmax(0, 1fr) 236px;
    gap: 12px;
  }

  .room-grid {
    grid-template-columns: repeat(auto-fill, minmax(132px, 150px));
  }
}

@media (max-width: 1180px) {
  .overview-metrics {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .overview-grid {
    grid-template-columns: 1fr;
  }

  .building-list {
    grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  }

  .focus-list {
    grid-template-columns: repeat(auto-fit, minmax(210px, 1fr));
  }
}

@media (max-width: 760px) {
  .overview-toolbar,
  .floor-panel-head {
    align-items: stretch;
    flex-direction: column;
  }

  .refresh-button {
    margin-left: 0;
    justify-content: center;
  }

  .overview-metrics {
    grid-template-columns: 1fr;
  }

  .room-grid {
    grid-template-columns: 1fr;
  }
}
</style>
