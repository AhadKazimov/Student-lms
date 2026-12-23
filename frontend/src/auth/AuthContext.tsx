import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react'
import { SESSION_EXPIRED_EVENT, tokenStore } from '../api/client'
import { fetchMe, login as loginRequest, renewSession, saveLanguage } from '../api/endpoints'
import { clearDrafts } from '../lib/useDraft'
import { tokenExpiry } from '../lib/token'
import { hasChosenLanguage, isLanguage, setLanguage, useLanguage } from '../i18n'
import { AuthContext, type AuthState } from './useAuth'


export function AuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient()
  const [token, setToken] = useState<string | null>(() => tokenStore.get())
  const [expired, setExpired] = useState(false)
  const [loggedOut, setLoggedOut] = useState(false)

  const me = useQuery({
    queryKey: ['me', token],
    queryFn: fetchMe,
    enabled: token !== null,
    staleTime: Infinity,
    retry: false,
  })

  // Emails are written in the language the person uses here. A browser where nobody has picked one yet takes
  // a language the account was given elsewhere ('en' is only the default); otherwise this one is saved to it.
  const lang = useLanguage()
  const user = me.data
  useEffect(() => {
    if (!token || !user || !isLanguage(user.language) || user.language === lang) return
    if (!hasChosenLanguage() && user.language !== 'en') {
      setLanguage(user.language)
      return
    }
    saveLanguage(lang)
      .then(() => queryClient.setQueryData(['me', token], { ...user, language: lang }))
      .catch(() => { /* tried again at the next change or login */ })
  }, [token, user, lang, queryClient])

  useEffect(() => {
    const onExpired = () => {
      tokenStore.clear()
      setToken(null)
      setExpired(true)
      queryClient.clear()
    }
    window.addEventListener(SESSION_EXPIRED_EVENT, onExpired)
    return () => window.removeEventListener(SESSION_EXPIRED_EVENT, onExpired)
  }, [queryClient])

  const login = useCallback(
    async (email: string, password: string) => {
      const res = await loginRequest(email, password)
      tokenStore.set(res.token)
      const user = await fetchMe()
      queryClient.setQueryData(['me', res.token], user)
      setExpired(false)
      setLoggedOut(false)
      setToken(res.token)
      return user
    },
    [queryClient],
  )

  const passwordChanged = useCallback(
    async (newToken: string) => {
      tokenStore.set(newToken)
      const user = await fetchMe()
      queryClient.setQueryData(['me', newToken], user)
      setToken(newToken)
    },
    [queryClient],
  )

  const signedIn = useCallback(
    async (newToken: string) => {
      tokenStore.set(newToken)
      const user = await fetchMe()
      queryClient.setQueryData(['me', newToken], user)
      setExpired(false)
      setLoggedOut(false)
      setToken(newToken)
      return user
    },
    [queryClient],
  )

  const renew = useCallback(async () => {
    const { token: fresh } = await renewSession()
    tokenStore.set(fresh)
    // Same person: keep what is known about them under the new token, so nothing reloads.
    queryClient.setQueryData(['me', fresh], queryClient.getQueryData(['me', token]))
    setToken(fresh)
  }, [queryClient, token])

  const logout = useCallback(() => {
    tokenStore.clear()
    clearDrafts()
    setToken(null)
    setExpired(false)
    setLoggedOut(true)
    queryClient.clear()
  }, [queryClient])

  const value = useMemo<AuthState>(
    () => ({
      user: token ? (me.data ?? null) : null,
      loading: token !== null && me.isPending,
      expired,
      loggedOut,
      error: token && me.isError ? me.error.message : null,
      retry: () => void me.refetch(),
      login,
      logout,
      passwordChanged,
      signedIn,
      expiresAt: tokenExpiry(token),
      renew,
    }),
    [token, me, expired, loggedOut, login, logout, passwordChanged, signedIn, renew],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
