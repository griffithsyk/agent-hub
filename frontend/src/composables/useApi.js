import { ref } from 'vue'

const BASE_URL = '/api'

async function request(path, options = {}) {
  const url = `${BASE_URL}${path}`
  const response = await fetch(url, {
    headers: {
      'Content-Type': 'application/json',
      ...options.headers,
    },
    ...options,
  })

  if (!response.ok) {
    const message = await response.text().catch(() => response.statusText)
    throw new Error(`API ${response.status}: ${message}`)
  }

  return response.json()
}

export function useApi() {
  const loading = ref(false)
  const error = ref(null)

  async function getStats() {
    return request('/stats')
  }

  async function getDaprStatus() {
    return request('/dapr-status')
  }

  return {
    loading,
    error,
    getStats,
    getDaprStatus,
  }
}
