import { useAuth } from '../auth/useAuth'

export function DashboardPage() {
  const { user } = useAuth()
  return (
    <section>
      <h1>Welcome, {user?.firstName}</h1>
      <p className="muted">
        Today's classes, due dates and latest grades will appear here.
      </p>
    </section>
  )
}
