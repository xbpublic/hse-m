const auth = require('../../services/auth')
const session = require('../../utils/session')

Page({
  data: {
    loading: false,
    error: ''
  },

  onLoad() {
    if (session.isApprovedMember()) {
      wx.switchTab({ url: '/pages/home/index' })
    }
  },

  goCenter() {
    wx.navigateTo({ url: '/pages/center/index' })
  },

  goVisitor() {
    wx.switchTab({ url: '/pages/home/index' })
  },

  goRegister() {
    wx.navigateTo({ url: '/pages/register/index?from=entry' })
  },

  goTemporary() {
    wx.navigateTo({ url: '/pages/register/visitor-prompt?from=temporary' })
  },

  handlePhone(event) {
    const detail = event.detail || {}
    if (detail.errMsg && detail.errMsg !== 'getPhoneNumber:ok') {
      this.setData({ error: '需要授权手机号后才能继续注册。' })
      return
    }

    this.setData({ loading: true, error: '' })
    wx.login({
      success: async (loginRes) => {
        try {
          const data = await auth.elderWechatLogin({
            loginCode: loginRes.code,
            phoneCode: detail.code || '',
            encryptedData: detail.encryptedData || '',
            iv: detail.iv || ''
          })

          if (data.flowState === 'COMPLETE_PROFILE') {
            session.setRegisterContext({
              registerToken: data.registerToken,
              mobile: data.mobile,
              from: 'entry'
            })
            wx.navigateTo({ url: '/pages/register/form' })
            return
          }

          if (data.flowState === 'LOGIN_SUCCESS' && data.login) {
            session.saveLogin(data.login)
            wx.switchTab({ url: '/pages/home/index' })
            return
          }

          this.setData({ error: '登录状态未知，请稍后再试。' })
        } catch (error) {
          this.setData({ error: error.message || '微信授权登录失败。' })
        } finally {
          this.setData({ loading: false })
        }
      },
      fail: () => {
        this.setData({ loading: false, error: 'wx.login 调用失败，请检查微信环境。' })
      }
    })
  }
})
