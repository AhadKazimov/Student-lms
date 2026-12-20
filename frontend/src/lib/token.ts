/**
 * When a login token runs out (milliseconds since 1970), read from the token itself; null if it is not a token
 * this app can read. Only for warning ahead of time: the server decides whether a token is still good.
 */
export function tokenExpiry(token: string | null): number | null {
  const payload = token?.split('.')[1]
  if (!payload) return null
  try {
    const json = atob(payload.replace(/-/g, '+').replace(/_/g, '/').padEnd(Math.ceil(payload.length / 4) * 4, '='))
    const exp = (JSON.parse(json) as { exp?: unknown }).exp
    return typeof exp === 'number' ? exp * 1000 : null
  } catch {
    return null
  }
}
