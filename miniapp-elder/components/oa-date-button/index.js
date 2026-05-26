Component({
  properties: {
    label: String,
    subLabel: String,
    selected: Boolean,
    disabled: Boolean,
    value: String
  },
  methods: {
    handleTap() {
      if (this.data.disabled) return
      this.triggerEvent('change', { value: this.data.value })
    }
  }
})
