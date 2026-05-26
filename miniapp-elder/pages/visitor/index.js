Page({
  goEntry() {
    wx.navigateBack({
      fail: () => wx.redirectTo({ url: '/pages/entry/index' })
    })
  },

  goRegister() {
    wx.navigateTo({ url: '/pages/register/index?from=visitor' })
  },

  goCourse() {
    wx.navigateTo({ url: '/pages/course/index?from=visitor' })
  },

  goReserve() {
    wx.navigateTo({ url: '/pages/reserve/visitor' })
  },

  goVisitorReserve() {
    wx.navigateTo({ url: '/pages/reserve/visitor' })
  },

  goScan() {
    wx.navigateTo({ url: '/pages/scan/index?from=visitor' })
  }
})
