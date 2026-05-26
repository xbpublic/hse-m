Component({
  properties: {
    primaryText: String,
    secondaryText: String,
    loading: Boolean,
    disabled: Boolean
  },
  methods: {
    primary() {
      this.triggerEvent('primary')
    },
    secondary() {
      this.triggerEvent('secondary')
    }
  }
})
