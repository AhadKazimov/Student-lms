import { api } from './client'
import type { LoginResponse, Me } from './types'

export const login = (email: string, password: string) =>
  api<LoginResponse>('/api/auth/login', { method: 'POST', body: { email, password } })

export const fetchMe = () => api<Me>('/api/account/me')
