import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router'
import { exchangeSsoCode } from '../api/endpoints'
import { useAuth } from '../auth/useAuth'

/**
 * Where Microsoft sign-in ends: /login/sso?code=…. The single-use code is traded for a login token once, and
 * taken out of the address straight away, so it does not stay in the browser history.
 */
export function SsoReturnPage() {
  const { signedIn } = useAuth()
  const navigate = useNavigate()
  const [failed, setError] = useState<string | null>(null)
  const started = useRef(false)
  const [params] = useSearchParams()
  const code = params.get('code')

  useEffect(() => {
    if (started.current) return // the code works once, even if this runs twice
    started.current = true
    // Out of the browser's history; the router leaves this page straight after.
    if (window.location.search.includes('code=')) window.history.replaceState(null, '', '/login/sso')
    if (!code) return
    exchangeSsoCode(code)
      .then((res) => signedIn(res.token))
      .then(() => navigate('/', { replace: true }))
      .catch((e: unknown) => setError(e instanceof Error ? e.message : 'Signing in with Microsoft did not work.'))
  }, [code, signedIn, navigate])


  const error = code ? failed : 'This sign-in link is incomplete. Sign in again.'

  return (
    <main className="login">
      <div className="card login-card">
        <h1>Student LMS</h1>
        {error ? (
          <>
            <p className="error" role="alert">{error}</p>
            <Link to="/login">Back to the login page</Link>
          </>
        ) : (
          <p className="muted" role="status">Signing you in…</p>
        )}
      </div>
    </main>
  )
}
