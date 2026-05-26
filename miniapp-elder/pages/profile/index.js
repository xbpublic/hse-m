const session = require('../../utils/session')
const portal = require('../../services/portal')
const activity = require('../../services/activity')
const course = require('../../services/course')
const notification = require('../../services/notification')

Page({
  data: {
    visitor: false,
    profile: {},
    unreadCount: 0,
    stats: {}
  },
  onShow() {
    this.load()
  },
  async load() {
    const visitor = !session.getAccessToken()
    this.setData({ visitor })
    if (visitor) return
    try {
      const [profile, bookings, courses, unread] = await Promise.all([
        portal.getProfile(),
        activity.listBookings({ page: 1, pageSize: 20 }),
        course.listCourseEnrollments({ page: 1, pageSize: 20 }),
        notification.getUnreadCount()
      ])
      this.setData({
        profile,
        unreadCount: unread.unreadCount || 0,
        stats: {
          monthVisits: 0,
          bookingCount: (bookings.records || []).length,
          courseCount: (courses.records || []).length
        }
      })
    } catch (error) {
      wx.showToast({ title: error.message || '我的数据加载失败', icon: 'none' })
    }
  },
  goEntry() { wx.navigateTo({ url: '/pages/entry/index' }) },
  goBookings() { wx.navigateTo({ url: '/pages/profile/reservations' }) },
  goArchive() { wx.navigateTo({ url: '/pages/profile/archive' }) },
  goMessages() { wx.navigateTo({ url: '/pages/profile/messages' }) },
  goCenter() { wx.navigateTo({ url: '/pages/center/index' }) }
})
