function pad(value) {
  return String(value).padStart(2, '0')
}

function toDate(value) {
  if (!value) return null
  if (value instanceof Date) return value
  const text = String(value).replace(/-/g, '/').replace('T', ' ')
  const date = new Date(text)
  return Number.isNaN(date.getTime()) ? null : date
}

function formatDateTime(value) {
  if (!value) return '--'
  return String(value).replace('T', ' ').slice(0, 16)
}

function formatDate(value) {
  if (!value) return '--'
  return String(value).slice(0, 10)
}

function formatTimeRange(start, end) {
  const s = formatDateTime(start)
  const e = formatDateTime(end)
  if (s === '--' || e === '--') return '--'
  return `${s.slice(0, 10)} ${s.slice(11)}-${e.slice(11)}`
}

function formatTimeOnlyRange(start, end) {
  const s = formatDateTime(start)
  const e = formatDateTime(end)
  if (s === '--' || e === '--') return '--'
  return `${s.slice(11)}~${e.slice(11)}`
}

function formatHomeDate(value) {
  const date = toDate(value)
  if (!date) return '--'
  const today = new Date()
  const base = new Date(today.getFullYear(), today.getMonth(), today.getDate())
  const target = new Date(date.getFullYear(), date.getMonth(), date.getDate())
  const diff = Math.round((target.getTime() - base.getTime()) / 86400000)
  const prefix = diff === 0 ? '\u4eca\u5929' : (diff === 1 ? '\u660e\u5929' : `${date.getMonth() + 1}\u6708${date.getDate()}\u65e5`)
  return `${prefix} ${date.getMonth() + 1}\u6708${date.getDate()}\u65e5`
}

function nextSevenDays() {
  const days = []
  const week = ['\u5468\u65e5', '\u5468\u4e00', '\u5468\u4e8c', '\u5468\u4e09', '\u5468\u56db', '\u5468\u4e94', '\u5468\u516d']
  const now = new Date()
  for (let i = 0; i < 7; i += 1) {
    const d = new Date(now.getFullYear(), now.getMonth(), now.getDate() + i)
    const iso = `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
    days.push({
      date: iso,
      label: i === 0 ? '\u4eca\u5929' : (i === 1 ? '\u660e\u5929' : week[d.getDay()]),
      subLabel: `${d.getMonth() + 1}/${d.getDate()}`
    })
  }
  return days
}

function maskMobile(value) {
  const text = String(value || '')
  if (text.length < 7) return text
  return `${text.slice(0, 3)}****${text.slice(-4)}`
}

function genderText(value) {
  if (value === 'MALE') return '\u7537'
  if (value === 'FEMALE') return '\u5973'
  return value || '\u672a\u586b\u5199'
}

function bookingStatusText(value) {
  const map = {
    BOOKED: '\u5f85\u4f7f\u7528',
    WAITING: '\u5019\u8865\u4e2d',
    CHECKED_IN: '\u8fdb\u884c\u4e2d',
    COMPLETED: '\u5df2\u5b8c\u6210',
    CANCELLED: '\u5df2\u53d6\u6d88'
  }
  return map[value] || value || '\u672a\u77e5'
}

function categoryText(value) {
  const map = {
    FACILITY: '\u8bbe\u65bd',
    VENUE: '\u573a\u5730',
    ACTIVITY: '\u6d3b\u52a8',
    COURSE: '\u8bfe\u7a0b'
  }
  return map[String(value || '').toUpperCase()] || value || '\u8d44\u6e90'
}

function slotState(item, selectedId) {
  if (!item) return 'closed'
  if (Number(item.occurrenceId) === Number(selectedId)) return 'selected'
  if (item.alreadyBooked) return 'closed'
  if ((item.remainingCapacity || 0) <= 0 || item.status === 'FULL') return 'full'
  return item.bookable ? 'available' : 'closed'
}

module.exports = {
  formatDateTime,
  formatDate,
  formatTimeRange,
  formatTimeOnlyRange,
  formatHomeDate,
  nextSevenDays,
  maskMobile,
  genderText,
  bookingStatusText,
  categoryText,
  slotState
}
