const activity = require('../../services/activity')
const course = require('../../services/course')
const format = require('../../utils/format')

Page({
  data: {
    tab: 'ALL',
    records: [],
    courses: []
  },
  onShow() {
    this.load()
  },
  async load() {
    try {
      const [bookings, courses] = await Promise.all([
        activity.listBookings({ page: 1, pageSize: 50, bookingStatus: this.data.tab === 'ALL' ? '' : this.data.tab }),
        course.listCourseEnrollments({ page: 1, pageSize: 20 })
      ])
      this.setData({
        records: (bookings.records || []).map((item) => Object.assign({}, item, {
          timeText: format.formatTimeRange(item.occurrenceStartTime, item.occurrenceEndTime),
          statusText: format.bookingStatusText(item.bookingStatus)
        })),
        courses: courses.records || []
      })
    } catch (error) {
      wx.showToast({ title: error.message || '预约记录加载失败', icon: 'none' })
    }
  },
  switchTab(event) {
    this.setData({ tab: event.currentTarget.dataset.tab })
    this.load()
  },
  goDetail(event) {
    wx.navigateTo({ url: `/pages/reserve/detail?bookingId=${event.currentTarget.dataset.id}` })
  },
  goHome() {
    wx.switchTab({ url: '/pages/home/index' })
  }
})
