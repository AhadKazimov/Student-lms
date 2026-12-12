import { useMutation } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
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
    </section>
  )
}
