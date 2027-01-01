import { useQuery } from '@tanstack/react-query'
import { Eye, EyeOff } from 'lucide-react'
import { useState, type FormEvent } from 'react'
import { Navigate, useLocation, useNavigate, useSearchParams } from 'react-router'
import { fetchSsoInfo } from '../api/endpoints'
import { useAuth } from '../auth/useAuth'
import { t, tAny } from '../i18n'
import { LanguagePicker } from '../components/LanguagePicker'

/** Why a Microsoft sign-in did not get in (the backend sends the reason in ?sso=); texts are login.sso.<reason>. */
const SSO_PROBLEMS = ['no_account', 'deactivated', 'other_tenant', 'linked_elsewhere', 'incomplete', 'failed']

export function LoginPage() {
  const { user, expired, login } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const from = (location.state as { from?: string } | null)?.from ?? '/'

  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [shown, setShown] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const [params] = useSearchParams()
  const reason = params.get('sso')
  const ssoProblem = reason ? tAny(`login.sso.${SSO_PROBLEMS.includes(reason) ? reason : 'failed'}`) : null
  const sso = useQuery({ queryKey: ['sso-info'], queryFn: fetchSsoInfo, staleTime: Infinity, retry: false })

  if (user) {
    return <Navigate to={from} replace />
  }

  async function onSubmit(e: FormEvent) {
    e.preventDefault()
    setError(null)
    setBusy(true)
    try {
      await login(email.trim(), password)
      navigate(from, { replace: true })
    } catch (err) {
      setError(err instanceof Error ? err.message : t('login.failed'))
    } finally {
      setBusy(false)
    }
  }

  return (
    <main className="login">
      <LanguagePicker />
      <form className="card login-card" onSubmit={onSubmit} noValidate>
        <img className="login-logo" src="/favicon.svg" alt="" width="48" height="48" />
        <h1>Student LMS</h1>
        <p className="muted">{t('login.intro')}</p>
        {expired && !error && (
          <p className="notice" role="status">{t('login.expired')}</p>
        )}
        {ssoProblem && <p className="error" role="alert">{ssoProblem}</p>}
        {sso.data?.enabled && (
          <>
            {/* A full page load: the browser goes to Microsoft and comes back to /login/sso. */}
            <a className="button sso" href="/oauth2/authorization/microsoft">{t('login.microsoft')}</a>
            <p className="muted small or">
              {t(sso.data.passwordsForAdminsOnly ? 'login.adminsPassword' : 'login.orPassword')}
            </p>
          </>
        )}
        <label>
          {t('login.email')}
          <input type="email" autoComplete="username" value={email} required autoFocus
                 onChange={(e) => setEmail(e.target.value)} />
        </label>
        <div className="password-field">
          <label>
            {t('login.password')}
            <input type={shown ? 'text' : 'password'} autoComplete="current-password" value={password} required
                   spellCheck={false} autoCapitalize="none" onChange={(e) => setPassword(e.target.value)} />
          </label>
          <button type="button" className="link" onClick={() => setShown(!shown)} title={t(shown ? 'login.hidePassword' : 'login.showPassword')}>
            {shown ? <EyeOff size={18} aria-hidden="true" /> : <Eye size={18} aria-hidden="true" />}
            <span className="sr-only">{t(shown ? 'login.hidePassword' : 'login.showPassword')}</span>
          </button>
        </div>
        <p className="muted small">{t('login.codeHint')}</p>
        {error && <p className="error" role="alert">{error}</p>}
        <button type="submit" disabled={busy || !email.trim() || !password}>
          {busy ? t('login.loggingIn') : t('login.submit')}
        </button>
      </form>
    </main>
  )
}
