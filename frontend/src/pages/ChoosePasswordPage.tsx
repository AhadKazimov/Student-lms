import { useMutation } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { changePassword } from '../api/endpoints'
import { useAuth } from '../auth/useAuth'

/** Shown instead of everything else until a user who logged in with a one-time code picks their own password. */
export function ChoosePasswordPage() {
  const { user, passwordChanged, logout } = useAuth()
  const [next, setNext] = useState('')
  const [repeat, setRepeat] = useState('')
  const mutation = useMutation({
    mutationFn: () => changePassword(null, next),
    onSuccess: (res) => passwordChanged(res.token),
  })

  const problem =
    next && next.length < 8 ? 'The new password must be at least 8 characters.'
      : next.length > 72 ? 'The new password can be at most 72 characters.'
      : repeat && next !== repeat ? 'The two passwords do not match.'
      : null

  function onSubmit(e: FormEvent) {
    e.preventDefault()
    mutation.reset()
    mutation.mutate()
  }

  return (
    <main className="login">
      <form className="card login-card" onSubmit={onSubmit} noValidate>
        <h1>Choose a new password</h1>
        <p className="muted">
          Hello {user?.firstName}. Before you go on, choose your own password: 8 to 72 characters, not your email
          address and not a common one like "password123".
        </p>
        <label>
          New password
          <input type="password" autoComplete="new-password" value={next} autoFocus onChange={(e) => setNext(e.target.value)} />
        </label>
        <label>
          New password again
          <input type="password" autoComplete="new-password" value={repeat} onChange={(e) => setRepeat(e.target.value)} />
        </label>
        {problem && <p className="error">{problem}</p>}
        {mutation.isError && <p className="error" role="alert">{mutation.error.message}</p>}
        <button type="submit" disabled={!next || next !== repeat || problem !== null || mutation.isPending}>
          {mutation.isPending ? 'Saving…' : 'Save and continue'}
        </button>
        <button type="button" className="link" onClick={logout}>Log out</button>
      </form>
    </main>
  )
}
