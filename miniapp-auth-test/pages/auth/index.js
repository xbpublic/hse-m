const BASE_URL = 'https://hselgb.hanhai.bj.cn'

Page({
  data: {
    loginCode: '',
    phoneCode: '',
    loginLoading: false,
    authSubmitting: false,
    debugSubmitting: false,
    legacySubmitting: false,
    realtimeSubmitting: false,
    profileSubmitting: false,
    refreshSubmitting: false,
    logoutSubmitting: false,
    lastPhoneCode: '',
    phoneEventText: '',
    debugResponseText: '',
    privacyNeedAuthorization: false,
    privacyContractName: '',
    privacyEventText: '',
    flowState: '',
    needCompleteProfile: false,
    registerToken: '',
    accessToken: '',
    refreshToken: '',
    responseText: '',
    form: {
      realName: '测试老干部',
      gender: 'MALE',
      birthDate: '1965-08-12',
      idCardNo: '320101196508121234',
      formerUnit: '测试单位',
      rankLevel: '局级'
    }
  },

  formatJson(data) {
    try {
      return JSON.stringify(data, null, 2)
    } catch (error) {
      return String(data)
    }
  },

  setResponse(data) {
    this.setData({ responseText: this.formatJson(data) })
  },

  onLoad() {
    this.handlePrivacyCheck()
  },

  request({ url, method = 'POST', data }) {
    return new Promise((resolve, reject) => {
      wx.request({
        url: `${BASE_URL}${url}`,
        method,
        data,
        header: {
          'content-type': 'application/json'
        },
        success: (res) => {
          if (res.statusCode >= 200 && res.statusCode < 300) {
            resolve(res)
            return
          }
          reject({
            type: 'http',
            statusCode: res.statusCode,
            data: res.data,
            header: res.header
          })
        },
        fail: (err) => reject(err)
      })
    })
  },

  handlePrivacyCheck() {
    if (!wx.getPrivacySetting) {
      this.setData({
        privacyEventText: this.formatJson({ tips: '当前基础库不支持 wx.getPrivacySetting，请升级基础库或开发者工具后再试。' })
      })
      return
    }
    wx.getPrivacySetting({
      success: (res) => {
        this.setData({
          privacyNeedAuthorization: !!res.needAuthorization,
          privacyContractName: res.privacyContractName || '',
          privacyEventText: this.formatJson(res)
        })
      },
      fail: (err) => {
        this.setData({ privacyEventText: this.formatJson(err) })
      }
    })
  },

  handleOpenPrivacyContract() {
    if (!wx.openPrivacyContract) {
      wx.showToast({ title: '当前基础库不支持查看隐私协议', icon: 'none' })
      return
    }
    wx.openPrivacyContract({
      success: (res) => {
        this.setData({ privacyEventText: this.formatJson({ step: 'openPrivacyContract', raw: res }) })
      },
      fail: (err) => {
        this.setData({ privacyEventText: this.formatJson({ step: 'openPrivacyContract', error: err }) })
      }
    })
  },

  handleAgreePrivacyAuthorization(event) {
    this.setData({
      privacyNeedAuthorization: false,
      privacyEventText: this.formatJson({ step: 'agreePrivacyAuthorization', raw: event?.detail || event })
    })
  },

  handleWxLogin() {
    this.setData({ loginLoading: true })
    wx.login({
      success: (res) => {
        this.setData({
          loginCode: res.code || '',
          phoneCode: '',
          lastPhoneCode: '',
          authSubmitting: false,
          debugSubmitting: false,
          legacySubmitting: false,
          realtimeSubmitting: false,
          phoneEventText: ''
        })
        this.setResponse({ step: 'wx.login', raw: res })
      },
      fail: (err) => {
        this.setResponse({ step: 'wx.login', error: err })
      },
      complete: () => {
        this.setData({ loginLoading: false })
      }
    })
  },

  async handleGetPhoneNumber(event) {
    const detail = event?.detail || {}
    const phoneCode = detail.code || ''
    this.setData({ phoneEventText: this.formatJson(detail) })
    if (!this.data.loginCode) {
      wx.showToast({ title: '请先执行 wx.login', icon: 'none' })
      return
    }
    if (detail.errMsg && detail.errMsg !== 'getPhoneNumber:ok') {
      this.setResponse({ step: 'getPhoneNumber', raw: detail, tips: '微信手机号授权未成功，请确认点击了允许并在真机环境下操作' })
      return
    }
    if (!phoneCode) {
      this.setResponse({ step: 'getPhoneNumber', raw: detail, tips: '未拿到 phoneCode，请检查真机授权、基础库版本或小程序当前能力是否可用' })
      return
    }
    if (this.data.authSubmitting) {
      wx.showToast({ title: '请求处理中，请勿重复点击', icon: 'none' })
      return
    }
    if (phoneCode === this.data.lastPhoneCode) {
      wx.showToast({ title: '该手机号授权码已提交，请重新授权', icon: 'none' })
      return
    }

    this.setData({
      phoneCode,
      lastPhoneCode: phoneCode,
      authSubmitting: true
    })

    try {
      const res = await this.request({
        url: '/api/auth/elder/wechat-login',
        data: {
          loginCode: this.data.loginCode,
          phoneCode,
          deviceId: 'wx-devtools-test'
        }
      })
      const payload = res.data || {}
      const data = payload.data || {}
      this.setData({
        flowState: data.flowState || '',
        needCompleteProfile: !!data.needCompleteProfile,
        registerToken: data.registerToken || '',
        accessToken: data.login?.token || '',
        refreshToken: data.login?.refreshToken || ''
      })
      this.setResponse(payload)
    } catch (error) {
      this.setResponse({ step: 'wechat-login', error })
    } finally {
      this.setData({ authSubmitting: false })
    }
  },

  async handleDebugGetPhoneNumber(event) {
    const detail = event?.detail || {}
    this.setData({ phoneEventText: this.formatJson(detail) })
    if (detail.errMsg && detail.errMsg !== 'getPhoneNumber:ok') {
      this.setData({ debugResponseText: this.formatJson({ step: 'debug-getPhoneNumber', raw: detail, tips: '手机号授权未成功，不会调用后端 debug 接口' }) })
      return
    }
    if (!detail.code) {
      this.setData({ debugResponseText: this.formatJson({ step: 'debug-getPhoneNumber', raw: detail, tips: '未获取到 phoneCode' }) })
      return
    }
    if (this.data.debugSubmitting) return
    this.setData({ debugSubmitting: true, debugResponseText: '' })
    try {
      const res = await this.request({
        url: '/api/auth/debug/wechat-phone',
        data: {
          phoneCode: detail.code
        }
      })
      this.setData({ debugResponseText: this.formatJson(res.data || {}) })
    } catch (error) {
      this.setData({ debugResponseText: this.formatJson({ step: 'debug-getPhoneNumber', error }) })
    } finally {
      this.setData({ debugSubmitting: false })
    }
  },

  async handleLegacyPhoneDecrypt(event) {
    const detail = event?.detail || {}
    this.setData({ phoneEventText: this.formatJson(detail) })
    if (detail.errMsg && detail.errMsg !== 'getPhoneNumber:ok') {
      this.setData({ debugResponseText: this.formatJson({ step: 'debug-legacy-phone', raw: detail, tips: '手机号授权未成功，不会调用旧方式解密接口' }) })
      return
    }
    if (!this.data.loginCode) {
      wx.showToast({ title: '请先执行 wx.login', icon: 'none' })
      return
    }
    if (!detail.encryptedData || !detail.iv) {
      this.setData({ debugResponseText: this.formatJson({ step: 'debug-legacy-phone', raw: detail, tips: '旧方式缺少 encryptedData 或 iv' }) })
      return
    }
    if (this.data.legacySubmitting) return
    this.setData({ legacySubmitting: true, debugResponseText: '' })
    try {
      const res = await this.request({
        url: '/api/auth/debug/wechat-phone-legacy',
        data: {
          loginCode: this.data.loginCode,
          encryptedData: detail.encryptedData,
          iv: detail.iv
        }
      })
      this.setData({ debugResponseText: this.formatJson(res.data || {}) })
    } catch (error) {
      this.setData({ debugResponseText: this.formatJson({ step: 'debug-legacy-phone', error }) })
    } finally {
      this.setData({ legacySubmitting: false })
    }
  },

  async handleRealtimePhoneNumber(event) {
    const detail = event?.detail || {}
    this.setData({ phoneEventText: this.formatJson(detail) })
    if (detail.errMsg && detail.errMsg !== 'getRealtimePhoneNumber:ok') {
      this.setData({ debugResponseText: this.formatJson({ step: 'debug-getRealtimePhoneNumber', raw: detail, tips: '实时手机号授权未成功，不会调用后端 debug 接口' }) })
      return
    }
    if (!detail.code) {
      this.setData({ debugResponseText: this.formatJson({ step: 'debug-getRealtimePhoneNumber', raw: detail, tips: '未获取到 realtime phoneCode' }) })
      return
    }
    if (this.data.realtimeSubmitting) return
    this.setData({ realtimeSubmitting: true, debugResponseText: '' })
    try {
      const res = await this.request({
        url: '/api/auth/debug/wechat-phone',
        data: {
          phoneCode: detail.code
        }
      })
      this.setData({ debugResponseText: this.formatJson(res.data || {}) })
    } catch (error) {
      this.setData({ debugResponseText: this.formatJson({ step: 'debug-getRealtimePhoneNumber', error }) })
    } finally {
      this.setData({ realtimeSubmitting: false })
    }
  },

  handleFormInput(event) {
    const { field } = event.currentTarget.dataset
    const { value } = event.detail
    this.setData({
      [`form.${field}`]: value
    })
  },

  async handleCompleteProfile() {
    if (!this.data.registerToken) {
      wx.showToast({ title: '缺少 registerToken', icon: 'none' })
      return
    }

    if (this.data.profileSubmitting) {
      return
    }
    this.setData({ profileSubmitting: true })
    try {
      const res = await this.request({
        url: '/api/auth/elder/complete-profile',
        data: {
          registerToken: this.data.registerToken,
          ...this.data.form,
          deviceId: 'wx-devtools-test'
        }
      })
      const payload = res.data || {}
      const data = payload.data || {}
      this.setData({
        accessToken: data.token || '',
        refreshToken: data.refreshToken || '',
        flowState: data.nextAction || 'REGISTER_SUCCESS',
        needCompleteProfile: false
      })
      this.setResponse(payload)
    } catch (error) {
      this.setResponse({ step: 'complete-profile', error })
    } finally {
      this.setData({ profileSubmitting: false })
    }
  },

  async handleRefreshToken() {
    if (!this.data.refreshToken) {
      wx.showToast({ title: '缺少 refreshToken', icon: 'none' })
      return
    }
    if (this.data.refreshSubmitting) {
      return
    }
    this.setData({ refreshSubmitting: true })
    try {
      const res = await this.request({
        url: '/api/auth/token/refresh',
        data: {
          refreshToken: this.data.refreshToken,
          deviceId: 'wx-devtools-test'
        }
      })
      const payload = res.data || {}
      const data = payload.data || {}
      this.setData({
        accessToken: data.accessToken || '',
        refreshToken: data.refreshToken || this.data.refreshToken
      })
      this.setResponse(payload)
    } catch (error) {
      this.setResponse({ step: 'refresh-token', error })
    } finally {
      this.setData({ refreshSubmitting: false })
    }
  },

  async handleLogout() {
    if (!this.data.refreshToken) {
      wx.showToast({ title: '缺少 refreshToken', icon: 'none' })
      return
    }
    if (this.data.logoutSubmitting) {
      return
    }
    this.setData({ logoutSubmitting: true })
    try {
      const res = await this.request({
        url: '/api/auth/logout',
        data: {
          refreshToken: this.data.refreshToken,
          deviceId: 'wx-devtools-test'
        }
      })
      this.setData({
        accessToken: '',
        refreshToken: '',
        flowState: 'LOGOUT_SUCCESS'
      })
      this.setResponse(res.data || {})
    } catch (error) {
      this.setResponse({ step: 'logout', error })
    } finally {
      this.setData({ logoutSubmitting: false })
    }
  }
})
