import { useAuth } from '../auth/useAuth'

/** Shown to teachers and admins: only the student screens exist so far. */
export function NotYetPage() {
  const { user, logout } = useAuth()
  const role = user?.role.toLowerCase()
  return (
    <main className="login">
      <div className="card login-card">
        <h1>Hello, {user?.firstName}</h1>
        <p>
          The {role} screens aren't built yet; only the student and teacher sides are ready. You can use
          the API through Swagger UI at <a href="/swagger-ui.html">/swagger-ui.html</a> meanwhile.
        </p>
        <button type="button" onClick={logout}>Log out</button>
      </div>
    </main>
  )
}
