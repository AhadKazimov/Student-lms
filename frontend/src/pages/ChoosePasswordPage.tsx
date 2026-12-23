import { useMutation } from '@tanstack/react-query'
import { useId, useState, type FormEvent } from 'react'
import { changePassword } from '../api/endpoints'
import { useAuth } from '../auth/useAuth'
import { t } from '../i18n'

/** Shown instead of everything else until a user who logged in with a one-time code picks their own password. */
export function ChoosePasswordPage() {
  const { user, passwordChanged, logout } = useAuth()
  const [next, setNext] = useState('')
  const [repeat, setRepeat] = useState('')
  const mutation = useMutation({
    mutationFn: () => changePassword(null, next),
    onSuccess: (res) => passwordChanged(res.token),
  })

  const problemId = useId()
  const problem =
    next && next.length < 8 ? t('password.tooShort')
      : next.length > 72 ? t('password.tooLong')
      : repeat && next !== repeat ? t('password.noMatch')
      : null

  function onSubmit(e: FormEvent) {
    e.preventDefault()
    mutation.reset()
    mutation.mutate()
  }

  return (
    <main className="login">
      <form className="card login-card" onSubmit={onSubmit} noValidate>
        <h1>{t('password.chooseTitle')}</h1>
        <p className="muted">
          {t('password.chooseIntro', { name: user?.firstName ?? '' })}
        </p>
        <label>
          {t('password.new')}
          <input type="password" autoComplete="new-password" value={next} autoFocus aria-describedby={problem ? problemId : undefined}
                 onChange={(e) => setNext(e.target.value)} />
        </label>
        <label>
          {t('password.again')}
          <input type="password" autoComplete="new-password" value={repeat} aria-describedby={problem ? problemId : undefined}
                 onChange={(e) => setRepeat(e.target.value)} />
        </label>
        {problem && <p id={problemId} className="error" role="alert">{problem}</p>}
        {mutation.isError && <p className="error" role="alert">{mutation.error.message}</p>}
        <button type="submit" disabled={!next || next !== repeat || problem !== null || mutation.isPending}>
          {mutation.isPending ? t('form.saving') : t('password.saveContinue')}
        </button>
        <button type="button" className="link" onClick={logout}>{t('layout.logout')}</button>
      </form>
    </main>
  )
}
