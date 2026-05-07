<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  Camera,
  Checked,
  CircleCheck,
  Clock,
  Connection,
  Delete,
  Histogram,
  Iphone,
  Monitor,
  Opportunity,
  Position,
  Refresh,
  RefreshRight,
  Select,
  SwitchButton,
  Ticket,
  User
} from '@element-plus/icons-vue'
import QRCode from 'qrcode'
import http from '../api/http'

const SCENE_CODE = 'ACTIVITY_CHECK_IN'
const CHECK_IN_WINDOW_TEXT = '开始前 60 分钟至结束后 30 分钟'

const loading = reactive({
  resolving: false,
  checkingIn: false,
  renderingQr: false,
  camera: false
})

const form = reactive({
  qrContent: '',
  deviceId: 'pc-identity-acceptance',
  deviceName: '工作人员验收台',
  gateCode: 'dance-room-gate-01',
  remark: '',
  autoResolveOnScan: true
})

const scannerInput = ref('')
const qrPreviewUrl = ref('')
const videoRef = ref(null)
const scanInputRef = ref(null)
const selectedBookingId = ref(null)
const cameraActive = ref(false)
const cameraSupported = ref(false)
const cameraPermissionDenied = ref(false)
const lastCameraPayload = ref('')

const cameraState = reactive({
  stream: null,
  detector: null,
  timer: null
})

const resolution = reactive({
  sceneCode: SCENE_CODE,
  codeType: 'IDENTITY',
  ticketNo: '',
  userId: null,
  userName: '',
  userMobileMasked: '',
  expiresAt: '',
  nextAction: '',
  canDirectCheckIn: false,
  candidateCount: 0,
  autoSelectedBookingId: null,
  candidates: []
})

const checkInResult = reactive({
  sceneCode: '',
  codeType: '',
  ticketNo: '',
  bookingId: null,
  bookingNo: '',
  bookingStatus: '',
  occurrenceId: null,
  occurrenceTitle: '',
  venueName: '',
  userId: null,
  userName: '',
  userMobileMasked: '',
  alreadyCheckedIn: false,
  canCheckIn: false,
  checkInTime: '',
  checkInMethod: '',
  operatorId: null,
  operatorName: '',
  repeated: false,
  denyCode: '',
  denyReason: ''
})

const acceptanceLogs = ref([])

const hasResolution = computed(() => !!resolution.ticketNo)
const hasCheckInResult = computed(() => !!checkInResult.bookingId || !!checkInResult.ticketNo || !!checkInResult.denyCode)
const selectedCandidate = computed(() => resolution.candidates.find((item) => item.bookingId === selectedBookingId.value) || null)
const directCandidate = computed(() => {
  if (!resolution.autoSelectedBookingId) return null
  return resolution.candidates.find((item) => item.bookingId === resolution.autoSelectedBookingId) || null
})
const canSubmitCheckIn = computed(() => {
  if (!form.qrContent.trim()) return false
  if (loading.checkingIn) return false
  if (resolution.nextAction === 'CHECK_IN') return true
  if (resolution.nextAction === 'SELECT_BOOKING') return !!selectedCandidate.value?.canCheckIn
  return false
})

function formatDateTime(value) {
  if (!value) return '-'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value
  const yyyy = date.getFullYear()
  const mm = String(date.getMonth() + 1).padStart(2, '0')
  const dd = String(date.getDate()).padStart(2, '0')
  const hh = String(date.getHours()).padStart(2, '0')
  const mi = String(date.getMinutes()).padStart(2, '0')
  const ss = String(date.getSeconds()).padStart(2, '0')
  return `${yyyy}-${mm}-${dd} ${hh}:${mi}:${ss}`
}

function formatShortDateTime(value) {
  if (!value) return '-'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value
  const mm = String(date.getMonth() + 1).padStart(2, '0')
  const dd = String(date.getDate()).padStart(2, '0')
  const hh = String(date.getHours()).padStart(2, '0')
  const mi = String(date.getMinutes()).padStart(2, '0')
  return `${mm}-${dd} ${hh}:${mi}`
}

function buildRequestId(prefix) {
  return `${prefix}-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`
}

function extractErrorMessage(error, fallback = '操作失败') {
  return error?.response?.data?.message || error?.message || fallback
}

function appendLog(type, title, detail, level = 'info') {
  acceptanceLogs.value.unshift({
    id: `${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
    type,
    title,
    detail,
    level,
    time: new Date().toLocaleTimeString('zh-CN', { hour12: false })
  })
  acceptanceLogs.value = acceptanceLogs.value.slice(0, 18)
}

function resetResolution() {
  Object.assign(resolution, {
    sceneCode: SCENE_CODE,
    codeType: 'IDENTITY',
    ticketNo: '',
    userId: null,
    userName: '',
    userMobileMasked: '',
    expiresAt: '',
    nextAction: '',
    canDirectCheckIn: false,
    candidateCount: 0,
    autoSelectedBookingId: null,
    candidates: []
  })
  selectedBookingId.value = null
}

function resetCheckInResult() {
  Object.assign(checkInResult, {
    sceneCode: '',
    codeType: '',
    ticketNo: '',
    bookingId: null,
    bookingNo: '',
    bookingStatus: '',
    occurrenceId: null,
    occurrenceTitle: '',
    venueName: '',
    userId: null,
    userName: '',
    userMobileMasked: '',
    alreadyCheckedIn: false,
    canCheckIn: false,
    checkInTime: '',
    checkInMethod: '',
    operatorId: null,
    operatorName: '',
    repeated: false,
    denyCode: '',
    denyReason: ''
  })
}

async function renderQrPreview() {
  const content = form.qrContent.trim()
  if (!content) {
    qrPreviewUrl.value = ''
    return
  }
  loading.renderingQr = true
  try {
    qrPreviewUrl.value = await QRCode.toDataURL(content, {
      errorCorrectionLevel: 'M',
      margin: 1,
      width: 280,
      color: {
        dark: '#123b33',
        light: '#ffffff'
      }
    })
  } catch (error) {
    qrPreviewUrl.value = ''
    ElMessage.error('二维码预览生成失败')
  } finally {
    loading.renderingQr = false
  }
}

async function applyScannedContent(rawValue, source) {
  const content = (rawValue || '').trim()
  if (!content) {
    ElMessage.warning('未识别到二维码内容')
    return
  }
  form.qrContent = content
  scannerInput.value = content
  await renderQrPreview()
  appendLog('scan', `收到${source}扫码结果`, content)
  if (form.autoResolveOnScan) {
    await resolveIdentityCode(source === 'camera' ? '摄像头自动解析' : '扫码枪自动解析')
  }
}

async function handleScannerEnter() {
  await applyScannedContent(scannerInput.value, '扫码枪')
}

async function resolveIdentityCode(sourceLabel = '手动解析') {
  const qrContent = form.qrContent.trim()
  if (!qrContent) {
    ElMessage.warning('请先录入或扫码获取身份码内容')
    return
  }

  loading.resolving = true
  resetCheckInResult()
  try {
    const res = await http.post('/admin/identity-codes/scan', {
      qrContent,
      sceneCode: SCENE_CODE,
      deviceId: form.deviceId || undefined,
      deviceName: form.deviceName || undefined,
      gateCode: form.gateCode || undefined,
      remark: form.remark || undefined,
      clientRequestId: buildRequestId('identity-resolve')
    })
    Object.assign(resolution, {
      ...res.data,
      candidates: Array.isArray(res.data?.candidates) ? res.data.candidates : []
    })
    selectedBookingId.value = resolution.autoSelectedBookingId || null
    appendLog(
      'resolve',
      `${sourceLabel}成功`,
      `老人 ${resolution.userName || '-'}，候选活动 ${resolution.candidateCount || 0} 个，下一步 ${actionText(resolution.nextAction)}`,
      'success'
    )
    ElMessage.success('身份码解析完成')
  } catch (error) {
    resetResolution()
    const message = extractErrorMessage(error, '身份码解析失败')
    appendLog('resolve', '身份码解析失败', message, 'danger')
    ElMessage.error(message)
  } finally {
    loading.resolving = false
  }
}

async function submitCheckIn() {
  const qrContent = form.qrContent.trim()
  if (!qrContent) {
    ElMessage.warning('请先准备身份码内容')
    return
  }

  let bookingId
  if (resolution.nextAction === 'SELECT_BOOKING') {
    if (!selectedCandidate.value) {
      ElMessage.warning('请先选择要核销的活动')
      return
    }
    if (!selectedCandidate.value.canCheckIn) {
      ElMessage.warning('当前选中的活动不可签到')
      return
    }
    bookingId = selectedCandidate.value.bookingId
  } else if (resolution.nextAction === 'CHECK_IN') {
    bookingId = resolution.autoSelectedBookingId || undefined
  }

  loading.checkingIn = true
  try {
    const res = await http.post('/admin/identity-codes/check-in', {
      qrContent,
      bookingId,
      sceneCode: SCENE_CODE,
      deviceId: form.deviceId || undefined,
      deviceName: form.deviceName || undefined,
      gateCode: form.gateCode || undefined,
      remark: form.remark || undefined,
      clientRequestId: buildRequestId('identity-checkin')
    })
    Object.assign(checkInResult, res.data)
    appendLog(
      'checkin',
      '签到核销成功',
      `${checkInResult.userName || '-'} 已进入 ${checkInResult.occurrenceTitle || '-'} / ${checkInResult.venueName || '-'}`,
      'success'
    )
    ElMessage.success('签到成功')
    await resolveIdentityCode('签到后回刷状态')
  } catch (error) {
    resetCheckInResult()
    const message = extractErrorMessage(error, '签到失败')
    appendLog('checkin', '签到核销失败', message, 'danger')
    ElMessage.error(message)
  } finally {
    loading.checkingIn = false
  }
}

function clearAll() {
  form.qrContent = ''
  scannerInput.value = ''
  qrPreviewUrl.value = ''
  resetResolution()
  resetCheckInResult()
  appendLog('clear', '已清空验收上下文', '二维码内容、解析结果与签到结果已重置')
  nextTick(() => scanInputRef.value?.focus())
}

function actionText(action) {
  return {
    CHECK_IN: '可直接签到',
    SELECT_BOOKING: '需要选择活动',
    ALREADY_CHECKED_IN: '已签到',
    NO_ELIGIBLE_BOOKING: '当前无可签到活动'
  }[action] || action || '-'
}

function actionTagType(action) {
  return {
    CHECK_IN: 'success',
    SELECT_BOOKING: 'warning',
    ALREADY_CHECKED_IN: 'info',
    NO_ELIGIBLE_BOOKING: 'danger'
  }[action] || 'info'
}

function bookingStatusType(candidate) {
  if (candidate.alreadyCheckedIn) return 'info'
  if (candidate.canCheckIn) return 'success'
  return 'danger'
}

function bookingStatusText(candidate) {
  if (candidate.alreadyCheckedIn) return '已签到'
  if (candidate.canCheckIn) return '可签到'
  return '不可签到'
}

function logTypeClass(level) {
  return {
    success: 'log-success',
    danger: 'log-danger',
    warning: 'log-warning'
  }[level] || 'log-info'
}

async function startCameraScan() {
  if (!cameraSupported.value) {
    ElMessage.warning('当前浏览器不支持摄像头二维码识别，可使用扫码枪或手动粘贴')
    return
  }
  if (cameraActive.value) return

  loading.camera = true
  try {
    const stream = await navigator.mediaDevices.getUserMedia({
      video: {
        facingMode: 'environment'
      },
      audio: false
    })
    cameraState.stream = stream
    if (videoRef.value) {
      videoRef.value.srcObject = stream
      await videoRef.value.play()
    }
    cameraActive.value = true
    cameraPermissionDenied.value = false
    appendLog('camera', '摄像头已开启', '系统将持续识别画面中的二维码')
    scheduleCameraDetect()
  } catch (error) {
    cameraPermissionDenied.value = true
    appendLog('camera', '摄像头开启失败', extractErrorMessage(error, '无法访问摄像头'), 'danger')
    ElMessage.error(extractErrorMessage(error, '摄像头开启失败'))
  } finally {
    loading.camera = false
  }
}

function stopCameraScan() {
  if (cameraState.timer) {
    clearTimeout(cameraState.timer)
    cameraState.timer = null
  }
  if (cameraState.stream) {
    cameraState.stream.getTracks().forEach((track) => track.stop())
    cameraState.stream = null
  }
  if (videoRef.value) {
    videoRef.value.pause()
    videoRef.value.srcObject = null
  }
  if (cameraActive.value) {
    appendLog('camera', '摄像头已关闭', '已停止自动识别')
  }
  cameraActive.value = false
}

function scheduleCameraDetect() {
  if (!cameraActive.value || !cameraState.detector) return
  cameraState.timer = window.setTimeout(detectFromCameraFrame, 700)
}

async function detectFromCameraFrame() {
  if (!cameraActive.value || !cameraState.detector || !videoRef.value) return
  try {
    const codes = await cameraState.detector.detect(videoRef.value)
    const rawValue = codes?.[0]?.rawValue?.trim()
    if (rawValue && rawValue !== lastCameraPayload.value) {
      lastCameraPayload.value = rawValue
      await applyScannedContent(rawValue, 'camera')
    }
  } catch (_) {
    // Ignore intermittent detect failures from the browser runtime.
  } finally {
    scheduleCameraDetect()
  }
}

onMounted(async () => {
  cameraSupported.value = typeof window !== 'undefined'
    && 'BarcodeDetector' in window
    && !!navigator.mediaDevices?.getUserMedia

  if (cameraSupported.value) {
    cameraState.detector = new window.BarcodeDetector({ formats: ['qr_code'] })
  }

  await nextTick()
  scanInputRef.value?.focus()
  appendLog('guide', '验收页已就绪', `请使用真实身份码，签到窗口口径为 ${CHECK_IN_WINDOW_TEXT}`)
})

onBeforeUnmount(() => {
  stopCameraScan()
})
</script>

<template>
  <div class="acceptance-page">
    <div class="oa-toolbar">
      <div>
        <h3 class="oa-title">身份码签到验收台</h3>
        <p class="oa-subtitle">给工作人员完整验收“身份码扫码 -> 自动判定活动 -> 选择 / 直接签到 -> 结果回显”的核心链路。</p>
      </div>
      <div class="header-actions">
        <el-tag type="success" effect="plain">签到窗口 {{ CHECK_IN_WINDOW_TEXT }}</el-tag>
        <el-button plain @click="clearAll">
          <el-icon><Delete /></el-icon>
          清空本次验收
        </el-button>
      </div>
    </div>

    <div class="oa-summary-grid">
      <div class="oa-summary-card">
        <div class="oa-summary-label">
          <el-icon><User /></el-icon>
          当前老人
        </div>
        <div class="oa-summary-value summary-name">{{ resolution.userName || '待扫码' }}</div>
        <div class="oa-summary-hint">{{ resolution.userMobileMasked || '扫描身份码后显示手机号掩码' }}</div>
      </div>
      <div class="oa-summary-card">
        <div class="oa-summary-label">
          <el-icon><Histogram /></el-icon>
          候选活动数
        </div>
        <div class="oa-summary-value">{{ resolution.candidateCount || 0 }}</div>
        <div class="oa-summary-hint">{{ hasResolution ? `下一步：${actionText(resolution.nextAction)}` : '待解析身份码' }}</div>
      </div>
      <div class="oa-summary-card">
        <div class="oa-summary-label">
          <el-icon><Ticket /></el-icon>
          身份码票号
        </div>
        <div class="oa-summary-value summary-ticket">{{ resolution.ticketNo || '待录入' }}</div>
        <div class="oa-summary-hint">{{ resolution.expiresAt ? `过期时间 ${formatShortDateTime(resolution.expiresAt)}` : '解析后展示身份码有效期' }}</div>
      </div>
      <div class="oa-summary-card">
        <div class="oa-summary-label">
          <el-icon><Checked /></el-icon>
          最终核销结果
        </div>
        <div class="oa-summary-value summary-checkin">{{ checkInResult.bookingId ? '已完成' : '未核销' }}</div>
        <div class="oa-summary-hint">{{ checkInResult.occurrenceTitle || '完成签到后展示活动名称' }}</div>
      </div>
    </div>

    <div class="workbench-grid">
      <div class="oa-panel">
        <div class="panel-head">
          <div>
            <h4>验收输入台</h4>
            <p>支持扫码枪直输、手动粘贴身份码内容，以及将内容实时渲染成真实二维码。</p>
          </div>
          <el-tag type="info" effect="plain">工作人员端</el-tag>
        </div>

        <div class="capture-box">
          <div class="capture-title">
            <el-icon><Monitor /></el-icon>
            扫码枪输入框
          </div>
          <el-input
            ref="scanInputRef"
            v-model="scannerInput"
            class="scan-input"
            placeholder="将焦点放在这里，使用扫码枪扫描老人身份码"
            clearable
            @keyup.enter="handleScannerEnter"
          >
            <template #append>
              <el-button :loading="loading.resolving" @click="handleScannerEnter">读取扫描结果</el-button>
            </template>
          </el-input>
          <div class="capture-tip">扫码枪通常会把二维码内容当成键盘输入，回车后即可自动带入。</div>
        </div>

        <el-form class="form-grid" label-position="top">
          <el-form-item label="身份码原文">
            <el-input
              v-model="form.qrContent"
              type="textarea"
              :rows="4"
              placeholder="例如 OA|IDENTITY|IDQR_..."
              @change="renderQrPreview"
            />
          </el-form-item>
          <div class="meta-grid">
            <el-form-item label="设备编号">
              <el-input v-model="form.deviceId" />
            </el-form-item>
            <el-form-item label="设备名称">
              <el-input v-model="form.deviceName" />
            </el-form-item>
            <el-form-item label="闸口 / 场地码">
              <el-input v-model="form.gateCode" />
            </el-form-item>
          </div>
          <el-form-item label="备注">
            <el-input v-model="form.remark" placeholder="可填写本次验收说明、场馆名称、异常情况" />
          </el-form-item>
        </el-form>

        <div class="tool-row">
          <el-switch v-model="form.autoResolveOnScan" active-text="扫码后自动解析" />
          <div class="tool-actions">
            <el-button plain :loading="loading.renderingQr" @click="renderQrPreview">
              <el-icon><Refresh /></el-icon>
              刷新二维码预览
            </el-button>
            <el-button type="primary" :loading="loading.resolving" @click="resolveIdentityCode()">
              <el-icon><Select /></el-icon>
              解析身份码
            </el-button>
          </div>
        </div>

        <div class="preview-shell">
          <div class="preview-card">
            <div class="preview-head">
              <span>真实二维码预览</span>
              <el-tag v-if="form.qrContent" type="success" effect="plain">可供人工验收</el-tag>
            </div>
            <div class="qr-stage">
              <img v-if="qrPreviewUrl" :src="qrPreviewUrl" alt="身份码二维码预览" />
              <div v-else class="empty-preview">
                <el-icon><Ticket /></el-icon>
                <span>录入身份码内容后，这里会生成真实二维码</span>
              </div>
            </div>
          </div>

          <div class="preview-note">
            <div class="note-item">
              <el-icon><Opportunity /></el-icon>
              <span>如果要验收“真扫码”，请让老人端先拿到最新身份码，再用扫码枪或摄像头扫入本页。</span>
            </div>
            <div class="note-item">
              <el-icon><Clock /></el-icon>
              <span>只有处于签到窗口内的活动，才会进入候选列表。</span>
            </div>
            <div class="note-item">
              <el-icon><Connection /></el-icon>
              <span>同一身份码可用于定位老人当前可签到活动，但最终签到仍由后台独立校验。</span>
            </div>
          </div>
        </div>
      </div>

      <div class="oa-panel">
        <div class="panel-head">
          <div>
            <h4>摄像头验收台</h4>
            <p>浏览器支持时可直接打开摄像头识别二维码，不支持时请继续使用扫码枪输入框。</p>
          </div>
          <el-tag :type="cameraSupported ? 'success' : 'info'" effect="plain">
            {{ cameraSupported ? '支持摄像头识别' : '当前浏览器不支持' }}
          </el-tag>
        </div>

        <div class="camera-shell">
          <video ref="videoRef" class="camera-view" autoplay playsinline muted />
          <div v-if="!cameraActive" class="camera-mask">
            <el-icon><Camera /></el-icon>
            <span>{{ cameraPermissionDenied ? '摄像头权限被拒绝，请改用扫码枪或重新授权' : '开启摄像头后自动识别二维码' }}</span>
          </div>
        </div>

        <div class="camera-actions">
          <el-button type="primary" :loading="loading.camera" :disabled="cameraActive || !cameraSupported" @click="startCameraScan">
            <el-icon><Camera /></el-icon>
            开始摄像头扫码
          </el-button>
          <el-button plain :disabled="!cameraActive" @click="stopCameraScan">
            <el-icon><SwitchButton /></el-icon>
            停止识别
          </el-button>
        </div>

        <div class="camera-status-card">
          <div>
            <span>摄像头状态</span>
            <strong>{{ cameraActive ? '识别中' : '未开启' }}</strong>
          </div>
          <div>
            <span>最近一次摄像头识别</span>
            <strong class="mono">{{ lastCameraPayload || '暂无' }}</strong>
          </div>
        </div>
      </div>
    </div>

    <div class="result-grid">
      <div class="oa-panel">
        <div class="panel-head">
          <div>
            <h4>解析结果</h4>
            <p>工作人员扫码后，系统会在这里告诉你是否能直接签到，还是需要手工选择活动。</p>
          </div>
          <el-tag :type="actionTagType(resolution.nextAction)" effect="dark">{{ actionText(resolution.nextAction) }}</el-tag>
        </div>

        <div v-if="hasResolution" class="resolution-content">
          <div class="identity-hero">
            <div class="identity-pill">
              <el-icon><User /></el-icon>
              <strong>{{ resolution.userName || '-' }}</strong>
              <span>{{ resolution.userMobileMasked || '' }}</span>
            </div>
            <div class="identity-meta">
              <span>票号 {{ resolution.ticketNo }}</span>
              <span>过期 {{ formatDateTime(resolution.expiresAt) }}</span>
            </div>
          </div>

          <div class="candidate-list">
            <label
              v-for="candidate in resolution.candidates"
              :key="candidate.bookingId"
              class="candidate-card"
              :class="{
                'candidate-active': selectedBookingId === candidate.bookingId,
                'candidate-disabled': !candidate.canCheckIn && !candidate.alreadyCheckedIn
              }"
            >
              <div class="candidate-select">
                <el-radio
                  v-model="selectedBookingId"
                  :label="candidate.bookingId"
                  :disabled="resolution.nextAction !== 'SELECT_BOOKING' || (!candidate.canCheckIn && !candidate.alreadyCheckedIn)"
                >
                  选择本活动
                </el-radio>
                <el-tag :type="bookingStatusType(candidate)">{{ bookingStatusText(candidate) }}</el-tag>
              </div>
              <div class="candidate-title">{{ candidate.occurrenceTitle }}</div>
              <div class="candidate-meta">
                <span><el-icon><Position /></el-icon>{{ candidate.venueName || '未配置场地' }}</span>
                <span><el-icon><Clock /></el-icon>{{ formatDateTime(candidate.startTime) }} - {{ formatDateTime(candidate.endTime) }}</span>
                <span><el-icon><Ticket /></el-icon>预约号 {{ candidate.bookingNo }}</span>
              </div>
              <div v-if="candidate.alreadyCheckedIn" class="candidate-foot">
                已于 {{ formatDateTime(candidate.checkInTime) }} 通过 {{ candidate.checkInMethod || '未知方式' }} 完成签到
              </div>
            </label>
          </div>

          <div v-if="!resolution.candidates.length" class="empty-state">
            <el-icon><Clock /></el-icon>
            <span>当前没有可参与签到判断的活动候选。</span>
          </div>

          <div class="result-actions">
            <el-button
              type="primary"
              :loading="loading.checkingIn"
              :disabled="!canSubmitCheckIn"
              @click="submitCheckIn"
            >
              <el-icon><CircleCheck /></el-icon>
              {{
                resolution.nextAction === 'SELECT_BOOKING'
                  ? '确认所选活动并签到'
                  : resolution.nextAction === 'CHECK_IN'
                    ? '直接签到核销'
                    : '当前不可签到'
              }}
            </el-button>
            <div class="result-hint">
              {{
                directCandidate
                  ? `系统已自动定位到 ${directCandidate.occurrenceTitle}`
                  : resolution.nextAction === 'SELECT_BOOKING'
                    ? '当前老人在签到窗口内有多场活动，请人工确认'
                    : '等待解析身份码'
              }}
            </div>
          </div>
        </div>

        <div v-else class="empty-state large-empty">
          <el-icon><RefreshRight /></el-icon>
          <span>工作人员扫码后，这里会出现当前老人可签到的活动候选。</span>
        </div>
      </div>

      <div class="oa-panel">
        <div class="panel-head">
          <div>
            <h4>签到结果</h4>
            <p>用于人工确认最终核销是否落到了正确的活动、场地与老人身上。</p>
          </div>
          <el-tag :type="checkInResult.bookingId ? 'success' : 'info'" effect="plain">
            {{ checkInResult.bookingId ? '已完成核销' : '尚未核销' }}
          </el-tag>
        </div>

        <div v-if="hasCheckInResult" class="checkin-card">
          <div class="checkin-title">{{ checkInResult.occurrenceTitle || '签到请求已返回' }}</div>
          <div class="checkin-grid">
            <div><span>老人</span><strong>{{ checkInResult.userName || '-' }}</strong></div>
            <div><span>手机号</span><strong>{{ checkInResult.userMobileMasked || '-' }}</strong></div>
            <div><span>预约号</span><strong>{{ checkInResult.bookingNo || '-' }}</strong></div>
            <div><span>场地</span><strong>{{ checkInResult.venueName || '-' }}</strong></div>
            <div><span>签到时间</span><strong>{{ formatDateTime(checkInResult.checkInTime) }}</strong></div>
            <div><span>签到方式</span><strong>{{ checkInResult.checkInMethod || '-' }}</strong></div>
            <div><span>操作员</span><strong>{{ checkInResult.operatorName || '-' }}</strong></div>
            <div><span>票号</span><strong class="mono">{{ checkInResult.ticketNo || '-' }}</strong></div>
          </div>
        </div>
        <div v-else class="empty-state large-empty">
          <el-icon><Checked /></el-icon>
          <span>确认签到后，这里会回显最终核销结果。</span>
        </div>
      </div>
    </div>

    <div class="oa-panel">
      <div class="panel-head">
        <div>
          <h4>链路日志</h4>
          <p>方便人工验收时回看整条链路：何时扫码、何时解析、返回了什么、是否成功核销。</p>
        </div>
        <el-tag type="info" effect="plain">最多保留 18 条</el-tag>
      </div>

      <div v-if="acceptanceLogs.length" class="log-list">
        <div v-for="item in acceptanceLogs" :key="item.id" class="log-item" :class="logTypeClass(item.level)">
          <div class="log-time">{{ item.time }}</div>
          <div class="log-content">
            <strong>{{ item.title }}</strong>
            <p>{{ item.detail }}</p>
          </div>
        </div>
      </div>
      <div v-else class="empty-state">
        <el-icon><Refresh /></el-icon>
        <span>日志区为空，开始验收后会自动记录。</span>
      </div>
    </div>
  </div>
</template>

<style scoped>
.acceptance-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.workbench-grid,
.result-grid {
  display: grid;
  grid-template-columns: 1.2fr .8fr;
  gap: 16px;
}

.panel-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
  margin-bottom: 16px;
}

.panel-head h4 {
  margin: 0;
  color: #133d35;
  font-size: 18px;
}

.panel-head p {
  margin: 6px 0 0;
  color: #68887d;
  font-size: 13px;
  max-width: 680px;
}

.summary-name,
.summary-ticket,
.summary-checkin {
  font-size: 24px;
}

.summary-ticket,
.mono {
  font-family: Consolas, "SFMono-Regular", "Courier New", monospace;
}

.capture-box {
  padding: 14px;
  border: 1px solid #dcebe5;
  border-radius: 14px;
  background: linear-gradient(180deg, #fbfefc 0%, #f3faf6 100%);
  margin-bottom: 16px;
}

.capture-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-weight: 600;
  color: #16483f;
  margin-bottom: 10px;
}

.scan-input :deep(.el-input-group__append .el-button) {
  border-radius: 8px;
}

.capture-tip {
  margin-top: 10px;
  font-size: 13px;
  color: #6d8c82;
}

.form-grid :deep(.el-textarea__inner),
.form-grid :deep(.el-input),
.form-grid :deep(.el-select),
.form-grid :deep(.el-input__wrapper) {
  width: 100%;
}

.meta-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}

.tool-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
  margin: 4px 0 16px;
}

.tool-actions {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
}

.preview-shell {
  display: grid;
  grid-template-columns: 320px 1fr;
  gap: 16px;
}

.preview-card {
  border: 1px solid #d8eae3;
  border-radius: 16px;
  background: #ffffff;
  padding: 14px;
}

.preview-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
  margin-bottom: 12px;
  color: #1a463d;
  font-weight: 600;
}

.qr-stage {
  min-height: 296px;
  border-radius: 14px;
  border: 1px dashed #cfe2db;
  display: flex;
  align-items: center;
  justify-content: center;
  background:
    linear-gradient(135deg, rgba(234, 249, 241, 0.85), rgba(255, 255, 255, 0.95));
}

.qr-stage img {
  width: 280px;
  height: 280px;
  object-fit: contain;
  border-radius: 12px;
  background: #ffffff;
}

.empty-preview,
.empty-state {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  color: #6d8c82;
  text-align: center;
}

.empty-preview {
  flex-direction: column;
  padding: 24px;
}

.large-empty {
  min-height: 220px;
}

.preview-note {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.note-item {
  display: flex;
  gap: 10px;
  padding: 14px;
  border: 1px solid #dcebe5;
  border-radius: 14px;
  background: #fbfefc;
  color: #315e53;
  line-height: 1.6;
}

.camera-shell {
  position: relative;
  min-height: 320px;
  border-radius: 16px;
  overflow: hidden;
  background: #0f1715;
  border: 1px solid #d5e7e0;
}

.camera-view {
  width: 100%;
  min-height: 320px;
  object-fit: cover;
  display: block;
}

.camera-mask {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  color: rgba(255, 255, 255, 0.92);
  background: linear-gradient(180deg, rgba(18, 28, 26, 0.32), rgba(18, 28, 26, 0.6));
  padding: 24px;
  text-align: center;
}

.camera-actions {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
  margin: 16px 0;
}

.camera-status-card {
  border-radius: 14px;
  border: 1px solid #dcebe5;
  background: #fbfefc;
  padding: 14px;
  display: grid;
  gap: 12px;
}

.camera-status-card div {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.camera-status-card span,
.checkin-grid span {
  color: #719085;
  font-size: 13px;
}

.camera-status-card strong,
.checkin-grid strong {
  color: #143d34;
  font-size: 15px;
}

.resolution-content {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.identity-hero {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  padding: 14px;
  border-radius: 14px;
  background: linear-gradient(135deg, #f2fbf6 0%, #f8fffc 100%);
  border: 1px solid #dbece6;
}

.identity-pill {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  border-radius: 999px;
  background: #ffffff;
  padding: 10px 14px;
  border: 1px solid #dcebe5;
  color: #173f36;
}

.identity-pill span,
.identity-meta {
  color: #6e8c82;
  font-size: 13px;
}

.identity-meta {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}

.candidate-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.candidate-card {
  display: block;
  border: 1px solid #dcebe5;
  border-radius: 14px;
  padding: 14px;
  background: #ffffff;
  transition: border-color .2s ease, box-shadow .2s ease, transform .2s ease;
}

.candidate-card:hover {
  transform: translateY(-1px);
  border-color: #b9d9ce;
  box-shadow: 0 10px 24px rgba(15, 118, 110, 0.06);
}

.candidate-active {
  border-color: #0f766e;
  box-shadow: 0 12px 24px rgba(15, 118, 110, 0.08);
}

.candidate-disabled {
  opacity: .82;
  background: #fafcfc;
}

.candidate-select {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
  margin-bottom: 10px;
}

.candidate-title {
  font-size: 18px;
  font-weight: 600;
  color: #163d35;
  margin-bottom: 8px;
}

.candidate-meta {
  display: flex;
  flex-direction: column;
  gap: 8px;
  color: #527267;
  font-size: 14px;
}

.candidate-meta span {
  display: flex;
  align-items: center;
  gap: 8px;
}

.candidate-foot {
  margin-top: 10px;
  padding-top: 10px;
  border-top: 1px dashed #dcebe5;
  color: #68887d;
  font-size: 13px;
}

.result-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.result-hint {
  color: #6e8c82;
  font-size: 13px;
}

.checkin-card {
  border: 1px solid #dcebe5;
  border-radius: 16px;
  background: linear-gradient(180deg, #ffffff 0%, #fbfefc 100%);
  padding: 16px;
}

.checkin-title {
  font-size: 20px;
  font-weight: 600;
  color: #123b33;
  margin-bottom: 14px;
}

.checkin-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px 16px;
}

.checkin-grid div {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 12px;
  border-radius: 12px;
  background: #f8fcfa;
  border: 1px solid #e5f0eb;
}

.log-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.log-item {
  display: grid;
  grid-template-columns: 96px 1fr;
  gap: 12px;
  border-radius: 14px;
  padding: 12px 14px;
  border: 1px solid #dcebe5;
  background: #ffffff;
}

.log-time {
  color: #7a998f;
  font-size: 13px;
  font-family: Consolas, "SFMono-Regular", "Courier New", monospace;
}

.log-content strong {
  display: block;
  margin-bottom: 4px;
  color: #143d34;
}

.log-content p {
  margin: 0;
  color: #5d7a70;
  line-height: 1.6;
  word-break: break-all;
}

.log-success {
  border-color: #cce7d5;
  background: #f5fcf7;
}

.log-danger {
  border-color: #f1d0d0;
  background: #fff8f8;
}

.log-warning {
  border-color: #f5e0ba;
  background: #fffaf2;
}

.log-info {
  border-color: #dcebe5;
  background: #ffffff;
}

@media (max-width: 1320px) {
  .workbench-grid,
  .result-grid,
  .preview-shell {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 900px) {
  .meta-grid,
  .checkin-grid {
    grid-template-columns: 1fr;
  }

  .candidate-select,
  .result-actions,
  .panel-head,
  .header-actions {
    flex-direction: column;
    align-items: stretch;
  }

  .log-item {
    grid-template-columns: 1fr;
  }
}
</style>
