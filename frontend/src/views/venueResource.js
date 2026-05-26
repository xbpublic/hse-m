export const statusOptions = [
  { label: '全部状态', value: '' },
  { label: '启用', value: 1 },
  { label: '停用', value: 0 }
]

export const blockTypeOptions = [
  { label: '全部类型', value: '' },
  { label: '维护', value: 'MAINTENANCE' },
  { label: '临时停用', value: 'CLOSURE' },
  { label: '中心占用', value: 'OCCUPIED' },
  { label: '其他', value: 'OTHER' }
]

export const blockStatusOptions = [
  { label: '全部状态', value: '' },
  { label: '有效', value: 1 },
  { label: '已取消', value: 0 }
]

export const normalizeFilter = (value) => (value === '' || value === null ? undefined : value)

export const pageRecords = (res) => res?.data?.records || res?.records || []

export const pageTotal = (res) => Number(res?.data?.total ?? res?.total ?? 0)

export const pageCurrent = (res, fallback = 1) => Number(res?.data?.page ?? res?.page ?? fallback)

export const pageSize = (res, fallback = 10) => Number(res?.data?.size ?? res?.data?.pageSize ?? res?.size ?? res?.pageSize ?? fallback)

export const buildRequestId = (prefix) => `${prefix}-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`

export const requestHeaders = (prefix) => ({
  headers: {
    'X-Request-Id': buildRequestId(prefix)
  }
})

export const formatDateTime = (value) => {
  if (!value) return '--'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return String(value).replace('T', ' ').slice(0, 16)
  const pad = (n) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`
}

export const formatTimeRange = (start, end) => {
  const left = start || '--'
  const right = end || '--'
  return `${left} - ${right}`
}

export const venueStatusText = (status) => Number(status) === 1 ? '开放' : '停用'

export const venueStatusClass = (status) => Number(status) === 1 ? 'is-success' : 'is-muted'

export const binaryText = (value) => Number(value) === 1 ? '是' : '否'

export const blockTypeText = (value) => ({
  MAINTENANCE: '维护',
  CLOSURE: '临时停用',
  OCCUPIED: '中心占用',
  OTHER: '其他'
}[value] || value || '--')

export const blockStatusText = (status) => Number(status) === 1 ? '有效' : '已取消'

export const blockStatusClass = (status) => Number(status) === 1 ? 'is-warning' : 'is-muted'

export const messageOf = (error, fallback = '操作失败') => error?.message || error?.responsePayload?.message || fallback
