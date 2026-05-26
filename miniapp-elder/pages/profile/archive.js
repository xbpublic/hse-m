const portal = require('../../services/portal')
const format = require('../../utils/format')

Page({
  data: {
    profile: {},
    genderText: ''
  },
  onShow() {
    this.load()
  },
  async load() {
    try {
      const profile = await portal.getProfile()
      this.setData({ profile, genderText: format.genderText(profile.gender) })
    } catch (error) {
      wx.showToast({ title: error.message || '档案加载失败', icon: 'none' })
    }
  },
  goForm() {
    wx.navigateTo({ url: '/pages/register/form' })
  },
  goBack() {
    wx.navigateBack({ delta: 1 })
  }
})
