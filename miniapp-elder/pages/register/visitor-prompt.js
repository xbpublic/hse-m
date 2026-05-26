const session = require('../../utils/session')

Page({
  data: {
    resource: {}
  },
  onLoad() {
    this.setData({ resource: (session.getReturnContext() || {}).resource || {} })
  },
  goBack() {
    wx.navigateBack({ delta: 1 })
  },
  startRegister() {
    wx.navigateTo({ url: '/pages/entry/index' })
  }
})
