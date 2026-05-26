const env = require('../config/env')
const { request } = require('../utils/request')

function getSubscriptionStatus() {
  return request({ url: '/api/user/activity-reminders/subscription' })
}

function recordSubscription(authStatus, rawResult) {
  return request({
    url: '/api/user/activity-reminders/subscription',
    method: 'POST',
    data: {
      templateId: env.ACTIVITY_REMINDER_TEMPLATE_ID,
      authStatus,
      source: 'miniapp-elder',
      rawResult: safeStringify(rawResult)
    }
  })
}

function recordBookingReminderSubscription(bookingId, authStatus, rawResult) {
  return request({
    url: `/api/user/activity-bookings/${bookingId}/reminder-subscription`,
    method: 'POST',
    data: {
      templateId: env.ACTIVITY_REMINDER_TEMPLATE_ID,
      authStatus,
      source: 'miniapp-elder',
      rawResult: safeStringify(rawResult)
    }
  })
}

function safeStringify(value) {
  try {
    return JSON.stringify(value || {})
  } catch (error) {
    return String(value || '')
  }
}

module.exports = {
  getSubscriptionStatus,
  recordSubscription,
  recordBookingReminderSubscription
}
