const auth = require('../../services/auth')
const session = require('../../utils/session')

Page({
  data: {
    loading: false,
    error: '',
    mobileMasked: '',
    form: {
      realName: '',
      gender: 'MALE',
      birthDate: '',
      mobile: '',
      idCardNo: '',
      formerUnit: '',
      rankLevel: ''
    }
  },

  onLoad() {
    const context = session.getRegisterContext() || {}
    this.setData({
      mobileMasked: context.mobile || '',
      'form.mobile': context.mobile || ''
    })
  },

  input(event) {
    const field = event.currentTarget.dataset.field
    this.setData({ [`form.${field}`]: event.detail.value })
  },

  chooseGender(event) {
    this.setData({ 'form.gender': event.detail.value })
  },

  chooseBirthDate(event) {
    this.setData({ 'form.birthDate': event.detail.value })
  },

  goBack() {
    wx.navigateBack({ delta: 1 })
  },

  validate() {
    const form = this.data.form
    if (!form.realName.trim()) return '请填写姓名'
    if (!form.gender) return '请选择性别'
    if (!form.birthDate) return '请选择出生日期'
    if (!form.mobile) return '缺少微信授权手机号，请重新授权'
    return ''
  },

  async submit() {
    const message = this.validate()
    if (message) {
      this.setData({ error: message })
      return
    }
    const context = session.getRegisterContext() || {}
    if (!context.registerToken) {
      this.setData({ error: '注册令牌已过期，请重新从微信授权进入。' })
      return
    }
    this.setData({ loading: true, error: '' })
    try {
      const login = await auth.completeProfile(Object.assign({}, this.data.form, {
        registerToken: context.registerToken
      }))
      session.saveLogin(login)
      const ret = session.getReturnContext()
      session.setRegisterContext(null)
      if (ret && ret.url) {
        wx.redirectTo({ url: ret.url })
      } else {
        wx.switchTab({ url: '/pages/home/index' })
      }
    } catch (error) {
      this.setData({ error: error.message || '资料提交失败，请稍后再试。' })
    } finally {
      this.setData({ loading: false })
    }
  }
})
