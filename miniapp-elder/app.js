const session = require('./utils/session')

App({
  globalData: {
    privacyNeedAuthorization: false,
    privacyContractName: '',
    bootstrapped: false
  },

  onLaunch() {
    session.restore()
    this.checkPrivacy()
    this.globalData.bootstrapped = true
  },

  checkPrivacy() {
    if (!wx.getPrivacySetting) return
    wx.getPrivacySetting({
      success: (res) => {
        this.globalData.privacyNeedAuthorization = !!res.needAuthorization
        this.globalData.privacyContractName = res.privacyContractName || ''
      }
    })
  }
})
