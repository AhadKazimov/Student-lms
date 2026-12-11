import { NavLink, Outlet } from 'react-router'
import { useAuth } from '../auth/useAuth'

const STUDENT_MENU = [
  { to: '/', label: 'Dashboard', end: true },
  { to: '/timetable', label: 'Timetable' },
  { to: '/courses', label: 'My courses' },
  { to: '/enroll', label: 'Enroll' },
  { to: '/attendance', label: 'Attendance' },
  { to: '/transcript', label: 'Transcript' },
  { to: '/messages', label: 'Messages' },
]

/** Header with the user's name and logout, a menu, and the current page. */
export function Layout() {
  const { user, logout } = useAuth()

  return (
    <div className="shell">
      <header className="topbar">
        <span className="brand">Student LMS</span>
        <nav aria-label="Main" className="menu">
          {STUDENT_MENU.map((item) => (
            <NavLink key={item.to} to={item.to} end={item.end}>
              {item.label}
            </NavLink>
          ))}
        </nav>
        <div className="who">
          <NavLink to="/account" className="who-name">
            {user?.firstName} {user?.lastName}
          </NavLink>
          <button type="button" className="link" onClick={logout}>
            Log out
          </button>
        </div>
      </header>
      <main className="page">
        <Outlet />
      </main>
    </div>
  )
}
