import { useRef, useState } from 'react'
import { Link, NavLink, Outlet, useLocation } from 'react-router'
import { useUnread } from '../api/queries'
import { useAuth } from '../auth/useAuth'
import { currentTheme, setTheme, type Theme } from '../theme'
import { t, type Key } from '../i18n'
import { usePageFocus } from '../lib/usePageFocus'
import { usePageTitle } from '../lib/usePageTitle'
import { LanguagePicker } from './LanguagePicker'
import { SessionWarning } from './SessionWarning'

const STUDENT_MENU = [
  { to: '/', label: 'menu.dashboard' as Key, end: true },
  { to: '/timetable', label: 'menu.timetable' as Key },
  { to: '/courses', label: 'menu.myCourses' as Key },
  { to: '/enroll', label: 'menu.enroll' as Key },
  { to: '/attendance', label: 'menu.attendance' as Key },
  { to: '/transcript', label: 'menu.transcript' as Key },
  { to: '/messages', label: 'menu.messages' as Key },
]

const TEACHER_MENU = [
  { to: '/', label: 'menu.dashboard' as Key, end: true },
  { to: '/timetable', label: 'menu.timetable' as Key },
  { to: '/sections', label: 'menu.mySections' as Key },
  { to: '/exams', label: 'menu.examPapers' as Key },
  { to: '/ratings', label: 'menu.myRatings' as Key },
  { to: '/messages', label: 'menu.messages' as Key },
]

const ADMIN_MENU = [
  { to: '/', label: 'menu.dashboard' as Key, end: true },
  { to: '/admin/users', label: 'menu.users' as Key },
  { to: '/admin/courses', label: 'menu.courses' as Key },
  { to: '/admin/sections', label: 'menu.sections' as Key },
  { to: '/admin/timetable', label: 'menu.timetable' as Key },
  { to: '/admin/rooms', label: 'menu.rooms' as Key },
  { to: '/admin/semesters', label: 'menu.semesters' as Key },
  { to: '/admin/exams', label: 'menu.examPapers' as Key },
  { to: '/admin/import', label: 'menu.import' as Key },
  { to: '/admin/audit', label: 'menu.audit' as Key },
  { to: '/admin/email', label: 'menu.email' as Key },
  { to: '/admin/messages', label: 'menu.messageReports' as Key },
  { to: '/messages', label: 'menu.messages' as Key },
]

/** Office staff: the admin screens for students, courses, sections, timetable and rooms. */
const REGISTRAR_MENU = [
  { to: '/', label: 'menu.dashboard' as Key, end: true },
  { to: '/admin/users', label: 'menu.users' as Key },
  { to: '/admin/courses', label: 'menu.courses' as Key },
  { to: '/admin/sections', label: 'menu.sections' as Key },
  { to: '/admin/timetable', label: 'menu.timetable' as Key },
  { to: '/admin/rooms', label: 'menu.rooms' as Key },
  { to: '/admin/import', label: 'menu.import' as Key },
  { to: '/messages', label: 'menu.messages' as Key },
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
  const unread = useUnread().data?.count ?? 0
  const [open, setOpen] = useState(false)
  const [folded, setFolded] = useState(storedFolded)
  const [theme, setShownTheme] = useState<Theme>(currentTheme)
  const { pathname } = useLocation()
  const page = useRef<HTMLElement>(null)
  usePageTitle(page)
  usePageFocus(page)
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
      <a href="#page" className="skip-link" onClick={(e) => { e.preventDefault(); page.current?.focus() }}>{t('layout.skip')}</a>
      <aside className={['sidebar', open && 'open', folded && 'collapsed'].filter(Boolean).join(' ')}>
        <div className="sidebar-head">
          <span className="brand">Student LMS</span>
          <div className="head-icons">
            {/* Only while the menu itself is hidden (folded, or on a phone). */}
            {unread > 0 && <Link to="/messages" className="badge head-badge" aria-label={t('msg.unread', { n: unread })}>{unread}</Link>}
            <button type="button" className="icon-btn" onClick={switchTheme}
                    aria-label={t(nextTheme === 'dark' ? 'layout.toDark' : 'layout.toLight')}
                    title={t(nextTheme === 'dark' ? 'layout.toDark' : 'layout.toLight')}>
              <span aria-hidden="true">{theme === 'dark' ? '\u2600' : '\u263E'}</span>
            </button>
            <button type="button" className="icon-btn collapse-btn" onClick={fold} aria-expanded={!folded}
                    aria-controls="main-menu" aria-label={t(folded ? 'layout.showMenu' : 'layout.hideMenu')}
                    title={t(folded ? 'layout.showMenu' : 'layout.hideMenu')}>
              <span aria-hidden="true">{folded ? '\u00BB' : '\u00AB'}</span>
            </button>
            <button type="button" className="link menu-toggle" aria-expanded={open} aria-controls="main-menu"
                    onClick={() => setOpen(!open)}>
              {t(open ? 'layout.close' : 'layout.menu')}
            </button>
          </div>
        </div>
        <nav id="main-menu" aria-label={t('layout.mainMenu')} className="menu">
          {menu.map((item) => (
            <NavLink key={item.to} to={item.to} end={item.end}>
              {t(item.label)}
              {item.to === '/messages' && unread > 0 && (
                <> <span className="badge" aria-label={t('msg.unread', { n: unread })}>{unread}</span></>
              )}
            </NavLink>
          ))}
        </nav>
        <div className="who">
          <NavLink to="/account" className="who-name">
            {user?.firstName} {user?.lastName}
          </NavLink>
          <button type="button" className="link" onClick={logout}>
            {t('layout.logout')}
          </button>
          <LanguagePicker />
        </div>
      </aside>
      <main id="page" className="page" ref={page} tabIndex={-1}>
        <SessionWarning />
        <Outlet />
      </main>
    </div>
  )
}
