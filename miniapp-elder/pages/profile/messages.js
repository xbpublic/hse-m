const notification = require('../../services/notification')

Page({
  data: {
    records: []
  },
  onShow() {
    this.load()
  },
  async load() {
    try {
      const data = await notification.listNotifications({ page: 1, size: 30 })
      this.setData({ records: (data.pageData && data.pageData.records) || [] })
    } catch (error) {
      wx.showToast({ title: error.message || '通知加载失败', icon: 'none' })
    }
  },
  async read(event) {
    const id = event.currentTarget.dataset.id
    await notification.markRead(id).catch(() => {})
    this.load()
  },
  markAll() {
    notification.markAllRead().then(() => this.load())
  },
  goBack() {
    wx.navigateBack({ delta: 1 })
  }
})
