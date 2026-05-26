<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '../stores/auth'
import orbitAsset from '../assets/figma-login/orbit.svg'
import starAsset from '../assets/figma-login/star.svg'
import eyeAsset from '../assets/figma-login/eye.svg'

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()

const loading = ref(false)
const prechecking = ref(false)
const captchaLoading = ref(false)
const needCaptcha = ref(false)
const locked = ref(false)
const lockUntil = ref('')
const captcha = ref(null)
const showPassword = ref(false)
const viewportScale = ref(1)

const form = reactive({
  identity: '',
  password: '',
  captchaId: '',
  captchaCode: ''
})

const captchaImage = computed(() => {
  if (!captcha.value?.captchaImageBase64) return ''
  const mime = captcha.value.mimeType || 'image/svg+xml'
  return `data:${mime};base64,${captcha.value.captchaImageBase64}`
})

const canSubmit = computed(() => Boolean(form.identity && form.password && !locked.value))

const lockText = computed(() => {
  if (!locked.value) return ''
  if (!lockUntil.value) return '账号暂时锁定，请稍后再试'
  return `账号暂时锁定至 ${String(lockUntil.value).replace('T', ' ').slice(0, 16)}`
})

async function runPrecheck() {
  if (!form.identity) {
    needCaptcha.value = false
    locked.value = false
    lockUntil.value = ''
    captcha.value = null
    return
  }
  prechecking.value = true
  try {
    const result = await auth.precheck(form.identity)
    needCaptcha.value = !!result.needCaptcha
    locked.value = !!result.locked
    lockUntil.value = result.lockUntil || ''
    if (needCaptcha.value) await loadCaptcha()
  } finally {
    prechecking.value = false
  }
}

async function loadCaptcha() {
  if (!form.identity) return
  captchaLoading.value = true
  try {
    captcha.value = await auth.fetchCaptcha(form.identity)
    form.captchaId = captcha.value.captchaId || ''
    form.captchaCode = ''
    needCaptcha.value = true
  } finally {
    captchaLoading.value = false
  }
}

async function onSubmit() {
  if (!form.identity || !form.password) {
    ElMessage.warning('请输入账号和密码')
    return
  }
  if (needCaptcha.value && !form.captchaCode) {
    ElMessage.warning('请输入验证码')
    return
  }

  loading.value = true
  try {
    await auth.login(form)
    ElMessage.success('登录成功')
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/dashboard'
    router.push(redirect)
  } catch (error) {
    form.password = ''
    if (error.code === 'AUTH_CAPTCHA_REQUIRED') {
      await loadCaptcha()
    } else if (error.code === 'AUTH_ACCOUNT_LOCKED') {
      locked.value = true
      await runPrecheck()
    } else if (needCaptcha.value) {
      await loadCaptcha()
    }
    ElMessage.error(error.message || '登录失败')
  } finally {
    loading.value = false
  }
}

function updateViewportScale() {
  const widthScale = window.innerWidth / 1173.781
  const heightScale = window.innerHeight / 699.429
  viewportScale.value = Math.min(widthScale, heightScale)
}

onMounted(() => {
  updateViewportScale()
  window.addEventListener('resize', updateViewportScale)
  runPrecheck()
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', updateViewportScale)
})
</script>

<template>
  <main class="claude-login-page">
    <section class="claude-login-canvas" :style="{ '--fit-scale': viewportScale }" aria-label="账号登录">
      <aside class="brand-pane" aria-hidden="true">
        <div class="brand-design-layer">
          <img class="orbit-mark" :src="orbitAsset" alt="" />

          <div class="bureau-line">
            <span />
            <p>榆林市老干部局</p>
          </div>

          <div class="brand-center">
            <div class="star-ring">
              <img :src="starAsset" alt="" />
            </div>
            <h1>榆林老干部中心</h1>
            <i />
            <p>综合管理服务平台</p>
          </div>

          <p class="copyright">© 2026 · 榆林市委老干部局</p>
        </div>
      </aside>

      <section class="form-pane">
        <div class="form-design-layer">
          <p class="city-watermark" aria-hidden="true">榆林</p>

          <div class="login-block">
            <header class="login-title">
              <p>WELCOME BACK</p>
              <h2>账号登录</h2>
            </header>

            <form class="login-form" @submit.prevent="onSubmit">
              <label class="line-field">
                <span>用户账号</span>
                <input
                  v-model.trim="form.identity"
                  autocomplete="username"
                  :disabled="loading"
                  placeholder="请输入账号"
                  @blur="runPrecheck"
                />
                <em />
              </label>

              <label class="line-field password-field">
                <span>登录密码</span>
                <input
                  v-model="form.password"
                  autocomplete="current-password"
                  :disabled="loading"
                  :type="showPassword ? 'text' : 'password'"
                  placeholder="请输入密码"
                />
                <button
                  class="password-eye"
                  type="button"
                  title="显示或隐藏密码"
                  :disabled="loading"
                  @click="showPassword = !showPassword"
                >
                  <img :src="eyeAsset" alt="" />
                </button>
                <em />
              </label>

              <transition name="captcha-slide">
                <label v-if="needCaptcha" class="line-field captcha-field">
                  <span>验证码</span>
                  <div class="captcha-control">
                    <input
                      v-model.trim="form.captchaCode"
                      autocomplete="off"
                      :disabled="loading"
                      placeholder="请输入验证码"
                    />
                    <button type="button" :disabled="captchaLoading" @click="loadCaptcha">
                      <img v-if="captchaImage" :src="captchaImage" alt="图形验证码" />
                      <span v-else>刷新</span>
                    </button>
                  </div>
                  <em />
                </label>
              </transition>

              <p v-if="locked" class="lock-tip">{{ lockText }}</p>

              <button
                class="login-button"
                :class="{ 'is-ready': canSubmit }"
                type="submit"
                :disabled="loading || prechecking || locked"
              >
                {{ loading ? '登录中' : '登 录' }}
              </button>
            </form>

            <p class="help-text">如需帮助，请联系系统管理员</p>
          </div>
        </div>
      </section>
    </section>
  </main>
</template>

<style scoped>
.claude-login-page {
  min-height: 100vh;
  width: 100vw;
  background: #fdfcfb;
  overflow: hidden;
}

.claude-login-canvas {
  position: relative;
  width: 100vw;
  height: 100vh;
  display: grid;
  grid-template-columns: 42.0017% 57.9983%;
  background: #fdfcfb;
  overflow: hidden;
}

.brand-pane {
  position: relative;
  height: 100%;
  overflow: hidden;
  background: linear-gradient(152.69deg, #0c1e35 8.49%, #13293d 58.3%, #0a1928 91.51%);
}

.brand-design-layer {
  position: absolute;
  left: 50%;
  top: 0;
  width: 492.983px;
  height: 699.429px;
  transform: translateX(-50%) scale(var(--fit-scale));
  transform-origin: top center;
}

.brand-pane::before,
.brand-pane::after {
  content: "";
  position: absolute;
  left: 0;
  width: 100%;
  height: .996px;
  background: linear-gradient(90deg, transparent 0%, rgba(201, 169, 110, .4) 50%, transparent 100%);
}

.brand-pane::before {
  top: 0;
}

.brand-pane::after {
  bottom: 0;
}

.orbit-mark {
  position: absolute;
  left: -33.504px;
  top: 69.718px;
  width: 559.992px;
  height: 559.992px;
  display: block;
  max-width: none;
}

.bureau-line {
  position: absolute;
  left: 47.912px;
  top: 57.557px;
  display: flex;
  align-items: center;
  gap: 8px;
  height: 17px;
}

.bureau-line span {
  width: 18px;
  height: 1px;
  background: rgba(201, 169, 110, .6);
}

.bureau-line p {
  margin: 0;
  color: rgba(201, 169, 110, .6);
  font-family: "Noto Serif SC", "Source Han Serif SC", "Songti SC", STSong, SimSun, serif;
  font-size: 11px;
  line-height: 16.5px;
  letter-spacing: 1.98px;
  white-space: nowrap;
}

.brand-center {
  position: absolute;
  left: 80.992px;
  top: 252.996px;
  width: 331px;
  height: 211px;
  text-align: center;
}

.star-ring {
  position: absolute;
  left: 129.5px;
  top: 0;
  width: 72px;
  height: 72px;
  display: grid;
  place-items: center;
  border: .807px solid rgba(201, 169, 110, .33);
  border-radius: 50%;
  background: radial-gradient(circle at 40% 40%, rgba(201, 169, 110, .07), transparent 70%);
}

.star-ring img {
  width: 36px;
  height: 36px;
}

.brand-center h1 {
  position: absolute;
  left: 50%;
  top: 102.649px;
  transform: translateX(-50%);
  margin: 0;
  color: #fff;
  font-family: "Noto Serif SC", "Source Han Serif SC", "Songti SC", STSong, SimSun, serif;
  font-size: 28px;
  font-weight: 600;
  line-height: 44.8px;
  letter-spacing: 7.84px;
  white-space: nowrap;
}

.brand-center i {
  position: absolute;
  left: 141.5px;
  top: 174.643px;
  width: 48px;
  height: 1px;
  background: linear-gradient(90deg, transparent 0%, #c9a96e 50%, transparent 100%);
}

.brand-center p {
  position: absolute;
  left: 50%;
  top: 191.817px;
  transform: translateX(-50%);
  margin: 0;
  color: rgba(201, 169, 110, .8);
  font-family: "Noto Serif SC", "Source Han Serif SC", "Songti SC", STSong, SimSun, serif;
  font-size: 13px;
  font-weight: 300;
  line-height: 19.5px;
  letter-spacing: 3.9px;
  white-space: nowrap;
}

.copyright {
  position: absolute;
  left: 168.479px;
  top: 642.933px;
  margin: 0;
  color: rgba(201, 169, 110, .27);
  font-family: "Noto Serif SC", "Source Han Serif SC", "Songti SC", STSong, SimSun, serif;
  font-size: 11px;
  line-height: 16.5px;
  letter-spacing: 1.32px;
  white-space: nowrap;
}

.form-pane {
  position: relative;
  height: 100%;
  background: #fdfcfb;
}

.form-design-layer {
  position: absolute;
  left: 0;
  top: 0;
  width: 680.798px;
  height: 699.429px;
  transform: scale(var(--fit-scale));
  transform-origin: top left;
}

.city-watermark {
  position: absolute;
  left: 522.807px;
  top: 614.714px;
  margin: 0;
  color: #e8e4df;
  font-family: "Noto Serif SC", "Source Han Serif SC", "Songti SC", STSong, SimSun, serif;
  font-size: 60px;
  font-weight: 600;
  line-height: 60px;
  letter-spacing: 3px;
  white-space: nowrap;
}

.login-block {
  position: absolute;
  left: 148.399px;
  top: 155.124px;
  width: 384px;
  height: 389px;
  padding: 0 32px;
}

.login-title {
  height: 60px;
}

.login-title p {
  margin: 0;
  color: #999;
  font-family: "Noto Serif SC", "Source Han Serif SC", "Songti SC", STSong, SimSun, serif;
  font-size: 12px;
  font-weight: 400;
  line-height: 18px;
  letter-spacing: 2.4px;
  white-space: nowrap;
}

.login-title h2 {
  margin: 7.889px 0 0;
  color: #0c1e35;
  font-family: "Noto Serif SC", "Source Han Serif SC", "Songti SC", STSong, SimSun, serif;
  font-size: 26px;
  font-weight: 600;
  line-height: 33.8px;
  letter-spacing: 1.56px;
}

.login-form {
  position: relative;
  width: 320px;
  margin-top: 39.977px;
}

.line-field {
  position: relative;
  display: block;
  height: 62px;
}

.password-field {
  margin-top: 24.05px;
}

.captcha-field {
  margin-top: 18px;
}

.line-field > span {
  display: block;
  color: #888;
  font-family: Inter, "Noto Sans SC", "Noto Sans JP", "Microsoft YaHei", sans-serif;
  font-size: 11px;
  font-weight: 500;
  line-height: 16.5px;
  letter-spacing: 1.76px;
  white-space: nowrap;
}

.line-field input {
  width: 100%;
  height: 36px;
  margin-top: 9.544px;
  padding: 0;
  border: 0;
  border-bottom: .807px solid #ddd;
  outline: none;
  background: transparent;
  color: #0c1e35;
  font-family: Inter, "Noto Sans SC", "Noto Sans JP", "Microsoft YaHei", sans-serif;
  font-size: 16px;
  font-weight: 400;
  line-height: normal;
  border-radius: 0;
  box-shadow: none;
}

.line-field input::placeholder {
  color: rgba(12, 30, 53, .5);
  opacity: 1;
}

.line-field input:focus {
  border-bottom-color: #ddd;
}

.line-field em {
  position: absolute;
  left: 0;
  bottom: 0;
  width: 0;
  height: 2px;
  background: #c9a96e;
  transition: width .24s ease;
}

.line-field:focus-within em {
  width: 100%;
}

.password-field input {
  padding-right: 32px;
}

.password-eye {
  position: absolute;
  right: 0;
  top: 25.89px;
  width: 16px;
  height: 16px;
  padding: 0;
  border: 0;
  background: transparent;
  cursor: pointer;
}

.password-eye img {
  width: 15.996px;
  height: 15.996px;
  display: block;
}

.captcha-control {
  position: relative;
  display: grid;
  grid-template-columns: 1fr 104px;
  gap: 12px;
  align-items: end;
}

.captcha-control input {
  margin-top: 9.544px;
}

.captcha-control button {
  height: 36px;
  padding: 0;
  border: 0;
  border-bottom: .807px solid #ddd;
  background: transparent;
  color: #aaa;
  cursor: pointer;
}

.captcha-control img {
  max-width: 100%;
  max-height: 30px;
}

.lock-tip {
  margin: 12px 0 -2px;
  color: #a86b28;
  font-family: Inter, "Noto Sans SC", "Microsoft YaHei", sans-serif;
  font-size: 12px;
  line-height: 18px;
}

.login-button {
  width: 320px;
  height: 51px;
  margin-top: 32.038px;
  border: 0;
  background: #e0ddd9;
  color: #aaa;
  cursor: pointer;
  font-family: "Noto Serif SC", "Source Han Serif SC", "Songti SC", STSong, SimSun, serif;
  font-size: 14px;
  font-weight: 600;
  line-height: 21px;
  letter-spacing: 3.5px;
  transition: background .24s ease, color .24s ease, transform .24s ease;
}

.login-button.is-ready {
  background: #0c1e35;
  color: #fdfcfb;
}

.login-button:disabled {
  cursor: not-allowed;
  opacity: .86;
}

.login-button.is-ready:not(:disabled):hover {
  transform: translateY(-1px);
  background: #13293d;
}

.help-text {
  margin: 39.87px 0 0;
  color: #bbb;
  text-align: center;
  font-family: Inter, "Noto Sans SC", "Noto Sans JP", "Microsoft YaHei", sans-serif;
  font-size: 12px;
  font-weight: 400;
  line-height: 18px;
  letter-spacing: .6px;
  white-space: nowrap;
}

.captcha-slide-enter-active,
.captcha-slide-leave-active {
  transition: opacity .2s ease, transform .2s ease;
}

.captcha-slide-enter-from,
.captcha-slide-leave-to {
  opacity: 0;
  transform: translateY(-8px);
}

@media (max-width: 760px) {
  .claude-login-page {
    overflow: auto;
    background: #fdfcfb;
  }

  .claude-login-canvas {
    width: 100%;
    min-height: 100vh;
    height: auto;
    display: block;
  }

  .brand-pane {
    height: 220px;
  }

  .brand-design-layer {
    left: 50%;
    top: 0;
    transform: translateX(-50%) scale(.72);
  }

  .orbit-mark {
    left: 50%;
    top: -170px;
    transform: translateX(-50%);
  }

  .bureau-line,
  .copyright {
    display: none;
  }

  .brand-center {
    left: 50%;
    top: 42px;
    transform: translateX(-50%) scale(.78);
    transform-origin: top center;
  }

  .form-pane {
    min-height: calc(100vh - 220px);
  }

  .form-design-layer {
    position: relative;
    width: 100%;
    height: auto;
    transform: none;
  }

  .city-watermark {
    right: 22px;
    left: auto;
    top: auto;
    bottom: 18px;
  }

  .login-block {
    position: relative;
    left: auto;
    top: auto;
    width: min(100%, 384px);
    height: auto;
    margin: 0 auto;
    padding: 56px 32px 80px;
  }
}
</style>
