import axios from 'axios'

const appBase = import.meta.env.BASE_URL || '/'
const apiBaseUrl = import.meta.env.VITE_API_BASE_URL || '/api'

const withBase = (path) => {
  const normalizedBase = appBase === '/' ? '' : appBase.replace(/\/$/, '')
  const normalizedPath = path.startsWith('/') ? path : `/${path}`
  return `${normalizedBase}${normalizedPath}` || normalizedPath
}

const http = axios.create({
  baseURL: apiBaseUrl,
  timeout: 15000
})

http.interceptors.request.use((config) => {
  const token = localStorage.getItem('token')
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

http.interceptors.response.use(
  (response) => {
    if (response.config.responseType === 'blob' || response.config.responseType === 'arraybuffer') {
      return response
    }
    const payload = response.data
    if (payload?.success === false) {
      return Promise.reject(new Error(payload.message || '请求失败'))
    }
    return payload
  },
  (error) => {
    if (error.response?.status === 401) {
      localStorage.removeItem('token')
      location.href = withBase('/login')
    }
    return Promise.reject(error)
  }
)

export default http
