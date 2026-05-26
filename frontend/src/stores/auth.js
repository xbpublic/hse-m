import { defineStore } from 'pinia'
import http, { clearAuthStorage } from '../api/http'

const USER_KEY = 'authUser'
const DEVICE_KEY = 'oaDeviceId'

const readJson = (key) => {
  const raw = localStorage.getItem(key)
  if (!raw) return null
  try {
    return JSON.parse(raw)
  } catch (_) {
    localStorage.removeItem(key)
    return null
  }
}

const createTraceId = () => {
  if (globalThis.crypto?.randomUUID) return globalThis.crypto.randomUUID()
  return `trace-${Date.now()}-${Math.random().toString(16).slice(2)}`
}

const getDeviceId = () => {
  let id = localStorage.getItem(DEVICE_KEY)
  if (!id) {
    id = `pc-${createTraceId()}`
    localStorage.setItem(DEVICE_KEY, id)
  }
  return id
}

export const useAuthStore = defineStore('auth', {
  state: () => ({
    token: localStorage.getItem('token') || '',
    refreshToken: localStorage.getItem('refreshToken') || '',
    accessExpiresIn: Number(localStorage.getItem('accessExpiresIn') || 0),
    refreshExpiresIn: Number(localStorage.getItem('refreshExpiresIn') || 0),
    user: readJson(USER_KEY)
  }),
  getters: {
    isLogin: (state) => !!state.token,
    roleCode: (state) => state.user?.roleCode || '',
    displayName: (state) => state.user?.realName || state.user?.displayName || state.user?.username || '管理员',
    canManageUsers: (state) => state.user?.roleCode === 'ADMIN',
    canAudit: (state) => ['ADMIN', 'AUDITOR'].includes(state.user?.roleCode),
    canOperate: (state) => ['ADMIN', 'OPERATOR'].includes(state.user?.roleCode)
  },
  actions: {
    deviceId() {
      return getDeviceId()
    },
    persistSession(data) {
      const accessToken = data?.token || data?.accessToken
      if (!accessToken) throw new Error('登录响应缺少访问令牌')
      this.token = accessToken
      this.refreshToken = data.refreshToken || ''
      this.accessExpiresIn = Number(data.accessExpiresIn || 0)
      this.refreshExpiresIn = Number(data.refreshExpiresIn || 0)
      this.user = data.user || null
      localStorage.setItem('token', this.token)
      localStorage.setItem('refreshToken', this.refreshToken)
      localStorage.setItem('accessExpiresIn', String(this.accessExpiresIn))
      localStorage.setItem('refreshExpiresIn', String(this.refreshExpiresIn))
      if (this.user) localStorage.setItem(USER_KEY, JSON.stringify(this.user))
    },
    async precheck(identity) {
      const res = await http.post('/auth/precheck', {
        loginType: 'PASSWORD',
        identity
      })
      return res.data || {}
    },
    async fetchCaptcha(identity) {
      const res = await http.post('/auth/captcha', {
        identity,
        deviceId: this.deviceId()
      })
      return res.data || {}
    },
    async login(form) {
      const identity = form.identity || form.username
      const payload = {
        identity,
        password: form.password,
        deviceId: this.deviceId(),
        traceId: createTraceId()
      }
      if (form.captchaId && form.captchaCode) {
        payload.captchaId = form.captchaId
        payload.captchaCode = form.captchaCode
      }
      const res = await http.post('/auth/password/login', payload)
      this.persistSession(res.data)
      return res.data
    },
    async fetchMe() {
      if (!this.token) return
      const res = await http.get('/auth/me')
      this.user = res.data
      if (this.user) localStorage.setItem(USER_KEY, JSON.stringify(this.user))
    },
    async fetchProfile() {
      if (!this.token) return null
      const res = await http.get('/auth/profile')
      return res.data
    },
    async updateProfile(payload) {
      const res = await http.put('/auth/profile', payload)
      await this.fetchMe()
      return res.data
    },
    async changePassword(payload) {
      return http.put('/auth/password', payload)
    },
    async logout() {
      const refreshToken = this.refreshToken
      try {
        if (refreshToken) {
          await http.post('/auth/logout', { refreshToken })
        }
      } finally {
        this.token = ''
        this.refreshToken = ''
        this.accessExpiresIn = 0
        this.refreshExpiresIn = 0
        this.user = null
        clearAuthStorage()
      }
    },
    clearLocal() {
      this.token = ''
      this.refreshToken = ''
      this.accessExpiresIn = 0
      this.refreshExpiresIn = 0
      this.user = null
      clearAuthStorage()
    }
  }
})
