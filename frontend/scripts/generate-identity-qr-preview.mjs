import fs from 'node:fs/promises'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import QRCode from 'qrcode'

const scriptDir = path.dirname(fileURLToPath(import.meta.url))
const distDir = path.resolve(scriptDir, '../dist')
const pngPath = path.join(distDir, 'manual-identity-qr-sample.png')
const htmlPath = path.join(distDir, 'manual-identity-qr-preview.html')
const metaPath = path.join(distDir, 'manual-identity-qr-sample.json')

const qrContent = 'OA|IDENTITY|IDQR_MANUAL_ACCEPTANCE_SAMPLE_20260506'
const dataUrl = await QRCode.toDataURL(qrContent, {
  errorCorrectionLevel: 'M',
  margin: 1,
  width: 320,
  color: {
    dark: '#064e3b',
    light: '#ffffff'
  }
})

const base64 = dataUrl.replace(/^data:image\/png;base64,/, '')
await fs.mkdir(distDir, { recursive: true })
await fs.writeFile(pngPath, Buffer.from(base64, 'base64'))
await fs.writeFile(metaPath, JSON.stringify({
  kind: 'manual-preview-sample',
  codeType: 'IDENTITY',
  qrContent,
  note: 'This is a static preview sample for manual QR scanning checks. It is not a live backend ticket.'
}, null, 2))

const html = `<!doctype html>
<html lang="zh-CN">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>身份码人工验收预览</title>
  <style>
    body {
      margin: 0;
      font-family: Arial, sans-serif;
      background: #f5fbf8;
      color: #064e3b;
    }
    .wrap {
      max-width: 880px;
      margin: 32px auto;
      padding: 0 20px;
    }
    .panel {
      background: #fff;
      border: 1px solid #dceee7;
      border-radius: 18px;
      padding: 24px;
      box-shadow: 0 10px 28px rgba(15, 118, 110, 0.08);
    }
    h1 {
      margin: 0 0 10px;
      font-size: 28px;
    }
    p {
      margin: 0;
      color: #4f7d72;
      line-height: 1.65;
    }
    .grid {
      display: grid;
      grid-template-columns: 360px 1fr;
      gap: 20px;
      margin-top: 22px;
      align-items: start;
    }
    .qr-box {
      border: 1px solid #dceee7;
      border-radius: 16px;
      background: #f8fcfa;
      padding: 16px;
      text-align: center;
    }
    img {
      width: 320px;
      height: 320px;
      display: block;
      margin: 0 auto;
      background: #fff;
      border-radius: 12px;
    }
    .meta {
      display: grid;
      gap: 12px;
    }
    .meta-item {
      border: 1px solid #dceee7;
      border-radius: 14px;
      padding: 14px;
      background: #f8fcfa;
    }
    .meta-item span {
      display: block;
      color: #6a8b81;
      font-size: 12px;
      margin-bottom: 6px;
    }
    .meta-item strong {
      display: block;
      word-break: break-all;
      font-size: 14px;
      line-height: 1.55;
    }
    .tip {
      margin-top: 20px;
      border-radius: 14px;
      background: #fff7e8;
      border: 1px solid #f1ddb3;
      color: #9a6700;
      padding: 14px 16px;
      line-height: 1.6;
    }
    @media (max-width: 760px) {
      .grid {
        grid-template-columns: 1fr;
      }
      img {
        width: min(320px, 100%);
        height: auto;
      }
    }
  </style>
</head>
<body>
  <div class="wrap">
    <div class="panel">
      <h1>身份码人工验收预览</h1>
      <p>这是一个真实可扫描的二维码预览件，用来人工确认身份码的视觉呈现、扫码可读性和内容格式。</p>
      <div class="grid">
        <div class="qr-box">
          <img src="./manual-identity-qr-sample.png" alt="身份码人工验收样例二维码">
        </div>
        <div class="meta">
          <div class="meta-item">
            <span>二维码类型</span>
            <strong>IDENTITY</strong>
          </div>
          <div class="meta-item">
            <span>二维码内容</span>
            <strong>${qrContent}</strong>
          </div>
          <div class="meta-item">
            <span>用途</span>
            <strong>用于人工确认扫码枪、手机扫码器、微信扫一扫是否能稳定识别身份码结构。</strong>
          </div>
        </div>
      </div>
      <div class="tip">
        说明：这是静态样例码，用于人工验收二维码本身，不代表当前系统中的一张实时有效票据。真正的动态身份码已经接入个人中心页面，老干部账号登录后会按实时票号生成。
      </div>
    </div>
  </div>
</body>
</html>`

await fs.writeFile(htmlPath, html, 'utf8')

console.log(JSON.stringify({
  pngPath,
  htmlPath,
  metaPath,
  qrContent
}, null, 2))
