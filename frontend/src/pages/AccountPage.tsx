import { useMutation } from '@tanstack/react-query'
import { useId, useState, type FormEvent } from 'react'
import { useEmailSettings, useSaveEmailSettings, type EmailSettings } from '../api/emailApi'
import { changePassword } from '../api/endpoints'
import { useAuth } from '../auth/useAuth'
import { label } from '../lib/format'
import { hasText, t, tAny } from '../i18n'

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

  const problemId = useId()
  const problem =
    next && next.length < 8 ? t('password.tooShort')
      : next.length > 72 ? t('password.tooLong')
      : repeat && next !== repeat ? t('password.noMatchNew')
      : null

  function onSubmit(e: FormEvent) {
    e.preventDefault()
    mutation.reset()
    mutation.mutate()
  }

  return (
    <section>
      <h1>{t('account.title')}</h1>
      <div className="card narrow">
        <p><strong>{user?.firstName} {user?.lastName}</strong></p>
        <p className="muted">{user?.email} · {label(user?.role)}</p>
      </div>
      <form className="card narrow" onSubmit={onSubmit}>
        <h2>{t('account.changePassword')}</h2>
        <label>
          {t('account.currentPassword')}
          <input type="password" autoComplete="current-password" value={current} onChange={(e) => setCurrent(e.target.value)} />
        </label>
        <label>
          {t('password.new')}
          <input type="password" autoComplete="new-password" value={next} aria-describedby={problem ? problemId : undefined}
                 onChange={(e) => setNext(e.target.value)} />
        </label>
        <label>
          {t('password.again')}
          <input type="password" autoComplete="new-password" value={repeat} aria-describedby={problem ? problemId : undefined}
                 onChange={(e) => setRepeat(e.target.value)} />
        </label>
        {problem && <p id={problemId} className="error" role="alert">{problem}</p>}
        {mutation.isError && <p className="error" role="alert">{mutation.error.message}</p>}
        {mutation.isSuccess && <p className="ok-text" role="status">{t('account.passwordChanged')}</p>}
        <button type="submit" disabled={!current || !next || next !== repeat || problem !== null || mutation.isPending}>
          {mutation.isPending ? t('form.saving') : t('account.changePassword')}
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
  if (settings.isPending) return <div className="card narrow"><h2>{t('account.emails')}</h2><p className="muted">{t('common.loading')}</p></div>
  if (settings.isError) return <div className="card narrow"><h2>{t('account.emails')}</h2><p className="error" role="alert">{settings.error.message}</p></div>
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
    <form className="card narrow" aria-label={t('account.emails')} onSubmit={(e) => { e.preventDefault(); save.mutate(turnedOff) }}>
      <h2>{t('account.emails')}</h2>
      {!settings.emailEnabled && (
        <p className="muted">{t('account.emailOff')}</p>
      )}
      <p className="muted small">{t('account.emailPrivacy')} {t('account.listStays')}</p>
      {settings.kinds.map((k) => (
        <label key={k.kind} className="inline">
          <input type="checkbox" checked={!turnedOff.includes(k.kind)} disabled={!k.canTurnOff}
                 onChange={(e) => toggle(k.kind, e.target.checked)} />
          {hasText(`emailKind.${k.kind}`) ? tAny(`emailKind.${k.kind}`) : k.label}{!k.canTurnOff && <span className="muted small"> {t('account.alwaysSent')}</span>}
        </label>
      ))}
      {save.isError && <p className="error" role="alert">{save.error.message}</p>}
      {save.isSuccess && !changed && <p className="ok-text" role="status">{t('common.saved')}</p>}
      <button type="submit" disabled={!changed || save.isPending}>{save.isPending ? t('form.saving') : t('account.saveEmails')}</button>
    </form>
  )
}
