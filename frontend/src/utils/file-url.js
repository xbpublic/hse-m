const isAbsoluteHttpUrl = (value) => /^https?:\/\//i.test(value)

const hasBlockedHost = (value) => /localhost|127\.0\.0\.1|0\.0\.0\.0/i.test(value)

const hasBlockedScheme = (value) => /^(javascript|data|file):/i.test(value)

const hasWindowsPath = (value) => /^[a-zA-Z]:\\/.test(value)

export const isSafePublicFileValue = (value) => {
  if (!value || typeof value !== 'string') return false
  const normalized = value.trim()
  if (!normalized || normalized.includes(' ')) return false
  if (hasBlockedScheme(normalized) || hasBlockedHost(normalized) || hasWindowsPath(normalized)) return false
  return normalized.startsWith('/') || isAbsoluteHttpUrl(normalized)
}

export const resolvePublicFileUrl = (value) => {
  if (!value || typeof value !== 'string') return ''
  const normalized = value.trim()
  if (!isSafePublicFileValue(normalized)) return ''
  if (isAbsoluteHttpUrl(normalized)) return normalized

  const base = (import.meta.env.VITE_FILE_PUBLIC_BASE_URL || '').trim().replace(/\/$/, '')
  return base ? `${base}${normalized}` : normalized
}
