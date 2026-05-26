const ACCESS_KEY = 'olderadmin_access_token'
const REFRESH_KEY = 'olderadmin_refresh_token'
const USER_KEY = 'olderadmin_user'
const REGISTER_KEY = 'olderadmin_register_context'
const RETURN_KEY = 'olderadmin_return_context'

let memory = {
  accessToken: '',
  refreshToken: '',
  user: null,
  registerContext: null,
  returnContext: null
}

function restore() {
  memory.accessToken = wx.getStorageSync(ACCESS_KEY) || ''
  memory.refreshToken = wx.getStorageSync(REFRESH_KEY) || ''
  memory.user = wx.getStorageSync(USER_KEY) || null
  memory.registerContext = wx.getStorageSync(REGISTER_KEY) || null
  memory.returnContext = wx.getStorageSync(RETURN_KEY) || null
  return memory
}

function saveLogin(login) {
  const user = login.user || {}
  const storedUser = {
    id: user.userId || user.id || '',
    username: user.username || '',
    realName: user.realName || '',
    mobile: user.mobile || '',
    verifyStatus: login.verifyStatus || '',
    accountStatus: login.accountStatus || ''
  }
  memory.accessToken = login.token || login.accessToken || ''
  memory.refreshToken = login.refreshToken || ''
  memory.user = storedUser
  wx.setStorageSync(ACCESS_KEY, memory.accessToken)
  wx.setStorageSync(REFRESH_KEY, memory.refreshToken)
  wx.setStorageSync(USER_KEY, storedUser)
  return storedUser
}

function saveTokens(accessToken, refreshToken) {
  memory.accessToken = accessToken || ''
  memory.refreshToken = refreshToken || memory.refreshToken || ''
  wx.setStorageSync(ACCESS_KEY, memory.accessToken)
  wx.setStorageSync(REFRESH_KEY, memory.refreshToken)
}

function updateUser(patch) {
  memory.user = Object.assign({}, memory.user || {}, patch || {})
  wx.setStorageSync(USER_KEY, memory.user)
  return memory.user
}

function clearSession() {
  memory.accessToken = ''
  memory.refreshToken = ''
  memory.user = null
  wx.removeStorageSync(ACCESS_KEY)
  wx.removeStorageSync(REFRESH_KEY)
  wx.removeStorageSync(USER_KEY)
}

function setRegisterContext(context) {
  memory.registerContext = context || null
  if (context) wx.setStorageSync(REGISTER_KEY, context)
  else wx.removeStorageSync(REGISTER_KEY)
}

function setReturnContext(context) {
  memory.returnContext = context || null
  if (context) wx.setStorageSync(RETURN_KEY, context)
  else wx.removeStorageSync(RETURN_KEY)
}

function getAccessToken() {
  return memory.accessToken || wx.getStorageSync(ACCESS_KEY) || ''
}

function getRefreshToken() {
  return memory.refreshToken || wx.getStorageSync(REFRESH_KEY) || ''
}

function getUser() {
  return memory.user || wx.getStorageSync(USER_KEY) || null
}

function getRegisterContext() {
  return memory.registerContext || wx.getStorageSync(REGISTER_KEY) || null
}

function getReturnContext() {
  return memory.returnContext || wx.getStorageSync(RETURN_KEY) || null
}

function isApprovedMember(user) {
  const target = user || getUser() || {}
  return target.verifyStatus === 'APPROVED' && target.accountStatus === 'ENABLED'
}

function isVisitor() {
  return !getAccessToken()
}

module.exports = {
  restore,
  saveLogin,
  saveTokens,
  updateUser,
  clearSession,
  setRegisterContext,
  setReturnContext,
  getAccessToken,
  getRefreshToken,
  getUser,
  getRegisterContext,
  getReturnContext,
  isApprovedMember,
  isVisitor
}
