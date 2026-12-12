import { useMutation } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { useEmailSettings, useSaveEmailSettings, type EmailSettings } from '../api/emailApi'
import { changePassword } from '../api/endpoints'
import { useAuth } from '../auth/useAuth'
import { label } from '../lib/format'

export function AccountPage() {
  const { user, passwordChanged } = useAuth()
  const [current, setCurrent] = useState('')
  const [next, setNext] = useState('')
  const [repeat, setRepeat] = useState('')
  const mutation = useMutation({
    mutationFn: () => changePassword(current, next),
    // Other sessions end; this one goes on with the new token.
    onSuccess: async (res) => { await passwordChanged(res.token); setCurrent(''); setNext(''); setRepeat('') },
  })

  const problem =
    next && next.length < 8 ? 'The new password must be at least 8 characters.'
      : next.length > 72 ? 'The new password can be at most 72 characters.'
      : repeat && next !== repeat ? 'The two new passwords do not match.'
      : null

  function onSubmit(e: FormEvent) {
    e.preventDefault()
    mutation.reset()
    mutation.mutate()
  }

  return (
    <section>
      <h1>Account</h1>
      <div className="card narrow">
        <p><strong>{user?.firstName} {user?.lastName}</strong></p>
        <p className="muted">{user?.email} · {label(user?.role)}</p>
      </div>
      <form className="card narrow" onSubmit={onSubmit}>
        <h2>Change password</h2>
        <label>
          Current password
          <input type="password" autoComplete="current-password" value={current} onChange={(e) => setCurrent(e.target.value)} />
        </label>
        <label>
          New password
          <input type="password" autoComplete="new-password" value={next} onChange={(e) => setNext(e.target.value)} />
        </label>
        <label>
          New password again
          <input type="password" autoComplete="new-password" value={repeat} onChange={(e) => setRepeat(e.target.value)} />
        </label>
        {problem && <p className="error">{problem}</p>}
        {mutation.isError && <p className="error" role="alert">{mutation.error.message}</p>}
        {mutation.isSuccess && <p className="ok-text" role="status">Password changed. You are logged out everywhere else.</p>}
        <button type="submit" disabled={!current || !next || next !== repeat || problem !== null || mutation.isPending}>
          {mutation.isPending ? 'Saving…' : 'Change password'}
        </button>
      </form>
      <EmailChoices />
    </section>
  )
}

/** Which emails this user gets. Account emails (login codes) cannot be turned off. */
function EmailChoices() {
  const settings = useEmailSettings()
  const save = useSaveEmailSettings()
  if (settings.isPending) return <div className="card narrow"><h2>Emails</h2><p className="muted">Loading…</p></div>
  if (settings.isError) return <div className="card narrow"><h2>Emails</h2><p className="error" role="alert">{settings.error.message}</p></div>
  // Keyed by the saved choices, so the form starts over from them after each save.
  return <EmailForm key={off(settings.data).join()} settings={settings.data} save={save} />
}

const off = (s: EmailSettings) => s.kinds.filter((k) => !k.on).map((k) => k.kind)

function EmailForm({ settings, save }: { settings: EmailSettings; save: ReturnType<typeof useSaveEmailSettings> }) {
  const [turnedOff, setTurnedOff] = useState<string[]>(() => off(settings))
  const changed = turnedOff.slice().sort().join() !== off(settings).sort().join()
  const toggle = (kind: string, on: boolean) => {
    save.reset()
    setTurnedOff((now) => (on ? now.filter((k) => k !== kind) : [...now, kind]))
  }

  return (
    <form className="card narrow" aria-label="Emails" onSubmit={(e) => { e.preventDefault(); save.mutate(turnedOff) }}>
      <h2>Emails</h2>
      {!settings.emailEnabled && (
        <p className="muted">The LMS does not send email yet. Your choices apply once it does.</p>
      )}
      <p className="muted small">Emails say that something happened and link here; they never contain grades or message text.</p>
      {settings.kinds.map((k) => (
        <label key={k.kind} className="inline">
          <input type="checkbox" checked={!turnedOff.includes(k.kind)} disabled={!k.canTurnOff}
                 onChange={(e) => toggle(k.kind, e.target.checked)} />
          {k.label}{!k.canTurnOff && <span className="muted small"> (always sent)</span>}
        </label>
      ))}
      {save.isError && <p className="error" role="alert">{save.error.message}</p>}
      {save.isSuccess && !changed && <p className="ok-text" role="status">Saved.</p>}
      <button type="submit" disabled={!changed || save.isPending}>{save.isPending ? 'Saving…' : 'Save email choices'}</button>
    </form>
  )
}
