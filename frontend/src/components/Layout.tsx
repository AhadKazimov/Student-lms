import { useState } from 'react'
import { NavLink, Outlet, useLocation } from 'react-router'
import { useAuth } from '../auth/useAuth'
import { currentTheme, setTheme, type Theme } from '../theme'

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

/** Office staff: the admin screens for students, courses, sections, timetable and rooms. */
const REGISTRAR_MENU = [
  { to: '/', label: 'Dashboard', end: true },
  { to: '/admin/users', label: 'Users' },
  { to: '/admin/courses', label: 'Courses' },
  { to: '/admin/sections', label: 'Sections' },
  { to: '/admin/timetable', label: 'Timetable' },
  { to: '/admin/rooms', label: 'Rooms' },
  { to: '/admin/import', label: 'Import' },
  { to: '/messages', label: 'Messages' },
]

const MENUS = { STUDENT: STUDENT_MENU, TEACHER: TEACHER_MENU, ADMIN: ADMIN_MENU, REGISTRAR: REGISTRAR_MENU }

const FOLDED_KEY = 'lms.sidebar'

function storedFolded(): boolean {
  try {
    return localStorage.getItem(FOLDED_KEY) === 'folded'
  } catch {
    return false
  }
}

function storeFolded(folded: boolean) {
  try {
    if (folded) localStorage.setItem(FOLDED_KEY, 'folded')
    else localStorage.removeItem(FOLDED_KEY)
  } catch {
    // Storage refused: the menu still folds for this visit.
  }
}

/**
 * The menu for the user's role down the left side, with their name and Log out at its foot, and the current page
 * beside it. Two icons at its top switch light and dark colors and fold the menu into a narrow strip (both kept in
 * this browser). On a narrow screen the menu becomes a bar at the top, opened with the Menu button.
 */
export function Layout() {
  const { user, logout } = useAuth()
  const menu = MENUS[user?.role ?? 'STUDENT']
  const [open, setOpen] = useState(false)
  const [folded, setFolded] = useState(storedFolded)
  const [theme, setShownTheme] = useState<Theme>(currentTheme)
  const { pathname } = useLocation()
  // Going to another page closes the folded menu again.
  const [shownFor, setShownFor] = useState(pathname)
  if (shownFor !== pathname) {
    setShownFor(pathname)
    setOpen(false)
  }

  const nextTheme: Theme = theme === 'dark' ? 'light' : 'dark'
  const switchTheme = () => {
    setTheme(nextTheme)
    setShownTheme(nextTheme)
  }
  const fold = () => {
    storeFolded(!folded)
    setFolded(!folded)
  }

  return (
    <div className="shell">
      <aside className={['sidebar', open && 'open', folded && 'collapsed'].filter(Boolean).join(' ')}>
        <div className="sidebar-head">
          <span className="brand">Student LMS</span>
          <div className="head-icons">
            <button type="button" className="icon-btn" onClick={switchTheme}
                    aria-label={`Switch to ${nextTheme} theme`} title={`Switch to ${nextTheme} theme`}>
              <span aria-hidden="true">{theme === 'dark' ? '\u2600' : '\u263E'}</span>
            </button>
            <button type="button" className="icon-btn collapse-btn" onClick={fold} aria-expanded={!folded}
                    aria-controls="main-menu" aria-label={folded ? 'Show the menu' : 'Hide the menu'}
                    title={folded ? 'Show the menu' : 'Hide the menu'}>
              <span aria-hidden="true">{folded ? '\u00BB' : '\u00AB'}</span>
            </button>
            <button type="button" className="link menu-toggle" aria-expanded={open} aria-controls="main-menu"
                    onClick={() => setOpen(!open)}>
              {open ? 'Close' : 'Menu'}
            </button>
          </div>
        </div>
        <nav id="main-menu" aria-label="Main" className="menu">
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
      </aside>
      <main className="page">
        <Outlet />
      </main>
    </div>
  )
}
