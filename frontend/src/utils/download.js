const extractFilename = (contentDisposition, fallbackName) => {
  if (!contentDisposition) return fallbackName

  const utf8Match = contentDisposition.match(/filename\*=UTF-8''([^;]+)/i)
  if (utf8Match?.[1]) {
    try {
      return decodeURIComponent(utf8Match[1])
    } catch {
      return utf8Match[1]
    }
  }

  const simpleMatch = contentDisposition.match(/filename="?([^";]+)"?/i)
  return simpleMatch?.[1] || fallbackName
}

export const downloadResponseFile = (response, fallbackName) => {
  const blob = response?.data instanceof Blob ? response.data : new Blob([response?.data])
  const filename = extractFilename(response?.headers?.['content-disposition'], fallbackName)
  const url = window.URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  link.click()
  window.URL.revokeObjectURL(url)
}
