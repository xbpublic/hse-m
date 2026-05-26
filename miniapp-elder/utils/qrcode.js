const QRCode = require('../vendor/qrcode/core/qrcode')

const QUIET = 4

function drawQr(canvasId, text, size) {
  const value = String(text || '')
  if (!value) {
    throw new Error('QR content is empty')
  }

  const edge = Math.max(120, Math.floor(size || 220))
  const symbol = QRCode.create(value, { errorCorrectionLevel: 'M' })
  const modules = symbol.modules
  const moduleCount = modules.size
  const cell = Math.max(1, Math.floor(edge / (moduleCount + QUIET * 2)))
  const realSize = cell * (moduleCount + QUIET * 2)
  const offset = Math.floor((edge - realSize) / 2)
  const ctx = wx.createCanvasContext(canvasId)

  ctx.setFillStyle('#FFFFFF')
  ctx.fillRect(0, 0, edge, edge)
  ctx.setFillStyle('#000000')

  for (let row = 0; row < moduleCount; row += 1) {
    for (let col = 0; col < moduleCount; col += 1) {
      if (modules.get(row, col)) {
        ctx.fillRect(
          offset + (col + QUIET) * cell,
          offset + (row + QUIET) * cell,
          cell,
          cell
        )
      }
    }
  }

  ctx.draw()
}

function encode(text) {
  const symbol = QRCode.create(String(text || ''), { errorCorrectionLevel: 'M' })
  const modules = symbol.modules
  const matrix = []
  for (let row = 0; row < modules.size; row += 1) {
    const line = []
    for (let col = 0; col < modules.size; col += 1) {
      line.push(!!modules.get(row, col))
    }
    matrix.push(line)
  }
  return matrix
}

module.exports = {
  drawQr,
  encode
}
