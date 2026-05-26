const env = require('../config/env')
const { request } = require('../utils/request')

function elderWechatLogin(payload) {
  return request({
    url: '/api/auth/elder/wechat-login',
    method: 'POST',
    auth: false,
    data: Object.assign({ deviceId: env.DEVICE_ID }, payload || {})
  })
}

function completeProfile(payload) {
  return request({
    url: '/api/auth/elder/complete-profile',
    method: 'POST',
    auth: false,
    data: Object.assign({ deviceId: env.DEVICE_ID }, payload || {})
  })
}

function refreshToken(refreshToken) {
  return request({
    url: '/api/auth/token/refresh',
    method: 'POST',
    auth: false,
    data: {
      refreshToken,
      deviceId: env.DEVICE_ID
    }
  })
}

function logout(refreshToken) {
  return request({
    url: '/api/auth/logout',
    method: 'POST',
    data: {
      refreshToken,
      deviceId: env.DEVICE_ID
    }
  })
}

module.exports = {
  elderWechatLogin,
  completeProfile,
  refreshToken,
  logout
}
