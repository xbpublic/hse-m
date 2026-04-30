import { defineStore } from 'pinia'
import http from '../api/http'

export const useAuthStore = defineStore('auth', {
  state: () => ({
    token: localStorage.getItem('token') || '',
    user: null
  }),
  getters: {
    isLogin: (state) => !!state.token,
    roleCode: (state) => state.user?.roleCode || '',
    canManageUsers: (state) => state.user?.roleCode === 'ADMIN',
    canAudit: (state) => ['ADMIN', 'AUDITOR'].includes(state.user?.roleCode),
    canOperate: (state) => ['ADMIN', 'OPERATOR'].includes(state.user?.roleCode)
  },
  actions: {
    async login(form) {
      const res = await http.post('/auth/login', form)
      this.token = res.data.token
      this.user = res.data.user
      localStorage.setItem('token', this.token)
    },
    async fetchMe() {
      if (!this.token) return
      const res = await http.get('/auth/me')
      this.user = res.data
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
    logout() {
      this.token = ''
      this.user = null
      localStorage.removeItem('token')
    }
  }
})
