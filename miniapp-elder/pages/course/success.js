Page({
  goBookings() {
    wx.navigateTo({ url: '/pages/profile/reservations' })
  },
  goHome() {
    wx.switchTab({ url: '/pages/home/index' })
  }
})
