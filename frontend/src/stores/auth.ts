import { defineStore } from 'pinia'
import { authApi, type AuthPayload, type User } from '../api'
import { TOKEN_KEY, USER_KEY } from '../api/http'

function readStoredUser(): User | null {
  try {
    const raw = localStorage.getItem(USER_KEY)
    return raw ? (JSON.parse(raw) as User) : null
  } catch {
    return null
  }
}

export const useAuthStore = defineStore('auth', {
  state: () => ({
    token: localStorage.getItem(TOKEN_KEY) ?? '',
    user: readStoredUser(),
  }),
  getters: {
    isLoggedIn: (state) => Boolean(state.token),
    isAdmin: (state) => state.user?.role === 1,
  },
  actions: {
    setSession(payload: AuthPayload) {
      this.token = payload.token
      this.user = payload.user
      localStorage.setItem(TOKEN_KEY, payload.token)
      localStorage.setItem(USER_KEY, JSON.stringify(payload.user))
    },
    async login(credentials: { username: string; password: string }) {
      const payload = await authApi.login(credentials)
      this.setSession(payload)
    },
    async register(credentials: { username: string; password: string; phone?: string }) {
      const payload = await authApi.register(credentials)
      this.setSession(payload)
    },
    async refreshUser() {
      if (!this.token) return
      const user = await authApi.me()
      this.user = user
      localStorage.setItem(USER_KEY, JSON.stringify(user))
    },
    logout() {
      this.token = ''
      this.user = null
      localStorage.removeItem(TOKEN_KEY)
      localStorage.removeItem(USER_KEY)
    },
  },
})

