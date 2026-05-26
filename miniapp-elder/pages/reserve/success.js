const activity = require('../../services/activity')
const format = require('../../utils/format')

Page({
  data: {
    bookingId: '',
    detail: {},
    timeText: ''
  },
  onLoad(query) {
    this.setData({ bookingId: query.bookingId || '' })
    this.load()
  },
  async load() {
    if (!this.data.bookingId) return
    try {
      const detail = await activity.getBookingDetail(this.data.bookingId)
      this.setData({ detail, timeText: format.formatTimeRange(detail.occurrenceStartTime, detail.occurrenceEndTime) })
    } catch (error) {}
  },
  goDetail() {
    wx.redirectTo({ url: `/pages/reserve/detail?bookingId=${this.data.bookingId}` })
  },
  goHome() {
    wx.switchTab({ url: '/pages/home/index' })
  }
})
