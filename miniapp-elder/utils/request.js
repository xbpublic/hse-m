const env = require('../config/env')
const session = require('./session')

let refreshingPromise = null

function request(options) {
  const opts = Object.assign({ method: 'GET', data: {}, auth: true, retry: true }, options || {})
  return doRequest(opts).catch((error) => {
    if (!opts.auth || !opts.retry || error.statusCode !== 401) {
      throw error
    }
    return refreshToken().then(() => doRequest(Object.assign({}, opts, { retry: false })))
  })
}

function doRequest(opts) {
  return new Promise((resolve, reject) => {
    const headers = Object.assign({
      'content-type': 'application/json',
      'X-Request-Id': opts.requestId || buildRequestId('wx')
    }, opts.header || {})
    const token = session.getAccessToken()
    if (opts.auth && token) {
      headers.Authorization = `Bearer ${token}`
    }
    wx.request({
      url: normalizeUrl(opts.url),
      method: opts.method,
      data: opts.data,
      header: headers,
      success: (res) => {
        const body = res.data || {}
        if (res.statusCode >= 200 && res.statusCode < 300 && body.success !== false) {
          resolve(body.data === undefined ? body : body.data)
          return
        }
        reject({
          statusCode: res.statusCode,
          code: body.code || '',
          message: body.message || `请求失败：${res.statusCode}`,
          requestId: body.requestId || ''
        })
      },
      fail: (err) => reject({ statusCode: 0, message: err.errMsg || '网络请求失败' })
    })
  })
}

function refreshToken() {
  if (refreshingPromise) return refreshingPromise
  const refreshTokenValue = session.getRefreshToken()
  if (!refreshTokenValue) {
    session.clearSession()
    return Promise.reject({ statusCode: 401, message: '登录已过期，请重新授权' })
  }
  refreshingPromise = doRequest({
    url: '/api/auth/token/refresh',
    method: 'POST',
    auth: false,
    data: {
      refreshToken: refreshTokenValue,
      deviceId: env.DEVICE_ID
    }
  }).then((data) => {
    session.saveTokens(data.accessToken || data.token || '', data.refreshToken || refreshTokenValue)
    return data
  }).catch((error) => {
    session.clearSession()
    throw error
  }).finally(() => {
    refreshingPromise = null
  })
  return refreshingPromise
}

function normalizeUrl(url) {
  if (/^https?:\/\//.test(url)) return url
  return `${env.BASE_URL}${url}`
}

function buildRequestId(prefix) {
  return `${prefix}_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 8)}`
}

module.exports = {
  request,
  buildRequestId
}
