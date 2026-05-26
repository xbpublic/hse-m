const { request } = require('../utils/request')
const { buildRequestId } = require('../utils/request')

function toQuery(params) {
  const pairs = Object.keys(params || {})
    .filter((key) => params[key] !== undefined && params[key] !== null && params[key] !== '')
    .map((key) => `${encodeURIComponent(key)}=${encodeURIComponent(params[key])}`)
  return pairs.length ? `?${pairs.join('&')}` : ''
}

function listOccurrences(params) {
  return request({ url: `/api/user/activity-occurrences${toQuery(params)}` })
}

function listPublicOccurrences(params) {
  return request({ url: `/api/public/miniapp/activity-occurrences${toQuery(params)}`, auth: false })
}

function listWeekOccurrences(params) {
  return request({ url: `/api/user/activity-occurrences/week${toQuery(params)}` })
}

function getOccurrenceDetail(id) {
  return request({ url: `/api/user/activity-occurrences/${id}` })
}

function createBooking(data) {
  return request({
    url: '/api/user/activity-bookings',
    method: 'POST',
    data: Object.assign({ seatCount: 1, clientRequestId: buildRequestId('booking') }, data || {})
  })
}

function cancelBooking(bookingId, reason) {
  return request({
    url: `/api/user/activity-bookings/${bookingId}/cancel`,
    method: 'PATCH',
    data: {
      reason: reason || '用户取消预约',
      clientRequestId: buildRequestId('cancel')
    }
  })
}

function listBookings(params) {
  return request({ url: `/api/user/activity-bookings${toQuery(params)}` })
}

function getBookingDetail(bookingId) {
  return request({ url: `/api/user/activity-bookings/${bookingId}` })
}

module.exports = {
  toQuery,
  listOccurrences,
  listPublicOccurrences,
  listWeekOccurrences,
  getOccurrenceDetail,
  createBooking,
  cancelBooking,
  listBookings,
  getBookingDetail
}
