Component({
  properties: {
    dates: Array,
    selectedDate: String,
    slots: Array,
    selectedOccurrenceId: null
  },
  methods: {
    changeDate(event) {
      this.triggerEvent('datechange', event.detail)
    },
    changeSlot(event) {
      this.triggerEvent('slotchange', event.detail)
    }
  }
})
