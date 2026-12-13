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

const TEACHER_MENU = [
  { to: '/', label: 'Dashboard', end: true },
  { to: '/sections', label: 'My sections' },
  { to: '/exams', label: 'Exam papers' },
  { to: '/ratings', label: 'My ratings' },
  { to: '/messages', label: 'Messages' },
]

const ADMIN_MENU = [
  { to: '/', label: 'Dashboard', end: true },
  { to: '/admin/users', label: 'Users' },
  { to: '/admin/courses', label: 'Courses' },
  { to: '/admin/sections', label: 'Sections' },
  { to: '/admin/timetable', label: 'Timetable' },
  { to: '/admin/rooms', label: 'Rooms' },
  { to: '/admin/semesters', label: 'Semesters' },
  { to: '/admin/exams', label: 'Exam papers' },
  { to: '/admin/import', label: 'Import' },
  { to: '/admin/audit', label: 'Audit log' },
  { to: '/admin/email', label: 'Email' },
  { to: '/admin/messages', label: 'Message reports' },
  { to: '/messages', label: 'Messages' },
]

const MENUS = { STUDENT: STUDENT_MENU, TEACHER: TEACHER_MENU, ADMIN: ADMIN_MENU }

/** Header with the user's name and logout, the menu for their role, and the current page. */
export function Layout() {
  const { user, logout } = useAuth()
  const menu = MENUS[user?.role ?? 'STUDENT']

  return (
    <div className="shell">
      <header className="topbar">
        <span className="brand">Student LMS</span>
        <nav aria-label="Main" className="menu">
          {menu.map((item) => (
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
