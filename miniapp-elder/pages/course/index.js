const course = require('../../services/course')
const session = require('../../utils/session')

Page({
  data: {
    plans: [],
    active: null,
    loading: false,
    submitting: false
  },
  onLoad() {
    this.load()
  },
  async load() {
    this.setData({ loading: true })
    try {
      const page = await course.listCoursePlans({ page: 1, pageSize: 10 })
      const plans = page.records || []
      this.setData({ plans, active: plans[0] || null })
    } catch (error) {
      wx.showToast({ title: error.message || '课程加载失败', icon: 'none' })
    } finally {
      this.setData({ loading: false })
    }
  },
  choose(event) {
    this.setData({ active: event.detail.item })
  },
  async submit() {
    const active = this.data.active
    if (!active) return
    if (!session.getAccessToken()) {
      session.setReturnContext({ url: `/pages/course/index?planId=${active.planId}`, resource: active })
      wx.navigateTo({ url: '/pages/register/visitor-prompt' })
      return
    }
    this.setData({ submitting: true })
    try {
      const result = await course.createCourseEnrollment(active.planId)
      wx.navigateTo({ url: `/pages/course/success?planId=${result.planId}` })
    } catch (error) {
      wx.showToast({ title: error.message || '课程报名失败', icon: 'none' })
    } finally {
      this.setData({ submitting: false })
    }
  },
  goBack() {
    wx.navigateBack({ delta: 1 })
  }
})
