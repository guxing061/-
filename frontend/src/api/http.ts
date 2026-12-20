import axios, { type AxiosError } from 'axios'
import { ElMessage } from 'element-plus'

export const TOKEN_KEY = 'shopping_token'
export const USER_KEY = 'shopping_user'

export interface ApiEnvelope<T> {
  success: boolean
  code: string
  message: string
  data: T
  timestamp: string
}

const http = axios.create({
  baseURL: '/api',
  timeout: 20000,
})

http.interceptors.request.use((config) => {
  const token = localStorage.getItem(TOKEN_KEY)
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

http.interceptors.response.use(
  (response) => response,
  (error: AxiosError) => {
    const status = error.response?.status
    const data = error.response?.data as
      | { message?: string; data?: Record<string, string> | null }
      | undefined
    const url = error.config?.url ?? ''
    const isAuthCall = url.includes('/auth/login') || url.includes('/auth/register')
    let message = data?.message || '请求失败，请稍后重试'
    if (data?.data && typeof data.data === 'object') {
      const first = Object.values(data.data)[0]
      if (first) message = `${message}：${first}`
    }
    if (status === 401 && !isAuthCall) {
      localStorage.removeItem(TOKEN_KEY)
      localStorage.removeItem(USER_KEY)
      ElMessage.error('登录状态已过期，请重新登录')
      if (window.location.pathname !== '/login') {
        const redirect = encodeURIComponent(window.location.pathname + window.location.search)
        window.location.href = `/login?redirect=${redirect}`
      }
    } else {
      ElMessage.error(message)
    }
    return Promise.reject(error)
  },
)

export default http
