Page({
  goBack() {
    wx.navigateBack({ delta: 1 })
  },
  goForm() {
    wx.navigateTo({ url: '/pages/register/form' })
  },
  goHome() {
    wx.switchTab({ url: '/pages/home/index' })
  }
})
