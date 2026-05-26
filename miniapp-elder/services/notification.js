const { request } = require('../utils/request')
const { toQuery } = require('./activity')

function listNotifications(params) {
  return request({ url: `/api/user/notifications${toQuery(params)}` })
}

function getUnreadCount() {
  return request({ url: '/api/user/notifications/unread-count' })
}

function markRead(id) {
  return request({ url: `/api/user/notifications/${id}/read`, method: 'POST' })
}

function markAllRead() {
  return request({ url: '/api/user/notifications/read-all', method: 'POST' })
}

function archiveNotification(id) {
  return request({ url: `/api/user/notifications/${id}/archive`, method: 'POST' })
}

module.exports = {
  listNotifications,
  getUnreadCount,
  markRead,
  markAllRead,
  archiveNotification
}
