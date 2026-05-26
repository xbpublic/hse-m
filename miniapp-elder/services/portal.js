const { request } = require('../utils/request')

function getProfile() {
  return request({ url: '/api/user/profile' })
}

function updateProfile(data) {
  return request({ url: '/api/user/profile', method: 'PUT', data })
}

function resubmitReview(remark) {
  return request({ url: '/api/user/profile/resubmit-review', method: 'POST', data: { remark } })
}

function getAccessContext() {
  return request({ url: '/api/user/access-context' })
}

function getBanners() {
  return request({ url: '/api/user/banners' })
}

function getCenterInfo() {
  return request({ url: '/api/public/miniapp/center-info', auth: false })
}

module.exports = {
  getProfile,
  updateProfile,
  resubmitReview,
  getAccessContext,
  getBanners,
  getCenterInfo
}
