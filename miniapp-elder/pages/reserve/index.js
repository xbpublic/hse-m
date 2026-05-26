const session = require('../../utils/session')
const activity = require('../../services/activity')
const reminder = require('../../services/reminder')
const format = require('../../utils/format')

Page({
  data: {
    visitor: false,
    dates: [],
    selectedDate: '',
    resources: [],
    slots: [],
    selected: null,
    loading: false,
    submitting: false
  },

  onShow() {
    const dates = format.nextSevenDays()
    this.setData({
      visitor: !session.getAccessToken(),
      dates,
      selectedDate: this.data.selectedDate || dates[0].date
    })
    this.load()
  },

  async load() {
    this.setData({ loading: true })
    try {
      const service = this.data.visitor ? activity.listPublicOccurrences : activity.listOccurrences
      const page = await service({
        page: 1,
        pageSize: 60,
        startDate: this.data.selectedDate,
        endDate: this.data.selectedDate,
        onlyBookable: false
      })
      const records = (page.records || []).map(enrich)
      this.setData({
        resources: records.slice(0, 10),
        slots: records.map((item) => Object.assign({}, item, toSlot(item, this.data.selected && this.data.selected.occurrenceId)))
      })
    } catch (error) {
      wx.showToast({ title: error.message || '资源加载失败', icon: 'none' })
      this.setData({ resources: [], slots: [] })
    } finally {
      this.setData({ loading: false })
    }
  },

  changeDate(event) {
    this.setData({ selectedDate: event.detail.value, selected: null })
    this.load()
  },

  selectSlot(event) {
    const selected = event.detail.value || event.detail.item
    this.setData({
      selected,
      slots: this.data.slots.map((item) => Object.assign({}, item, toSlot(item, selected.occurrenceId)))
    })
  },

  goHome() {
    wx.switchTab({ url: '/pages/home/index' })
  },

  goCourse() {
    wx.navigateTo({ url: '/pages/course/index' })
  },

  async submit() {
    if (!this.data.selected) {
      wx.showToast({ title: '请先选择时段', icon: 'none' })
      return
    }
    if (this.data.visitor) {
      session.setReturnContext({
        url: `/pages/reserve/index?occurrenceId=${this.data.selected.occurrenceId}`,
        resource: this.data.selected
      })
      wx.navigateTo({ url: '/pages/register/visitor-prompt' })
      return
    }
    this.setData({ submitting: true })
    try {
      const result = await activity.createBooking({ occurrenceId: this.data.selected.occurrenceId, seatCount: 1 })
      await requestReminder(result.bookingId)
      wx.navigateTo({ url: `/pages/reserve/success?bookingId=${result.bookingId}` })
    } catch (error) {
      wx.showToast({ title: error.message || '预约提交失败', icon: 'none' })
    } finally {
      this.setData({ submitting: false })
    }
  }
})

function enrich(item) {
  return Object.assign({}, item, {
    categoryText: format.categoryText(item.category),
    timeText: format.formatTimeRange(item.startTime, item.endTime)
  })
}

function toSlot(item, selectedId) {
  const state = format.slotState(item, selectedId)
  const texts = { available: '可预约', selected: '已选择', full: '已满', closed: item.alreadyBooked ? '已预约' : '不开放' }
  return {
    timeLabel: `${String(item.startTime || '').slice(11, 16)}-${String(item.endTime || '').slice(11, 16)}`,
    state,
    stateText: texts[state]
  }
}

function requestReminder(bookingId) {
  return new Promise((resolve) => {
    if (!wx.requestSubscribeMessage || !bookingId) {
      resolve()
      return
    }
    const env = require('../../config/env')
    wx.requestSubscribeMessage({
      tmplIds: [env.ACTIVITY_REMINDER_TEMPLATE_ID],
      success: async (res) => {
        await reminder.recordBookingReminderSubscription(bookingId, res[env.ACTIVITY_REMINDER_TEMPLATE_ID] || 'UNKNOWN', res).catch(() => {})
        resolve()
      },
      fail: () => resolve()
    })
  })
}
