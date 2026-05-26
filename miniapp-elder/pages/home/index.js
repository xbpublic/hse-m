const session = require('../../utils/session')
const portal = require('../../services/portal')
const activity = require('../../services/activity')
const qrcodeService = require('../../services/qrcode')
const notification = require('../../services/notification')
const format = require('../../utils/format')
const qrcode = require('../../utils/qrcode')

const AVATAR_URL = '/assets/figma/home/member-avatar.png'
const PINGPONG_ICON = '/assets/figma/home/icon-pingpong.svg'
const PALETTE_ICON = '/assets/figma/home/icon-palette.svg'
const QR_CANVAS_RPX = 420

function firstValue() {
  for (let i = 0; i < arguments.length; i += 1) {
    const value = arguments[i]
    if (value !== undefined && value !== null && value !== '') return value
  }
  return ''
}

function compactId(value) {
  const text = String(value || '').replace(/[^0-9A-Za-z]/g, '')
  if (text.length >= 8) return `${text.slice(-8, -4)}-${text.slice(-4)}`
  if (text.length > 4) return `${text.slice(0, text.length - 4)}-${text.slice(-4)}`
  return text || '4882-9910'
}

function memberStatus(profile, accessContext) {
  const verifyStatus = firstValue(accessContext.verifyStatus, profile.verifyStatus)
  const accountStatus = firstValue(accessContext.accountStatus, profile.accountStatus)
  if (verifyStatus === 'APPROVED' && accountStatus === 'ENABLED') return '\u6709\u6548\u4f1a\u5458'
  if (verifyStatus === 'PENDING') return '\u5ba1\u6838\u4e2d'
  if (verifyStatus === 'REJECTED') return '\u9700\u8865\u5145'
  if (accountStatus === 'DISABLED') return '\u5df2\u505c\u7528'
  return '\u4f1a\u5458'
}

function identityExpiresText(code) {
  const expiresAt = code && code.expiresAt
  if (!expiresAt) return '\u6709\u6548\u671f\u81f3\uff1a2026\u5e7412\u6708'
  const text = String(expiresAt)
  const year = text.slice(0, 4)
  const month = String(Number(text.slice(5, 7)) || '').padStart(2, '0')
  return year && month ? `\u6709\u6548\u671f\u81f3\uff1a${year}\u5e74${month}\u6708` : `\u6709\u6548\u671f\u81f3\uff1a${format.formatDate(expiresAt)}`
}

function bookingBadgeVariant(status) {
  if (status === 'BOOKED' || status === 'CHECKED_IN') return 'blue'
  if (status === 'WAITING') return 'orange'
  if (status === 'COMPLETED') return 'green'
  return 'gray'
}

function bookingIcon(item, index) {
  const title = String(item.occurrenceTitle || '')
  const category = String(item.category || item.occurrenceCategory || '').toUpperCase()
  if (category === 'COURSE' || title.indexOf('\u7ed8') >= 0 || title.indexOf('\u7f8e\u672f') >= 0) return PALETTE_ICON
  return index % 2 === 1 ? PALETTE_ICON : PINGPONG_ICON
}

function normalizeBooking(item, index) {
  const title = firstValue(item.occurrenceTitle, item.title, '\u6d3b\u52a8')
  const venue = firstValue(item.venueName, item.locationName, item.location, '\u6d3b\u52a8\u4e2d\u5fc3')
  const start = item.occurrenceStartTime || item.startTime
  const end = item.occurrenceEndTime || item.endTime
  return {
    bookingId: item.bookingId || item.id || item.occurrenceId || index,
    title,
    icon: bookingIcon(item, index),
    venueText: venue,
    dateText: format.formatHomeDate(start),
    timeText: format.formatTimeOnlyRange(start, end),
    statusText: format.bookingStatusText(item.bookingStatus || item.status),
    badgeVariant: bookingBadgeVariant(item.bookingStatus || item.status)
  }
}

function buildNotice(bookings, unreadCount, canReserve) {
  if (bookings && bookings.length) {
    return {
      noticeTitle: '\u6e29\u99a8\u63d0\u793a',
      noticeText: `\u60a8\u7684${bookings[0].title}\u6d3b\u52a8\u5c06\u57282\u5c0f\u65f6\u540e\u5f00\u59cb\u3002`
    }
  }
  if (unreadCount > 0) {
    return {
      noticeTitle: '\u6e29\u99a8\u63d0\u793a',
      noticeText: `\u60a8\u6709 ${unreadCount} \u6761\u672a\u8bfb\u6d88\u606f\uff0c\u8bf7\u53ca\u65f6\u67e5\u770b\u3002`
    }
  }
  return {
    noticeTitle: canReserve ? '\u6e29\u99a8\u63d0\u793a' : '\u72b6\u6001\u63d0\u793a',
    noticeText: canReserve ? '\u4eca\u65e5\u53ef\u9884\u7ea6\u8d44\u6e90\u5df2\u66f4\u65b0\u3002' : '\u8d26\u53f7\u72b6\u6001\u5f85\u786e\u8ba4\uff0c\u6682\u4e0d\u53ef\u76f4\u63a5\u9884\u7ea6\u3002'
  }
}

Page({
  data: {
    profile: {},
    accessContext: {},
    identityCode: {},
    bookings: [],
    unreadCount: 0,
    loading: false,
    loadingCode: false,
    identityCodeError: '',
    showCodeSheet: false,
    canReserve: true,
    safeTopRpx: 72,
    capsuleAvoidRightRpx: 214,
    qrCanvasSizeRpx: QR_CANVAS_RPX,
    qrCanvasSizePx: 220,
    texts: {
      brand: '\u6986\u4f60\u540c\u884c',
      loading: '\u52a0\u8f7d\u4e2d',
      retry: '\u91cd\u8bd5',
      identityCode: '\u8eab\u4efd\u7801',
      tapToShow: '\u70b9\u51fb\u67e5\u770b',
      recentBookings: '\u6700\u8fd1\u9884\u7ea6',
      viewAll: '\u67e5\u770b\u5168\u90e8',
      noBookings: '\u6682\u65e0\u8fd1\u671f\u9884\u7ea6',
      reserveHint: '\u53ef\u67e5\u770b\u4eca\u65e5\u5f00\u653e\u8d44\u6e90\u5e76\u9884\u7ea6\u3002',
      scan: '\u626b\u4e00\u626b',
      reserve: '\u9884\u7ea6',
      profile: '\u6211\u7684',
      staffHint: '\u8bf7\u51fa\u793a\u7ed9\u5de5\u4f5c\u4eba\u5458\u6838\u9a8c',
      refreshCode: '\u5237\u65b0\u8eab\u4efd\u7801',
      done: '\u5b8c\u6210',
      close: '\u00d7',
      scanTip: '\u666e\u901a\u76f8\u673a\u53ef\u8bc6\u522b\uff1b\u4e1a\u52a1\u6838\u9a8c\u8bf7\u4f7f\u7528\u5de5\u4f5c\u4eba\u5458\u7aef\u626b\u7801\u3002'
    },
    avatarUrl: AVATAR_URL,
    avatarText: '\u4f1a',
    displayName: '\u5f20\u4e09\u4e30',
    memberStatusText: '\u6709\u6548\u4f1a\u5458',
    memberIdText: 'ID: 4882-9910',
    identityExpiresText: '\u6709\u6548\u671f\u81f3\uff1a2026\u5e7412\u6708',
    noticeTitle: '\u6e29\u99a8\u63d0\u793a',
    noticeText: '\u60a8\u7684\u4e52\u4e53\u7403\u6d3b\u52a8\u5c06\u57282\u5c0f\u65f6\u540e\u5f00\u59cb\u3002'
  },

  onLoad() {
    this.setupLayout()
  },

  onShow() {
    this.setupLayout()
    if (wx.hideTabBar) wx.hideTabBar({ animation: false, fail() {} })
    this.load()
  },

  onHide() {
    if (wx.showTabBar) wx.showTabBar({ animation: false, fail() {} })
  },

  async load() {
    if (!session.getAccessToken()) {
      wx.reLaunch({ url: '/pages/entry/index' })
      return
    }

    this.setData({ loading: true })
    try {
      const [profile, accessContext, bookingsPage, unread] = await Promise.all([
        portal.getProfile(),
        portal.getAccessContext(),
        activity.listBookings({ page: 1, pageSize: 3 }),
        notification.getUnreadCount()
      ])
      session.updateUser(profile)

      const records = bookingsPage.records || bookingsPage.list || []
      const bookings = records.slice(0, 3).map(normalizeBooking)
      const unreadCount = Number(unread.unreadCount || unread.count || 0)
      const canReserve = accessContext.canReserve !== false
      const displayName = firstValue(profile.realName, profile.displayName, profile.nickname, '\u5fae\u4fe1\u7528\u6237')
      const avatarText = displayName ? displayName.slice(0, 1) : '\u4f1a'
      const memberId = compactId(profile.memberNo || profile.id || profile.userId)
      const notice = buildNotice(bookings, unreadCount, canReserve)

      this.setData(Object.assign({
        profile,
        accessContext,
        bookings,
        unreadCount,
        canReserve,
        avatarText,
        displayName,
        memberStatusText: memberStatus(profile, accessContext),
        memberIdText: `ID: ${memberId}`
      }, notice))

      this.refreshIdentityCode()
    } catch (error) {
      const message = error.message || '\u9996\u9875\u6570\u636e\u52a0\u8f7d\u5931\u8d25'
      wx.showToast({ title: message, icon: 'none' })
      if (/401|\u767b\u5f55|token/i.test(message)) {
        session.clearSession()
        wx.reLaunch({ url: '/pages/entry/index' })
      }
    } finally {
      this.setData({ loading: false })
    }
  },

  async refreshIdentityCode() {
    if (!session.getAccessToken()) return
    this.setData({ loadingCode: true, identityCodeError: '' })
    try {
      const code = await qrcodeService.getIdentityCode()
      this.setData({
        identityCode: code,
        identityExpiresText: identityExpiresText(code),
        memberIdText: `ID: ${compactId(code.ticketNo || code.sceneCode || this.data.profile.id)}`
      })
      if (this.data.showCodeSheet && code.qrContent) this.drawIdentityQr(code.qrContent)
    } catch (error) {
      this.setData({ identityCodeError: error.message || '\u8eab\u4efd\u7801\u52a0\u8f7d\u5931\u8d25' })
      wx.showToast({ title: error.message || '\u8eab\u4efd\u7801\u52a0\u8f7d\u5931\u8d25', icon: 'none' })
    } finally {
      this.setData({ loadingCode: false })
    }
  },

  goCenter() {
    wx.navigateTo({ url: '/pages/center/index' })
  },

  openCodeSheet() {
    this.setData({ showCodeSheet: true })
    if (this.data.identityCode.qrContent) {
      this.drawIdentityQr(this.data.identityCode.qrContent)
      return
    }
    this.refreshIdentityCode()
  },

  closeCodeSheet() {
    this.setData({ showCodeSheet: false })
  },

  noop() {},

  drawIdentityQr(value) {
    setTimeout(() => {
      try {
        qrcode.drawQr('identityQr', value, this.data.qrCanvasSizePx)
      } catch (error) {
        this.setData({ identityCodeError: error.message || '\u8eab\u4efd\u7801\u751f\u6210\u5931\u8d25' })
        wx.showToast({ title: error.message || '\u8eab\u4efd\u7801\u751f\u6210\u5931\u8d25', icon: 'none' })
      }
    }, 120)
  },

  setupLayout() {
    try {
      const system = wx.getSystemInfoSync()
      const capsule = wx.getMenuButtonBoundingClientRect ? wx.getMenuButtonBoundingClientRect() : null
      const width = system.windowWidth || 375
      const rpx = (value) => Math.round((Number(value) || 0) * 750 / width)
      const statusTop = rpx(system.statusBarHeight || 24)
      const capsuleRight = capsule && capsule.left ? rpx(width - capsule.left) + 16 : 214
      const safeTop = capsule && capsule.top
        ? Math.max(statusTop + 28, rpx(capsule.top) + 24)
        : statusTop + 36
      this.setData({
        safeTopRpx: safeTop,
        capsuleAvoidRightRpx: capsuleRight,
        qrCanvasSizePx: Math.max(180, Math.round(QR_CANVAS_RPX * width / 750))
      })
    } catch (error) {
      this.setData({
        safeTopRpx: 72,
        capsuleAvoidRightRpx: 214,
        qrCanvasSizePx: 220
      })
    }
  },

  goReserve() {
    if (!this.data.canReserve) {
      wx.showToast({ title: '\u5f53\u524d\u8d26\u53f7\u6682\u4e0d\u53ef\u9884\u7ea6', icon: 'none' })
      return
    }
    wx.switchTab({ url: '/pages/reserve/index' })
  },

  goBookings() {
    wx.navigateTo({ url: '/pages/profile/reservations' })
  },

  goMessages() {
    wx.navigateTo({ url: '/pages/profile/messages' })
  },

  goScan() {
    wx.switchTab({ url: '/pages/scan/index' })
  },

  goProfile() {
    wx.switchTab({ url: '/pages/profile/index' })
  },

  goDetail(event) {
    const id = event.currentTarget.dataset.id
    if (!id) return
    wx.navigateTo({ url: `/pages/reserve/detail?bookingId=${id}` })
  }
})
