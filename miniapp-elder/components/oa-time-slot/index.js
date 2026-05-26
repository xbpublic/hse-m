Component({
  properties: {
    time: String,
    text: String,
    state: { type: String, value: 'available' },
    value: null
  },
  methods: {
    handleTap() {
      if (this.data.state === 'full' || this.data.state === 'closed') return
      this.triggerEvent('change', { value: this.data.value })
    }
  }
})
