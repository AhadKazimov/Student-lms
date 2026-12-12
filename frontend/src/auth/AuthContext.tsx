import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react'
import { SESSION_EXPIRED_EVENT, tokenStore } from '../api/client'
import { fetchMe, login as loginRequest } from '../api/endpoints'
import { AuthContext, type AuthState } from './useAuth'


export function AuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient()
  const [token, setToken] = useState<string | null>(() => tokenStore.get())
  const [expired, setExpired] = useState(false)

  const me = useQuery({
    queryKey: ['me', token],
    queryFn: fetchMe,
    enabled: token !== null,
    staleTime: Infinity,
    retry: false,
  })

  useEffect(() => {
    const onExpired = () => {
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
      setToken(newToken)
      return user
    },
    [queryClient],
  )

  const logout = useCallback(() => {
    tokenStore.clear()
    setToken(null)
    setExpired(false)
    queryClient.clear()
  }, [queryClient])

  const value = useMemo<AuthState>(
    () => ({
      user: token ? (me.data ?? null) : null,
      loading: token !== null && me.isPending,
      expired,
      error: token && me.isError ? me.error.message : null,
      retry: () => void me.refetch(),
      login,
      logout,
      passwordChanged,
      signedIn,
    }),
    [token, me, expired, login, logout, passwordChanged, signedIn],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
