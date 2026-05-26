Page({
  data: {
    error: ''
  },
  scan() {
    if (!wx.scanCode) {
      this.setData({ error: '当前微信版本不支持扫码。' })
      return
    }
    wx.scanCode({
      onlyFromCamera: true,
      success: (res) => this.routeQr(res.result || ''),
      fail: (err) => {
        this.setData({ error: err.errMsg || '打开相机失败' })
      }
    })
  },
  routeQr(result) {
    const text = String(result || '')
    if (text.indexOf('CENTER_INFO') >= 0) {
      wx.navigateTo({ url: '/pages/center/index' })
      return
    }
    if (text.indexOf('COURSE') >= 0) {
      wx.navigateTo({ url: '/pages/course/index' })
      return
    }
    if (text.indexOf('RESOURCE') >= 0) {
      wx.switchTab({ url: '/pages/reserve/index' })
      return
    }
    wx.navigateTo({ url: `/pages/scan/result?status=unsupported&content=${encodeURIComponent(text)}` })
  },
  simulate() {
    wx.navigateTo({ url: '/pages/scan/result?status=unsupported' })
  }
})
