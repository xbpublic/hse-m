Component({
  properties: {
    profile: Object,
    stats: Object
  },
  data: {
    avatarText: '微'
  },
  observers: {
    profile: function (profile) {
      const name = profile && profile.realName ? profile.realName : '微'
      this.setData({ avatarText: name.slice(0, 1) })
    }
  }
})
