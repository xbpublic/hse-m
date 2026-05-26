const activity = require('../../services/activity')
const codeService = require('../../services/qrcode')
const qrcode = require('../../utils/qrcode')
const format = require('../../utils/format')

Page({
  data: {
    bookingId: '',
    detail: {},
    code: {},
    timeText: '',
    cancelVisible: false
  },
  onLoad(query) {
    this.setData({ bookingId: query.bookingId || '' })
    this.load()
  },
  async load() {
    if (!this.data.bookingId) return
    try {
      const [detail, code] = await Promise.all([
        activity.getBookingDetail(this.data.bookingId),
        codeService.getBookingCode(this.data.bookingId)
      ])
      this.setData({ detail, code, timeText: format.formatTimeRange(detail.occurrenceStartTime, detail.occurrenceEndTime) })
      setTimeout(() => qrcode.drawQr('bookingQr', code.qrContent, 240), 80)
    } catch (error) {
      wx.showToast({ title: error.message || '详情加载失败', icon: 'none' })
    }
  },
  openCancel() {
    this.setData({ cancelVisible: true })
  },
  closeCancel() {
    this.setData({ cancelVisible: false })
  },
  async confirmCancel() {
    try {
      await activity.cancelBooking(this.data.bookingId, '用户取消预约')
      this.setData({ cancelVisible: false })
      wx.redirectTo({ url: '/pages/profile/reservations' })
    } catch (error) {
      wx.showToast({ title: error.message || '取消失败', icon: 'none' })
    }
  },
  goBack() {
    wx.navigateBack({ delta: 1 })
  },
  goReserve() {
    wx.switchTab({ url: '/pages/reserve/index' })
  }
})
