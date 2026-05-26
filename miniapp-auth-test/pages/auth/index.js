const BASE_URL = 'https://hselgb.hanhai.bj.cn'
const DEVICE_ID = 'elder-miniapp-main'
const ACTIVITY_REMINDER_TEMPLATE_ID = 'TWfqDOecV2s1jU_fkzNZnqZmRBxy88R7asRXIeTPdDI'

Page({
  data: {
    stage: 'landing',
    loading: false,
    refreshing: false,
    privacyNeedAuthorization: false,
    privacyContractName: '',
    loginCode: '',
    accessToken: '',
    refreshToken: '',
    flowState: '',
    registerToken: '',
    mobile: '',
    lastPhoneCode: '',
    verifyStatus: '',
    accountStatus: '',
    canReserve: false,
    canApplyCertificate: false,
    userName: '',
    lastError: '',
    statusText: '',
    portalLoading: false,
    activityWeekStart: '',
    activityWeekEnd: '',
    activityOccurrences: [],
    myBookings: [],
    bookingSeatCount: 1,
    bookingSubmitting: false,
    bookingCodeLoadingId: '',
    reminderBookingLoadingId: '',
    identityCodeLoading: false,
    activityReminderTemplateId: ACTIVITY_REMINDER_TEMPLATE_ID,
    activityReminderLoading: false,
    activityReminderEnabled: false,
    activityReminderAuthStatus: 'UNKNOWN',
    activityReminderStatusText: '未开启提醒',
    latestBookingResult: null,
    latestBookingCode: null,
    latestIdentityCode: null,
    form: {
      realName: '',
      gender: 'MALE',
      formerUnit: '',
      rankLevel: '',
      birthDate: '',
      idCardNo: ''
    }
  },

  onLoad() {
    this.restoreSession()
    this.checkPrivacy()
  },

  restoreSession() {
    const accessToken = wx.getStorageSync('olderadmin_access_token') || ''
    const refreshToken = wx.getStorageSync('olderadmin_refresh_token') || ''
    const cachedUser = wx.getStorageSync('olderadmin_user') || {}
    if (!accessToken) {
      return
    }
    this.setData({
      accessToken,
      refreshToken,
      userName: cachedUser.realName || cachedUser.username || '',
      verifyStatus: cachedUser.verifyStatus || '',
      accountStatus: cachedUser.accountStatus || '',
      canReserve: cachedUser.canReserve || false,
      canApplyCertificate: cachedUser.canApplyCertificate || false,
      stage: cachedUser.verifyStatus === 'APPROVED' ? 'home' : 'review'
    })
    this.refreshAccessContext()
  },

  request({ url, method = 'POST', data, auth = false }) {
    return new Promise((resolve, reject) => {
      const header = {
        'content-type': 'application/json'
      }
      if (auth && this.data.accessToken) {
        header.Authorization = `Bearer ${this.data.accessToken}`
      }
      wx.request({
        url: `${BASE_URL}${url}`,
        method,
        data,
        header,
        success: (res) => {
          if (res.statusCode >= 200 && res.statusCode < 300 && res.data && res.data.success !== false) {
            resolve(res.data)
            return
          }
          reject(res.data || { message: `请求失败：${res.statusCode}` })
        },
        fail: reject
      })
    })
  },

  checkPrivacy() {
    if (!wx.getPrivacySetting) {
      return
    }
    wx.getPrivacySetting({
      success: (res) => {
        this.setData({
          privacyNeedAuthorization: !!res.needAuthorization,
          privacyContractName: res.privacyContractName || ''
        })
      }
    })
  },

  openPrivacyContract() {
    if (!wx.openPrivacyContract) {
      wx.showToast({ title: '当前版本不支持查看隐私协议', icon: 'none' })
      return
    }
    wx.openPrivacyContract()
  },

  agreePrivacyAuthorization(event) {
    this.setData({ privacyNeedAuthorization: false })
  },

  handleWechatLogin(event) {
    const detail = event && event.detail ? event.detail : {}
    if (detail.errMsg && detail.errMsg !== 'getPhoneNumber:ok') {
      this.setData({ lastError: '未完成手机号授权，请重新点击并选择允许。' })
      return
    }
    if (!detail.encryptedData && !detail.iv && !detail.code) {
      this.setData({ lastError: '没有拿到微信手机号授权信息，请使用真机或检查小程序能力。' })
      return
    }
    if (this.data.loading) {
      return
    }
    this.setData({
      loading: true,
      lastError: '',
      lastPhoneCode: detail.code || '',
      statusText: '正在唤起微信安全登录'
    })
    wx.login({
      success: async (loginRes) => {
        if (!loginRes.code) {
          this.setData({ lastError: '微信登录 code 为空，请稍后重试。' })
          return
        }
        this.setData({ loginCode: loginRes.code, statusText: '正在校验身份与手机号' })
        await this.submitWechatLogin(loginRes.code, detail)
      },
      fail: () => {
        this.setData({ lastError: 'wx.login 调用失败，请检查微信环境。' })
      },
      complete: () => {
        this.setData({ loading: false, statusText: '' })
      }
    })
  },

  async submitWechatLogin(loginCode, phoneDetail) {
    try {
      const payload = await this.request({
        url: '/api/auth/elder/wechat-login',
        data: {
          loginCode,
          phoneCode: phoneDetail.code || '',
          encryptedData: phoneDetail.encryptedData || '',
          iv: phoneDetail.iv || '',
          deviceId: DEVICE_ID
        }
      })
      const data = payload.data || {}
      this.setData({
        flowState: data.flowState || '',
        registerToken: data.registerToken || '',
        mobile: data.mobile || '',
        lastPhoneCode: phoneDetail.code || this.data.lastPhoneCode
      })
      if (data.flowState === 'COMPLETE_PROFILE') {
        this.setData({ stage: 'profile' })
        return
      }
      if (data.flowState === 'LOGIN_SUCCESS' && data.login) {
        this.saveLogin(data.login)
        await this.afterLogin()
        return
      }
      this.setData({ lastError: payload.message || '登录状态未知，请稍后重试。' })
    } catch (error) {
      this.setData({ lastError: error.message || '微信授权登录失败。' })
    }
  },

  handleInput(event) {
    const field = event.currentTarget.dataset.field
    this.setData({
      [`form.${field}`]: event.detail.value
    })
  },

  chooseGender(event) {
    this.setData({
      'form.gender': event.currentTarget.dataset.value
    })
  },

  validateProfile() {
    const form = this.data.form
    if (!form.realName.trim()) return '请填写姓名'
    if (!form.formerUnit.trim()) return '请填写原单位'
    if (!form.rankLevel.trim()) return '请填写原职级'
    return ''
  },

  async submitProfile() {
    const message = this.validateProfile()
    if (message) {
      wx.showToast({ title: message, icon: 'none' })
      return
    }
    if (!this.data.registerToken) {
      this.setData({ lastError: '注册信息已过期，请重新授权登录。', stage: 'landing' })
      return
    }
    this.setData({ loading: true, lastError: '', statusText: '正在提交资料' })
    try {
      const payload = await this.request({
        url: '/api/auth/elder/complete-profile',
        data: Object.assign({}, this.data.form, {
          registerToken: this.data.registerToken,
          deviceId: DEVICE_ID
        })
      })
      this.saveLogin(payload.data || {})
      await this.afterLogin()
    } catch (error) {
      this.setData({ lastError: error.message || '资料提交失败，请稍后重试。' })
    } finally {
      this.setData({ loading: false, statusText: '' })
    }
  },

  saveLogin(login) {
    const user = login.user || {}
    const sessionUser = {
      username: user.username || '',
      realName: user.realName || '',
      verifyStatus: login.verifyStatus || '',
      accountStatus: login.accountStatus || ''
    }
    wx.setStorageSync('olderadmin_access_token', login.token || '')
    wx.setStorageSync('olderadmin_refresh_token', login.refreshToken || '')
    wx.setStorageSync('olderadmin_user', sessionUser)
    this.setData({
      accessToken: login.token || '',
      refreshToken: login.refreshToken || '',
      userName: sessionUser.realName || sessionUser.username || '',
      verifyStatus: sessionUser.verifyStatus,
      accountStatus: sessionUser.accountStatus
    })
  },

  async afterLogin() {
    await this.refreshAccessContext()
  },

  async refreshAccessContext() {
    if (!this.data.accessToken) {
      return
    }
    this.setData({ refreshing: true, lastError: '' })
    try {
      let data = await this.fetchAccessContext()
      this.setData({
        verifyStatus: data.verifyStatus || this.data.verifyStatus,
        accountStatus: data.accountStatus || this.data.accountStatus,
        canReserve: !!data.canReserve,
        canApplyCertificate: !!data.canApplyCertificate
      })
      const cachedUser = wx.getStorageSync('olderadmin_user') || {}
      cachedUser.verifyStatus = data.verifyStatus || cachedUser.verifyStatus
      cachedUser.accountStatus = data.accountStatus || cachedUser.accountStatus
      cachedUser.canReserve = !!data.canReserve
      cachedUser.canApplyCertificate = !!data.canApplyCertificate
      wx.setStorageSync('olderadmin_user', cachedUser)
      if (data.verifyStatus === 'APPROVED' && data.accountStatus === 'ENABLED') {
        this.setData({ stage: 'home' })
        await this.loadPortalData()
      } else {
        this.setData({ stage: 'review' })
      }
    } catch (error) {
      if (this.data.refreshToken) {
        try {
          await this.refreshToken()
          const data = await this.fetchAccessContext()
          this.setData({
            verifyStatus: data.verifyStatus || this.data.verifyStatus,
            accountStatus: data.accountStatus || this.data.accountStatus,
            canReserve: !!data.canReserve,
            canApplyCertificate: !!data.canApplyCertificate,
            stage: data.verifyStatus === 'APPROVED' && data.accountStatus === 'ENABLED' ? 'home' : 'review'
          })
          const cachedUser = wx.getStorageSync('olderadmin_user') || {}
          cachedUser.verifyStatus = data.verifyStatus || cachedUser.verifyStatus
          cachedUser.accountStatus = data.accountStatus || cachedUser.accountStatus
          cachedUser.canReserve = !!data.canReserve
          cachedUser.canApplyCertificate = !!data.canApplyCertificate
          wx.setStorageSync('olderadmin_user', cachedUser)
          if (this.data.stage === 'home') {
            await this.loadPortalData()
          }
          return
        } catch (refreshError) {
          this.clearSession()
          this.setData({ stage: 'landing', lastError: refreshError.message || '登录已过期，请重新授权。' })
          return
        }
      }
      this.setData({ lastError: error.message || '审核状态刷新失败。' })
    } finally {
      this.setData({ refreshing: false })
    }
  },

  async fetchAccessContext() {
    const payload = await this.request({
      url: '/api/user/access-context',
      method: 'GET',
      auth: true
    })
    return payload.data || {}
  },

  async refreshToken() {
    try {
      const payload = await this.request({
        url: '/api/auth/token/refresh',
        data: {
          refreshToken: this.data.refreshToken,
          deviceId: DEVICE_ID
        }
      })
      const data = payload.data || {}
      wx.setStorageSync('olderadmin_access_token', data.accessToken || '')
      wx.setStorageSync('olderadmin_refresh_token', data.refreshToken || this.data.refreshToken)
      this.setData({
        accessToken: data.accessToken || '',
        refreshToken: data.refreshToken || this.data.refreshToken
      })
    } catch (error) {
      this.clearSession()
      this.setData({ stage: 'landing', lastError: '登录已过期，请重新授权。' })
    }
  },

  async loadPortalData() {
    if (!this.data.accessToken || this.data.stage !== 'home') {
      return
    }
    this.setData({ portalLoading: true, lastError: '' })
    try {
      await Promise.all([
        this.loadActivityOccurrences(),
        this.loadMyBookings(),
        this.loadReminderSubscriptionStatus()
      ])
      this.setData({ statusText: '预约数据已刷新' })
    } catch (error) {
      this.setData({ lastError: error.message || '预约数据加载失败。' })
    } finally {
      this.setData({ portalLoading: false })
    }
  },

  async loadActivityOccurrences() {
    const payload = await this.request({
      url: '/api/user/activity-occurrences/week?onlyBookable=false',
      method: 'GET',
      auth: true
    })
    const week = payload.data || {}
    this.setData({
      activityWeekStart: week.weekStart || '',
      activityWeekEnd: week.weekEnd || '',
      activityOccurrences: this.flattenWeekOccurrences(week)
    })
  },

  flattenWeekOccurrences(week) {
    const days = Array.isArray(week.days) ? week.days : []
    const items = []
    days.forEach((day) => {
      const dayItems = Array.isArray(day.items) ? day.items : []
      dayItems.forEach((item) => {
        items.push(Object.assign({}, item, {
          date: day.date || '',
          startText: this.formatDateTime(item.startTime),
          endText: this.formatDateTime(item.endTime),
          bookableText: item.alreadyBooked ? '已预约' : (item.bookable ? '可预约' : '不可预约'),
          canSubmitBooking: !!item.bookable && !item.alreadyBooked,
          statusPillClass: item.bookable && !item.alreadyBooked ? 'ok' : ''
        }))
      })
    })
    return items
  },

  async loadMyBookings() {
    const payload = await this.request({
      url: '/api/user/activity-bookings?page=1&size=20',
      method: 'GET',
      auth: true
    })
    const pageData = payload.data || {}
    const records = Array.isArray(pageData.records) ? pageData.records : []
    this.setData({
      myBookings: records.map((item) => Object.assign({}, item, {
        startText: this.formatDateTime(item.occurrenceStartTime),
        endText: this.formatDateTime(item.occurrenceEndTime),
        bookedText: this.formatDateTime(item.bookedAt),
        checkedInText: this.formatDateTime(item.checkInAt),
        canGenerateBookingCode: item.bookingStatus === 'BOOKED',
        canOpenReminder: item.bookingStatus === 'BOOKED' && item.reminderStatus !== 'SENT',
        reminderButtonText: item.reminderStatus === 'ENABLED' ? '重新授权提醒' : '开启提醒',
        reminderText: item.reminderStatusText || '未开启提醒',
        codeLoading: Number(item.bookingId) === Number(this.data.bookingCodeLoadingId),
        reminderLoading: Number(item.bookingId) === Number(this.data.reminderBookingLoadingId)
      }))
    })
  },

  async loadReminderSubscriptionStatus() {
    const payload = await this.request({
      url: '/api/user/activity-reminders/subscription',
      method: 'GET',
      auth: true
    })
    this.applyReminderSubscriptionStatus(payload.data || {})
  },

  applyReminderSubscriptionStatus(status) {
    const authStatus = status.authStatus || 'UNKNOWN'
    const enabled = !!status.enabled
    this.setData({
      activityReminderTemplateId: status.templateId || ACTIVITY_REMINDER_TEMPLATE_ID,
      activityReminderEnabled: enabled,
      activityReminderAuthStatus: authStatus,
      activityReminderStatusText: enabled ? '已开启活动提醒' : this.describeReminderAuthStatus(authStatus, status.wechatSubscribeEnabled)
    })
  },

  describeReminderAuthStatus(authStatus, backendEnabled) {
    if (backendEnabled === false) {
      return '后端提醒未启用'
    }
    const status = String(authStatus || '').toUpperCase()
    if (status === 'ACCEPT') return '已开启活动提醒'
    if (status === 'REJECT') return '已拒绝，可再次开启'
    if (status === 'BAN') return '已被系统设置禁止'
    if (status === 'FILTER') return '当前模板被微信过滤'
    if (status === 'SYSTEM_ERROR') return '授权异常，可稍后重试'
    return '未开启提醒'
  },

  requestActivityReminderSubscription() {
    const firstBooking = this.data.myBookings.find((item) => item.canOpenReminder)
    if (!firstBooking) {
      wx.showToast({ title: '请先预约活动', icon: 'none' })
      return
    }
    this.requestBookingReminderSubscriptionById(firstBooking.bookingId, false)
  },

  requestBookingReminderSubscription(event) {
    const bookingId = Number(event.currentTarget.dataset.id)
    this.requestBookingReminderSubscriptionById(bookingId, false)
  },

  requestBookingReminderSubscriptionById(bookingId, silent) {
    if (this.data.activityReminderLoading) {
      return
    }
    if (!bookingId) {
      wx.showToast({ title: '缺少预约ID', icon: 'none' })
      return
    }
    if (!wx.requestSubscribeMessage) {
      wx.showToast({ title: '当前微信版本不支持订阅消息', icon: 'none' })
      return
    }
    const templateId = this.data.activityReminderTemplateId || ACTIVITY_REMINDER_TEMPLATE_ID
    this.setData({
      activityReminderLoading: true,
      reminderBookingLoadingId: bookingId,
      lastError: '',
      statusText: silent ? this.data.statusText : '正在请求本次预约提醒授权'
    })
    this.syncReminderLoading(bookingId)
    wx.requestSubscribeMessage({
      tmplIds: [templateId],
      success: async (res) => {
        const authStatus = res[templateId] || 'UNKNOWN'
        const status = await this.saveBookingReminderSubscriptionStatus(bookingId, templateId, authStatus, res)
        const normalized = String(authStatus).toLowerCase()
        if (normalized === 'accept') {
          wx.showToast({ title: status && status.immediateSendStatus === 'SENT' ? '提醒已发送' : '已开启提醒', icon: 'success' })
          this.setData({ statusText: status && status.immediateSendStatus === 'SENT' ? '本次预约提醒已立即发送' : '本次预约提醒已开启' })
        } else if (normalized === 'reject') {
          wx.showToast({ title: '已拒绝提醒，可稍后再开', icon: 'none' })
          this.setData({ statusText: '本次预约提醒未开启' })
        } else {
          wx.showToast({ title: '授权状态已记录', icon: 'none' })
          this.setData({ statusText: '本次预约提醒授权状态已记录' })
        }
        await this.loadMyBookings()
      },
      fail: async (err) => {
        try {
          await this.saveBookingReminderSubscriptionStatus(bookingId, templateId, 'SYSTEM_ERROR', err)
          await this.loadMyBookings()
        } catch (saveError) {
        }
        this.setData({ lastError: err.errMsg || '订阅消息授权失败。' })
      },
      complete: () => {
        this.setData({ activityReminderLoading: false, reminderBookingLoadingId: '' })
        this.syncReminderLoading('')
      }
    })
  },

  async saveReminderSubscriptionStatus(templateId, authStatus, rawResult) {
    const payload = await this.request({
      url: '/api/user/activity-reminders/subscription',
      auth: true,
      data: {
        templateId,
        authStatus,
        source: 'miniapp-auth-test',
        rawResult: this.safeStringify(rawResult)
      }
    })
    this.applyReminderSubscriptionStatus(payload.data || {})
  },

  async saveBookingReminderSubscriptionStatus(bookingId, templateId, authStatus, rawResult) {
    const payload = await this.request({
      url: `/api/user/activity-bookings/${bookingId}/reminder-subscription`,
      auth: true,
      data: {
        templateId,
        authStatus,
        source: 'miniapp-auth-test',
        rawResult: this.safeStringify(rawResult)
      }
    })
    this.applyReminderSubscriptionStatus({
      templateId,
      authStatus,
      enabled: String(authStatus || '').toUpperCase() === 'ACCEPT',
      wechatSubscribeEnabled: true
    })
    return payload.data || {}
  },

  handleSeatCountInput(event) {
    const raw = Number(event.detail.value)
    this.setData({
      bookingSeatCount: Number.isFinite(raw) && raw > 0 ? Math.floor(raw) : 1
    })
  },

  async submitActivityBooking(event) {
    const occurrenceId = Number(event.currentTarget.dataset.id)
    const occurrence = this.data.activityOccurrences.find((item) => Number(item.occurrenceId) === occurrenceId)
    if (!occurrence) {
      this.setData({ lastError: '未找到选中的活动场次，请刷新后重试。' })
      return
    }
    if (occurrence.alreadyBooked) {
      wx.showToast({ title: '该场次已预约', icon: 'none' })
      return
    }
    if (!occurrence.bookable) {
      wx.showToast({ title: '该场次当前不可预约', icon: 'none' })
      return
    }
    if (this.data.bookingSubmitting) {
      return
    }
    const seatCount = Math.max(Number(this.data.bookingSeatCount) || 1, 1)
    this.setData({
      bookingSubmitting: true,
      latestBookingResult: null,
      lastError: '',
      statusText: '正在提交活动预约'
    })
    try {
      const payload = await this.request({
        url: '/api/user/activity-bookings',
        auth: true,
        data: {
          occurrenceId,
          seatCount,
          clientRequestId: this.buildClientRequestId('booking')
        }
      })
      const result = payload.data || {}
      this.setData({
        latestBookingResult: result,
        statusText: `预约已提交：${result.bookingStatus || 'UNKNOWN'}`
      })
      if (result.bookingId && result.bookingStatus === 'BOOKED') {
        await this.requestBookingReminderSubscriptionById(result.bookingId, true)
      }
      await this.loadPortalData()
      if (result.bookingId && result.bookingStatus === 'BOOKED') {
        await this.loadBookingCodeById(result.bookingId, true)
      }
    } catch (error) {
      this.setData({ lastError: error.message || '活动预约提交失败。' })
    } finally {
      this.setData({ bookingSubmitting: false })
    }
  },

  async loadBookingCode(event) {
    const bookingId = Number(event.currentTarget.dataset.id)
    await this.loadBookingCodeById(bookingId, false)
  },

  async loadBookingCodeById(bookingId, silent) {
    if (!bookingId) {
      this.setData({ lastError: '缺少预约 ID，无法生成预约码。' })
      return
    }
    this.setData({
      bookingCodeLoadingId: bookingId,
      lastError: '',
      statusText: silent ? this.data.statusText : '正在生成预约码'
    })
    this.syncBookingCodeLoading(bookingId)
    try {
      const payload = await this.request({
        url: `/api/user/activity-bookings/${bookingId}/booking-code`,
        method: 'GET',
        auth: true
      })
      const code = payload.data || {}
      this.setData({
        latestBookingCode: Object.assign({}, code, {
          expiresText: this.formatDateTime(code.expiresAt),
          refreshText: this.formatDateTime(code.refreshAfter)
        }),
        statusText: silent ? '预约已提交，预约码已生成' : '预约码已生成'
      })
    } catch (error) {
      this.setData({ lastError: error.message || '预约码生成失败。' })
    } finally {
      this.setData({ bookingCodeLoadingId: '' })
      this.syncBookingCodeLoading('')
    }
  },

  syncBookingCodeLoading(bookingId) {
    const targetId = Number(bookingId)
    this.setData({
      myBookings: this.data.myBookings.map((item) => Object.assign({}, item, {
        codeLoading: !!bookingId && Number(item.bookingId) === targetId
      }))
    })
  },

  syncReminderLoading(bookingId) {
    const targetId = Number(bookingId)
    this.setData({
      myBookings: this.data.myBookings.map((item) => Object.assign({}, item, {
        reminderLoading: !!bookingId && Number(item.bookingId) === targetId
      }))
    })
  },

  async refreshIdentityCode() {
    if (this.data.identityCodeLoading) {
      return
    }
    this.setData({
      identityCodeLoading: true,
      lastError: '',
      statusText: '正在生成身份码'
    })
    try {
      const payload = await this.request({
        url: '/api/user/identity-codes/current',
        method: 'GET',
        auth: true
      })
      const code = payload.data || {}
      this.setData({
        latestIdentityCode: Object.assign({}, code, {
          expiresText: this.formatDateTime(code.expiresAt),
          refreshText: this.formatDateTime(code.refreshAfter)
        }),
        statusText: '身份码已生成'
      })
    } catch (error) {
      this.setData({ lastError: error.message || '身份码生成失败。' })
    } finally {
      this.setData({ identityCodeLoading: false })
    }
  },

  copyLatestBookingCode() {
    const code = this.data.latestBookingCode || {}
    this.copyTextToClipboard(code.qrContent, '预约码')
  },

  copyLatestIdentityCode() {
    const code = this.data.latestIdentityCode || {}
    this.copyTextToClipboard(code.qrContent, '身份码')
  },

  copyTextToClipboard(text, label) {
    if (!text) {
      wx.showToast({ title: `没有可复制的${label || '内容'}`, icon: 'none' })
      return
    }
    wx.setClipboardData({
      data: text,
      success: () => {
        this.setData({
          statusText: `${label || '内容'}已复制到剪贴板`,
          lastError: ''
        })
        wx.showToast({ title: '已复制', icon: 'success' })
      },
      fail: () => {
        const title = `${label || '内容'}复制失败`
        this.setData({ lastError: `${title}，请长按下方码内容手动复制。` })
        wx.showModal({
          title,
          content: text,
          showCancel: false,
          confirmText: '我知道了'
        })
      }
    })
  },

  formatDateTime(value) {
    if (!value) {
      return '--'
    }
    return String(value).replace('T', ' ').slice(0, 16)
  },

  buildClientRequestId(prefix) {
    return `${prefix}_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 8)}`
  },

  safeStringify(value) {
    try {
      return JSON.stringify(value)
    } catch (error) {
      return String(value || '')
    }
  },

  async logout() {
    if (this.data.refreshToken) {
      try {
        await this.request({
          url: '/api/auth/logout',
          data: {
            refreshToken: this.data.refreshToken,
            deviceId: DEVICE_ID
          },
          auth: true
        })
      } catch (error) {
      }
    }
    this.clearSession()
    this.setData({
      stage: 'landing',
      flowState: '',
      registerToken: '',
      mobile: '',
      lastPhoneCode: '',
      verifyStatus: '',
      accountStatus: '',
      canReserve: false,
      canApplyCertificate: false,
      userName: '',
      lastError: '',
      activityWeekStart: '',
      activityWeekEnd: '',
      activityOccurrences: [],
      myBookings: [],
      latestBookingResult: null,
      latestBookingCode: null,
      latestIdentityCode: null,
      activityReminderEnabled: false,
      activityReminderAuthStatus: 'UNKNOWN',
      activityReminderStatusText: '未开启提醒'
    })
  },

  clearSession() {
    wx.removeStorageSync('olderadmin_access_token')
    wx.removeStorageSync('olderadmin_refresh_token')
    wx.removeStorageSync('olderadmin_user')
    this.setData({
      accessToken: '',
      refreshToken: '',
      canReserve: false,
      canApplyCertificate: false,
      activityOccurrences: [],
      myBookings: [],
      latestBookingResult: null,
      latestBookingCode: null,
      latestIdentityCode: null,
      activityReminderEnabled: false,
      activityReminderAuthStatus: 'UNKNOWN',
      activityReminderStatusText: '未开启提醒'
    })
  }
})
