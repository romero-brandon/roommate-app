import { createContext, useContext, useEffect, useState, type ReactNode } from 'react'
import { request, ApiError } from './api'

export type User = { id: string; username: string; email: string; verified: boolean }

type AuthState = {
  user: User | null
  loading: boolean
  login: (email: string, password: string) => Promise<void>
  logout: () => Promise<void>
}

const AuthContext = createContext<AuthState | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null)
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    request<User>('/me')
      .then(setUser)
      .catch(e => { if (!(e instanceof ApiError && e.status === 401)) console.error(e) })
      .finally(() => setLoading(false))
  }, [])

  async function login(email: string, password: string) {
    await request('/auth/login', { method: 'POST', body: JSON.stringify({ email, password }) })
    setUser(await request<User>('/me'))
  }

  async function logout() {
    await request('/auth/logout', { method: 'POST' })
    setUser(null)
  }

  return (
    <AuthContext.Provider value={{ user, loading, login, logout }}>
      {children}
    </AuthContext.Provider>
  )
}

export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider')
  return ctx
}