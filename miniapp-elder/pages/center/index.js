const portal = require('../../services/portal')

Page({
  data: {
    info: {},
    loading: true
  },
  onLoad() {
    this.load()
  },
  async load() {
    try {
      const info = await portal.getCenterInfo()
      this.setData({ info })
    } catch (error) {
      this.setData({
        info: {
          name: '榆林老干部活动中心',
          summary: '为老干部提供活动、课程、文化体验和健康服务。',
          openingHours: '上午 8:00-12:00，下午 14:00-17:30',
          resources: ['舞蹈活动室', '棋牌室', '多功能活动室', '科技文化体验室']
        }
      })
    } finally {
      this.setData({ loading: false })
    }
  },
  goHome() {
    wx.switchTab({ url: '/pages/home/index' })
  }
})
