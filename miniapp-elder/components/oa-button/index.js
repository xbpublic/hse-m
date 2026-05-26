Component({
  properties: {
    text: String,
    variant: { type: String, value: 'secondary' },
    size: { type: String, value: 'medium' },
    loading: Boolean,
    disabled: Boolean,
    openType: String
  },
  methods: {
    handleTap(event) {
      if (this.data.disabled || this.data.loading) return
      this.triggerEvent('tap', event.detail)
    },
    handleGetPhoneNumber(event) {
      this.triggerEvent('getphonenumber', event.detail)
    }
  }
})
