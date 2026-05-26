<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  Download,
  Close,
  Key,
  Refresh,
  Search,
  UserFilled,
  View
} from '@element-plus/icons-vue'
import QRCode from 'qrcode'
import http from '../api/http'
import { downloadResponseFile } from '../utils/download'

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

const statusTabs = [
  { key: 'ALL', label: '全部', params: {} },
  { key: 'ACTIVE', label: '在册可服务', params: { verifyStatus: 'APPROVED', accountStatus: 'ENABLED' } },
  { key: 'PENDING', label: '待审核', params: { verifyStatus: 'PENDING' } },
  { key: 'REJECTED', label: '已驳回', params: { verifyStatus: 'REJECTED' } },
  { key: 'DISABLED', label: '已停用', params: { accountStatus: 'DISABLED' } },
  { key: 'BLACKLISTED', label: '黑名单', params: { accountStatus: 'BLACKLISTED' } }
]

const query = reactive({
  keyword: '',
  gender: '',
  formerUnit: '',
  rankLevel: '',
  submittedStart: '',
  submittedEnd: ''
})

const page = reactive({
  current: 1,
  size: 10,
  total: 0
})

const metrics = reactive({
  total: 0,
  active: 0,
  pending: 0,
  blocked: 0
})

const list = ref([])
const loading = ref(false)
const exporting = ref(false)
const activeTab = ref('ALL')
const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref(null)
const revealLoading = reactive({})
const revealedMobiles = reactive({})
const revealedIdentity = reactive({})
const identityCodeLoading = ref(false)
const identityCode = ref(null)
const identityQr = ref('')

const activeTabConfig = computed(() => statusTabs.find((item) => item.key === activeTab.value) || statusTabs[0])
const canShowIdentityCode = computed(() => detail.value?.verifyStatus === 'APPROVED' && detail.value?.accountStatus === 'ENABLED')

const displayValue = (value) => value || '--'

const formatDateTime = (value) => {
  if (!value) return '--'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return String(value).replace('T', ' ').slice(0, 16)
  const month = `${date.getMonth() + 1}`.padStart(2, '0')
  const day = `${date.getDate()}`.padStart(2, '0')
  const hours = `${date.getHours()}`.padStart(2, '0')
  const minutes = `${date.getMinutes()}`.padStart(2, '0')
  return `${date.getFullYear()}-${month}-${day} ${hours}:${minutes}`
}

const statusClass = (status) => ({
  PENDING: 'is-warning',
  APPROVED: 'is-success',
  REJECTED: 'is-danger',
  UNVERIFIED: 'is-muted',
  ENABLED: 'is-success',
  DISABLED: 'is-muted',
  BLACKLISTED: 'is-danger'
}[status] || 'is-muted')

const normalizePagePayload = (payload) => {
  const data = payload?.data || payload || {}
  return {
    records: data.records || [],
    total: Number(data.total || 0),
    page: Number(data.page || page.current),
    size: Number(data.size || data.pageSize || page.size)
  }
}

const buildParams = (extra = {}) => ({
  ...query,
  ...activeTabConfig.value.params,
  ...extra,
  page: page.current,
  size: page.size
})

const fetchCount = async (params) => {
  const res = await http.get('/admin/elder-users', { params: { ...params, page: 1, size: 1 } })
  return normalizePagePayload(res).total
}

const loadMetrics = async () => {
  const [total, active, pending, blocked] = await Promise.all([
    fetchCount({}),
    fetchCount({ verifyStatus: 'APPROVED', accountStatus: 'ENABLED' }),
    fetchCount({ verifyStatus: 'PENDING' }),
    fetchCount({ accountStatus: 'BLACKLISTED' })
  ])
  metrics.total = total
  metrics.active = active
  metrics.pending = pending
  metrics.blocked = blocked
}

const load = async () => {
  loading.value = true
  try {
    const res = await http.get('/admin/elder-users', { params: buildParams() })
    const data = normalizePagePayload(res)
    list.value = data.records
    page.total = data.total
    page.current = data.page
    page.size = data.size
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
  Object.assign(query, {
    keyword: '',
    gender: '',
    formerUnit: '',
    rankLevel: '',
    submittedStart: '',
    submittedEnd: ''
  })
  page.current = 1
  await load()
}

const switchTab = async (key) => {
  activeTab.value = key
  page.current = 1
  await load()
}

const refresh = async () => {
  await load()
  ElMessage.success('已刷新档案列表')
}

const exportRows = async () => {
  exporting.value = true
  try {
    const response = await http.get('/admin/elder-users/export', {
      params: buildParams({ page: undefined, size: undefined }),
      responseType: 'blob'
    })
    downloadResponseFile(response, 'elder-users-archive.csv')
  } finally {
    exporting.value = false
  }
}

const openDetail = async (row) => {
  detailVisible.value = true
  detailLoading.value = true
  detail.value = null
  identityCode.value = null
  identityQr.value = ''
  try {
    const res = await http.get(`/admin/elder-users/${row.id}`)
    detail.value = res.data
  } finally {
    detailLoading.value = false
  }
}

const revealMobile = async (row, source = 'archive-detail') => {
  revealLoading[`mobile-${row.id}`] = true
  try {
    const res = await http.get(`/admin/elder-users/${row.id}/mobile`, { params: { source } })
    revealedMobiles[row.id] = res.data.mobile
    ElMessage.success('已显示完整手机号')
  } catch (error) {
    ElMessage.error(error?.message || '无权限查看完整手机号')
  } finally {
    revealLoading[`mobile-${row.id}`] = false
  }
}

const revealIdentity = async (row, source = 'archive-detail') => {
  revealLoading[`identity-${row.id}`] = true
  try {
    const res = await http.get(`/admin/elder-users/${row.id}/identity-info`, { params: { source } })
    revealedIdentity[row.id] = res.data
    ElMessage.success('已显示身份证信息')
  } catch (error) {
    ElMessage.error(error?.message || '无权限查看身份证信息')
  } finally {
    revealLoading[`identity-${row.id}`] = false
  }
}

const loadIdentityCode = async () => {
  if (!detail.value || !canShowIdentityCode.value) return
  identityCodeLoading.value = true
  try {
    const res = await http.get(`/admin/elder-users/${detail.value.id}/identity-code`, {
      params: { source: 'archive-detail' }
    })
    identityCode.value = res.data
    identityQr.value = await QRCode.toDataURL(res.data.qrContent, {
      width: 160,
      margin: 1,
      color: {
        dark: '#17222a',
        light: '#ffffff'
      }
    })
  } catch (error) {
    ElMessage.error(error?.message || '身份码生成失败')
  } finally {
    identityCodeLoading.value = false
  }
}

const mobileText = (row) => revealedMobiles[row.id] || row.mobile || '--'
const idCardText = (row) => revealedIdentity[row.id]?.idCardNo || row.idCardNo || '--'

const changeAccountStatus = async (row, accountStatus) => {
  const action = accountStatusText[accountStatus] || accountStatus
  await ElMessageBox.confirm(`确认将 ${displayValue(row.realName)} 的账号状态调整为“${action}”？`, '账号状态调整', {
    confirmButtonText: '确认调整',
    cancelButtonText: '取消',
    type: accountStatus === 'BLACKLISTED' ? 'warning' : 'info'
  })
  await http.patch(`/admin/elder-users/${row.id}/status`, { accountStatus })
  ElMessage.success('账号状态已更新')
  if (detail.value?.id === row.id) {
    const res = await http.get(`/admin/elder-users/${row.id}`)
    detail.value = res.data
  }
  await load()
}

const detailPrimaryMeta = computed(() => {
  if (!detail.value) return ''
  return [detail.value.gender, detail.value.formerUnit, detail.value.rankLevel].filter(Boolean).join(' · ')
})

onMounted(load)
</script>

<template>
  <section class="archive-page">
    <div class="archive-ambient archive-ambient-a" />
    <div class="archive-ambient archive-ambient-b" />

    <header class="archive-head">
      <div>
        <h2>档案列表</h2>
        <p>面向服务对象的档案库，敏感信息只在详情内受控查看。</p>
      </div>
      <div class="head-actions">
        <button class="ghost-btn" type="button" @click="refresh">
          <el-icon><Refresh /></el-icon>
          刷新
        </button>
        <button class="dark-btn" type="button" :disabled="exporting" @click="exportRows">
          <el-icon><Download /></el-icon>
          导出
        </button>
      </div>
    </header>

    <div class="archive-metrics">
      <article>
        <span>全部档案</span>
        <strong>{{ metrics.total }}</strong>
      </article>
      <article>
        <span>在册可服务</span>
        <strong>{{ metrics.active }}</strong>
      </article>
      <article>
        <span>待审核</span>
        <strong>{{ metrics.pending }}</strong>
      </article>
      <article>
        <span>黑名单</span>
        <strong>{{ metrics.blocked }}</strong>
      </article>
    </div>

    <section class="archive-panel">
      <div class="segment-bar">
        <button
          v-for="tab in statusTabs"
          :key="tab.key"
          type="button"
          :class="{ active: activeTab === tab.key }"
          @click="switchTab(tab.key)"
        >
          {{ tab.label }}
        </button>
      </div>

      <div class="filter-strip">
        <label class="filter-input is-search">
          <el-icon><Search /></el-icon>
          <input v-model.trim="query.keyword" placeholder="搜索姓名 / 手机号 / 单位" @keyup.enter="search">
        </label>
        <label class="filter-input">
          <input v-model.trim="query.formerUnit" placeholder="原单位" @keyup.enter="search">
        </label>
        <label class="filter-input">
          <input v-model.trim="query.rankLevel" placeholder="职级" @keyup.enter="search">
        </label>
        <label class="filter-input">
          <select v-model="query.gender" aria-label="性别">
            <option value="">性别</option>
            <option value="男">男</option>
            <option value="女">女</option>
          </select>
        </label>
        <button class="dark-btn compact" type="button" @click="search">查询</button>
        <button class="ghost-btn compact" type="button" @click="resetQuery">重置</button>
      </div>

      <el-table
        v-loading="loading"
        class="archive-table"
        :data="list"
        row-key="id"
      >
        <el-table-column label="姓名" min-width="112">
          <template #default="{ row }">
            <strong class="person-name">{{ displayValue(row.realName) }}</strong>
          </template>
        </el-table-column>
        <el-table-column label="手机号" min-width="132">
          <template #default="{ row }">{{ displayValue(row.mobile) }}</template>
        </el-table-column>
        <el-table-column label="原单位" min-width="170" show-overflow-tooltip>
          <template #default="{ row }">{{ displayValue(row.formerUnit) }}</template>
        </el-table-column>
        <el-table-column label="职级" width="96">
          <template #default="{ row }">{{ displayValue(row.rankLevel) }}</template>
        </el-table-column>
        <el-table-column label="审核状态" width="104">
          <template #default="{ row }">
            <span class="mini-pill" :class="statusClass(row.verifyStatus)">
              {{ statusText[row.verifyStatus] || row.verifyStatus }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="账号状态" width="104">
          <template #default="{ row }">
            <span class="mini-pill" :class="statusClass(row.accountStatus)">
              {{ accountStatusText[row.accountStatus] || row.accountStatus }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="审核时间" width="154">
          <template #default="{ row }">{{ formatDateTime(row.reviewedAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="236" fixed="right">
          <template #default="{ row }">
            <div class="row-actions">
              <button class="subtle-action" type="button" @click="openDetail(row)">详情</button>
              <button
                v-if="row.accountStatus !== 'DISABLED'"
                class="subtle-action"
                type="button"
                :disabled="row.accountStatus === 'BLACKLISTED'"
                @click="changeAccountStatus(row, 'DISABLED')"
              >
                停用
              </button>
              <button
                v-else
                class="dark-action"
                type="button"
                @click="changeAccountStatus(row, 'ENABLED')"
              >
                启用
              </button>
              <button
                v-if="row.accountStatus !== 'BLACKLISTED'"
                class="danger-action"
                type="button"
                @click="changeAccountStatus(row, 'BLACKLISTED')"
              >
                黑名单
              </button>
              <button
                v-else
                class="dark-action"
                type="button"
                @click="changeAccountStatus(row, 'ENABLED')"
              >
                移出
              </button>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <footer class="archive-footer">
        <span>共 {{ page.total }} 条，每页 {{ page.size }} 条</span>
        <el-pagination
          v-model:current-page="page.current"
          v-model:page-size="page.size"
          :total="page.total"
          :pager-count="5"
          layout="sizes, prev, pager, next"
          :page-sizes="[10, 20, 50]"
          background
          @current-change="load"
          @size-change="search"
        />
      </footer>
    </section>

    <el-dialog
      v-model="detailVisible"
      class="archive-dialog"
      width="868px"
      :show-close="false"
      append-to-body
    >
      <div v-loading="detailLoading" class="archive-detail">
        <template v-if="detail">
          <button class="dialog-close" type="button" @click="detailVisible = false">
            <el-icon><Close /></el-icon>
          </button>

          <header class="dialog-head">
            <div>
              <h3>档案详情</h3>
              <p>从档案列表打开，不作为侧边栏子页面。</p>
            </div>
            <div class="dialog-status">
              <span class="mini-pill" :class="statusClass(detail.verifyStatus)">{{ statusText[detail.verifyStatus] || detail.verifyStatus }}</span>
              <span class="mini-pill" :class="statusClass(detail.accountStatus)">{{ accountStatusText[detail.accountStatus] || detail.accountStatus }}</span>
            </div>
          </header>

          <div class="detail-layout">
            <aside class="identity-panel">
              <div class="identity-head">
                <span class="identity-icon">
                  <el-icon><UserFilled /></el-icon>
                </span>
                <div>
                  <strong>{{ displayValue(detail.realName) }}</strong>
                  <p>{{ detailPrimaryMeta || '档案信息待补充' }}</p>
                </div>
              </div>

              <section class="identity-card">
                <h4>身份码</h4>
                <p>仅已通过且账号正常可查看</p>
                <div class="qr-stage" :class="{ 'is-empty': !identityQr }">
                  <img v-if="identityQr" :src="identityQr" alt="身份码">
                  <el-icon v-else><Key /></el-icon>
                </div>
                <button class="dark-btn full" type="button" :disabled="!canShowIdentityCode || identityCodeLoading" @click="loadIdentityCode">
                  查看身份码
                </button>
                <small v-if="identityCode">有效至 {{ formatDateTime(identityCode.expiresAt) }}</small>
                <small v-else>身份码用于档案辅助查看，不进入现场核验流程。</small>
              </section>

              <div class="identity-actions">
                <button class="ghost-btn compact" type="button" :disabled="detail.accountStatus === 'DISABLED'" @click="changeAccountStatus(detail, 'DISABLED')">停用账号</button>
                <button class="danger-btn compact" type="button" :disabled="detail.accountStatus === 'BLACKLISTED'" @click="changeAccountStatus(detail, 'BLACKLISTED')">加入黑名单</button>
              </div>
            </aside>

            <section class="basic-panel">
              <h4>基础档案</h4>

              <div class="basic-grid">
                <div class="detail-field">
                  <span>姓名</span>
                  <strong>{{ displayValue(detail.realName) }}</strong>
                </div>
                <div class="detail-field">
                  <span>手机号</span>
                  <strong>
                    {{ mobileText(detail) }}
                    <button class="inline-link" type="button" :disabled="revealLoading[`mobile-${detail.id}`]" @click="revealMobile(detail)">
                      查看完整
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
                  <span>身份证号</span>
                  <strong>
                    {{ idCardText(detail) }}
                    <button class="inline-link" type="button" :disabled="revealLoading[`identity-${detail.id}`]" @click="revealIdentity(detail)">
                      查看完整
                    </button>
                  </strong>
                </div>
                <div class="detail-field">
                  <span>审核与账号状态</span>
                  <strong class="status-inline">
                    <span class="mini-pill" :class="statusClass(detail.verifyStatus)">{{ statusText[detail.verifyStatus] || detail.verifyStatus }}</span>
                    <span class="mini-pill" :class="statusClass(detail.accountStatus)">{{ accountStatusText[detail.accountStatus] || detail.accountStatus }}</span>
                  </strong>
                </div>
                <div class="detail-field">
                  <span>审核人</span>
                  <strong>{{ displayValue(detail.reviewedBy) }}</strong>
                </div>
                <div class="detail-field">
                  <span>审核时间</span>
                  <strong>{{ formatDateTime(detail.reviewedAt) }}</strong>
                </div>
                <div class="detail-field is-wide">
                  <span>审核意见</span>
                  <strong>{{ displayValue(detail.reviewRemark) }}</strong>
                </div>
              </div>

              <div class="document-strip">
                <span>证件影像</span>
                <button class="inline-link" type="button" :disabled="revealLoading[`identity-${detail.id}`]" @click="revealIdentity(detail)">
                  <el-icon><View /></el-icon>
                  查看身份证正反面
                </button>
                <em>访问会记录操作日志</em>
              </div>
            </section>
          </div>
        </template>
      </div>
    </el-dialog>
  </section>
</template>

<style scoped>
.archive-page {
  position: relative;
  min-height: calc(100vh - 128px);
  overflow: hidden;
}

.archive-ambient {
  position: absolute;
  pointer-events: none;
}

.archive-ambient-a {
  width: 360px;
  height: 360px;
  right: -80px;
  top: -160px;
  border-radius: 999px;
  background: rgba(168, 220, 210, .28);
}

.archive-ambient-b {
  width: 520px;
  height: 180px;
  left: 22%;
  bottom: -70px;
  border-radius: 999px;
  background: rgba(224, 232, 236, .62);
}

.archive-head,
.archive-metrics,
.archive-panel {
  position: relative;
  z-index: 1;
}

.archive-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 18px;
  margin-bottom: 18px;
}

.archive-head h2 {
  margin: 0;
  color: #18232b;
  font-family: var(--oa-font-serif);
  font-size: 25px;
  font-weight: 700;
  letter-spacing: 0;
  line-height: 1.12;
}

.archive-head p {
  margin: 6px 0 0;
  color: #70808a;
  font-size: 13px;
}

.head-actions {
  display: flex;
  gap: 10px;
}

.archive-metrics {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 16px;
  margin-bottom: 18px;
}

.archive-metrics article,
.archive-panel {
  border: 1px solid #e2e8eb;
  background: rgba(255, 255, 255, .88);
  box-shadow: 0 12px 28px rgba(20, 28, 36, .055), inset 0 1px 0 rgba(255, 255, 255, .55);
}

.archive-metrics article {
  min-height: 84px;
  border-radius: 18px;
  padding: 15px 18px;
}

.archive-metrics span {
  display: block;
  color: #697780;
  font-size: 13px;
}

.archive-metrics strong {
  display: block;
  margin-top: 3px;
  color: #18232b;
  font-family: var(--oa-font-number);
  font-size: 33px;
  font-weight: 850;
  line-height: 1.05;
}

.archive-panel {
  border-radius: 20px;
  padding: 14px 16px 16px;
}

.segment-bar {
  display: flex;
  gap: 8px;
  padding: 4px;
  border: 1px solid #e3eaed;
  border-radius: 16px;
  background: #f4f7f8;
  margin-bottom: 13px;
  overflow-x: auto;
}

.segment-bar button {
  height: 34px;
  border: 0;
  border-radius: 12px;
  background: transparent;
  color: #5f6d76;
  cursor: pointer;
  padding: 0 15px;
  font-size: 13.5px;
  font-weight: 750;
  white-space: nowrap;
}

.segment-bar button.active {
  color: #fff;
  background: #15232d;
  box-shadow: 0 8px 18px rgba(15, 23, 42, .16);
}

.filter-strip {
  display: grid;
  grid-template-columns: 1.5fr 1fr .78fr .72fr auto auto;
  gap: 10px;
  align-items: center;
  margin-bottom: 14px;
}

.filter-input {
  height: 36px;
  border: 1px solid #dfe7ea;
  border-radius: 10px;
  background: #f6f9fa;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 0 13px;
  color: #75838c;
}

.filter-input input,
.filter-input select {
  width: 100%;
  min-width: 0;
  border: 0;
  outline: 0;
  background: transparent;
  color: #25313a;
  font-size: 13px;
}

.dark-btn,
.ghost-btn,
.danger-btn,
.subtle-action,
.dark-action,
.danger-action {
  border: 0;
  cursor: pointer;
  transition: transform .16s ease, opacity .16s ease;
}

.dark-btn,
.ghost-btn,
.danger-btn {
  height: 36px;
  border-radius: 10px;
  padding: 0 17px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 7px;
  font-size: 13.5px;
  font-weight: 700;
}

.dark-btn {
  color: #fff;
  background: #15232d;
}

.ghost-btn {
  border: 1px solid #dce4e7;
  color: #24313a;
  background: #f2f5f6;
}

.danger-btn {
  border: 1px solid #efd7d7;
  color: #b94343;
  background: #fff0f0;
}

.compact {
  padding: 0 14px;
}

.full {
  width: 100%;
}

button:disabled {
  cursor: not-allowed;
  opacity: .48;
}

.archive-table {
  width: 100%;
  border-radius: 15px;
  overflow: hidden;
}

.archive-table :deep(.el-table__inner-wrapper::before) {
  display: none;
}

.archive-table :deep(.el-table__header-wrapper th.el-table__cell) {
  height: 42px;
  background: #f4f7f8;
  border-bottom: 0;
  color: #697780;
  font-size: 12.5px;
  font-weight: 750;
}

.archive-table :deep(.el-table__body-wrapper td.el-table__cell) {
  height: 56px;
  border-bottom-color: #e8eef0;
  color: #61707a;
  font-size: 13.5px;
}

.archive-table :deep(.el-table__row:hover td.el-table__cell) {
  background: #f3faf8;
}

.person-name {
  color: #1f2b33;
  font-weight: 750;
}

.mini-pill {
  min-width: 54px;
  height: 28px;
  border-radius: 999px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 0 11px;
  font-size: 13px;
  font-weight: 750;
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
  min-width: 204px;
}

.subtle-action,
.dark-action,
.danger-action {
  height: 28px;
  min-width: 46px;
  border-radius: 10px;
  padding: 0 11px;
  font-size: 13px;
  font-weight: 750;
  white-space: nowrap;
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

.archive-footer {
  min-height: 56px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 18px;
  padding: 18px 8px 0;
  color: #7a878f;
  font-size: 12.5px;
}

.archive-footer :deep(.el-pagination) {
  --el-pagination-button-width: 34px;
  --el-pagination-button-height: 30px;
  --el-pagination-border-radius: 8px;
  gap: 6px;
}

.archive-footer :deep(.el-pagination.is-background .el-pager li.is-active) {
  background: #15232d;
}

.archive-dialog :deep(.el-dialog) {
  border-radius: 24px;
}

.archive-dialog :deep(.el-dialog__header) {
  display: none;
}

.archive-dialog :deep(.el-dialog__body) {
  padding: 0;
}

.archive-detail {
  position: relative;
  min-height: 676px;
  padding: 30px 34px 34px;
  color: #17222a;
}

.dialog-close {
  position: absolute;
  right: 26px;
  top: 31px;
  width: 30px;
  height: 30px;
  border: 1px solid #dce5e8;
  border-radius: 999px;
  background: #f2f5f6;
  color: #66737c;
  cursor: pointer;
}

.dialog-head {
  min-height: 58px;
  display: flex;
  justify-content: space-between;
  gap: 20px;
  padding-right: 42px;
  margin-bottom: 22px;
}

.dialog-head h3 {
  margin: 0;
  color: #17222a;
  font-family: var(--oa-font-serif);
  font-size: 24px;
  font-weight: 750;
}

.dialog-head p {
  margin: 6px 0 0;
  color: #6e7b84;
  font-size: 13px;
}

.dialog-status {
  display: flex;
  gap: 8px;
  align-items: flex-start;
}

.detail-layout {
  display: grid;
  grid-template-columns: 254px minmax(0, 1fr);
  gap: 22px;
}

.identity-panel,
.basic-panel {
  border: 1px solid #dce7ea;
  border-radius: 18px;
  background: #f8fbfb;
}

.identity-panel {
  padding: 20px 18px;
}

.identity-head {
  display: grid;
  grid-template-columns: 42px minmax(0, 1fr);
  gap: 12px;
  align-items: center;
  margin-bottom: 18px;
}

.identity-icon {
  width: 42px;
  height: 42px;
  border-radius: 14px;
  display: grid;
  place-items: center;
  color: #1c8a7a;
  background: #e6f5f1;
  font-size: 22px;
}

.identity-head strong {
  display: block;
  color: #17222a;
  font-size: 21px;
  font-weight: 850;
}

.identity-head p {
  margin: 4px 0 0;
  color: #667580;
  font-size: 12.5px;
  line-height: 1.45;
}

.identity-card {
  border: 1px solid #dce7ea;
  border-radius: 16px;
  background: #fff;
  padding: 18px;
}

.identity-card h4,
.basic-panel h4 {
  margin: 0;
  color: #17222a;
  font-size: 16px;
  font-weight: 850;
}

.identity-card p {
  margin: 7px 0 14px;
  color: #70808a;
  font-size: 12.5px;
}

.qr-stage {
  width: 136px;
  height: 136px;
  border: 1px solid #dce7ea;
  border-radius: 18px;
  background: #fff;
  display: grid;
  place-items: center;
  margin: 0 auto 16px;
  overflow: hidden;
}

.qr-stage img {
  width: 126px;
  height: 126px;
  display: block;
}

.qr-stage.is-empty {
  background: #f5f8f9;
  color: #a0acb4;
  font-size: 36px;
}

.identity-card small {
  display: block;
  margin-top: 13px;
  color: #70808a;
  font-size: 12px;
  line-height: 1.45;
}

.identity-actions {
  display: flex;
  gap: 10px;
  margin-top: 18px;
}

.basic-panel {
  padding: 22px;
}

.basic-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px 18px;
  margin-top: 18px;
}

.detail-field {
  min-height: 62px;
  border: 1px solid #e2e9ec;
  border-radius: 12px;
  background: #fff;
  padding: 10px 14px;
}

.detail-field.is-wide {
  grid-column: 1 / -1;
  min-height: 72px;
}

.detail-field span,
.detail-field strong {
  display: block;
}

.detail-field span {
  color: #8a969e;
  font-size: 12px;
  font-weight: 700;
}

.detail-field strong {
  margin-top: 6px;
  color: #26323a;
  font-size: 14.5px;
  font-weight: 750;
  line-height: 1.4;
}

.status-inline {
  display: flex !important;
  align-items: center;
  gap: 8px;
}

.inline-link {
  margin-left: 8px;
  border: 0;
  background: transparent;
  color: #1c8a7a;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 0;
  font-size: 12.5px;
  font-weight: 800;
}

.document-strip {
  min-height: 40px;
  border: 1px solid #dfe7ea;
  border-radius: 13px;
  background: #f6f9fa;
  display: grid;
  grid-template-columns: auto 1fr auto;
  align-items: center;
  gap: 16px;
  margin-top: 18px;
  padding: 0 16px;
}

.document-strip span {
  color: #667580;
  font-size: 13px;
  font-weight: 800;
}

.document-strip em {
  color: #8b98a0;
  font-size: 12.5px;
  font-style: normal;
}

@media (max-width: 1280px) {
  .archive-metrics {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .filter-strip {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
