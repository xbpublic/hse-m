Component({
  properties: {
    item: Object,
    active: Boolean
  },
  methods: {
    select() {
      this.triggerEvent('select', { item: this.data.item })
    }
  }
})
