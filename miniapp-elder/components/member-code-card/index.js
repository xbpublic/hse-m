const qrcode = require('../../utils/qrcode')

Component({
  properties: {
    profile: Object,
    code: Object,
    loading: Boolean
  },
  data: {
    avatarText: '\u5fae',
    defaultName: '\u5fae\u4fe1\u7528\u6237',
    approvedText: '\u6709\u6548\u4f1a\u5458',
    pendingText: '\u5f85\u8ba4\u8bc1\u4f1a\u5458',
    mobileLabel: '\u624b\u673a\u53f7\uff1a',
    identityLabel: '\u8eab\u4efd\uff1a',
    expiresLabel: '\u6709\u6548\u81f3\uff1a',
    loadingText: '\u5237\u65b0\u4e2d',
    refreshText: '\u5237\u65b0\u8eab\u4efd\u7801',
    codeText: '\u8eab\u4efd\u7801'
  },
  observers: {
    profile(profile) {
      const name = profile && profile.realName ? profile.realName : '\u5fae\u4fe1\u7528\u6237'
      this.setData({ avatarText: name.slice(0, 1) })
    },
    'code.qrContent'(value) {
      if (value) {
        setTimeout(() => qrcode.drawQr('memberQr', value, 220), 60)
      }
    }
  },
  methods: {
    refresh() {
      this.triggerEvent('refresh')
    }
  }
})
