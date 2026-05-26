Component({
  properties: {
    title: String,
    desc: String,
    icon: String,
    badge: String
  },
  methods: {
    tap() {
      this.triggerEvent('tap')
    }
  }
})
