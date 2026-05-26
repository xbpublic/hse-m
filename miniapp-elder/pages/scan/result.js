Page({
  data: {
    status: 'unsupported',
    title: '请出示身份码或预约码',
    content: '用户端暂不直接完成签到。请在首页或预约详情页出示身份码/预约码，由工作人员扫码核验。'
  },
  onLoad(query) {
    if (query.status === 'center') {
      this.setData({ title: '识别成功', content: '已识别中心信息二维码。' })
    }
  },
  goHome() {
    wx.switchTab({ url: '/pages/home/index' })
  },
  goScan() {
    wx.switchTab({ url: '/pages/scan/index' })
  }
})
