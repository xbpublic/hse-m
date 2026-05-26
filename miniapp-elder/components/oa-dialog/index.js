Component({
  properties: {
    visible: Boolean,
    title: String,
    content: String,
    confirmText: { type: String, value: '确定' },
    cancelText: { type: String, value: '取消' },
    variant: { type: String, value: 'confirm' }
  },
  methods: {
    cancel() {
      this.triggerEvent('cancel')
    },
    confirm() {
      this.triggerEvent('confirm')
    }
  }
})
