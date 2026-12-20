import { createContext, useContext } from 'react'
import type { Me } from '../api/types'

export interface AuthState {
  /** The logged-in user; null while loading or when logged out. */
  user: Me | null
  /** True while a stored token is being checked against /api/account/me. */
  loading: boolean
  /** Set when the session ended on its own (token expired or account deactivated). */
  expired: boolean
  /** Set when the user logged out themselves: the next login starts on its own home page, not the page left. */
  loggedOut: boolean
  /** Set when the stored token could not be checked for another reason (e.g. server down). */
  error: string | null
  retry: () => void
  login: (email: string, password: string) => Promise<Me>
  logout: () => void
  /** After a password change: keep this session going with the new token (the old one no longer works). */
  passwordChanged: (token: string) => Promise<void>
  /** After signing in with Microsoft: start a session with the token the exchange code was traded for. */
  signedIn: (token: string) => Promise<Me>
  /** When this login runs out (ms since 1970); null when logged out or not known. */
  expiresAt: number | null
  /** "Stay logged in": swaps the token for a new one, valid for the full time again. */
  renew: () => Promise<void>
}

export const AuthContext = createContext<AuthState | null>(null)

export function useAuth(): AuthState {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider')
  return ctx
}

/**
 * True for admins only. Registrars share the admin screens but not the admin-only parts: audit log, email, exam
 * papers, message reports, ratings, reopening grades, roles, editing terms, and admin or registrar accounts.
 */
export function useIsAdmin(): boolean {
  return useAuth().user?.role === 'ADMIN'
}
