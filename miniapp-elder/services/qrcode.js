const { request } = require('../utils/request')

function getIdentityCode() {
  return request({ url: '/api/user/identity-codes/current' })
}

function getBookingCode(bookingId) {
  return request({ url: `/api/user/activity-bookings/${bookingId}/booking-code` })
}

module.exports = {
  getIdentityCode,
  getBookingCode
}
