import { useEffect, useState } from 'react'
import { SESSION_EXPIRED_EVENT } from '../api/client'
import { useAuth } from '../auth/useAuth'
import { t, tn } from '../i18n'

/** How long before the login runs out the warning shows. */
export const WARN_BEFORE_MS = 5 * 60_000

/**
 * Warns a few minutes before the login runs out, so work being typed is not lost, and offers to stay logged in.
 * When it has run out, the app goes to the login page at once instead of failing at the next save.
 */
export function SessionWarning() {
  const { expiresAt, renew } = useAuth()
  const [now, setNow] = useState(() => Date.now())
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), 10_000)
    return () => clearInterval(timer)
  }, [])

  const left = expiresAt === null ? null : expiresAt - now
  useEffect(() => {
    if (left !== null && left <= 0) window.dispatchEvent(new Event(SESSION_EXPIRED_EVENT))
  }, [left])

  if (left === null || left <= 0 || left > WARN_BEFORE_MS) return null
  const minutes = Math.max(1, Math.ceil(left / 60_000))
  const at = new Date(expiresAt!)
  const clock = `${String(at.getHours()).padStart(2, '0')}:${String(at.getMinutes()).padStart(2, '0')}`

  async function stay() {
    setBusy(true)
    setError(null)
    try {
      await renew()
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e))
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="notice row-between" role="alert">
      <span>{tn('session.endsIn', minutes, { time: clock })}</span>
      <button type="button" className="small-btn" disabled={busy} onClick={() => void stay()}>
        {busy ? t('form.saving') : t('session.stay')}
      </button>
      {error && <span className="error">{error}</span>}
    </div>
  )
}
