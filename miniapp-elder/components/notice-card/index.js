Component({
  properties: {
    title: String,
    content: String,
    type: { type: String, value: 'notice' },
    read: Boolean
  },
  methods: {
    tap() {
      this.triggerEvent('tap')
    }
  }
})
