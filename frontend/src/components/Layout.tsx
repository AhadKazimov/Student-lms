import {
  Bell, BookOpen, Building2, CalendarDays, CalendarRange, ChevronLeft, ChevronRight, CirclePlus, CircleUser, ClipboardCheck,
  FileText, Flag, GraduationCap, History, Landmark, Layers, LayoutDashboard, ListChecks, LogOut, Mail, Menu, MessageSquare,
  Moon, ScrollText, Star, Sun, Upload, Users, X,
} from 'lucide-react'
import { useRef, useState } from 'react'
import { Link, NavLink, Outlet, useLocation } from 'react-router'
import { useUnreadNotifications } from '../api/notificationsApi'
import { useUnread } from '../api/queries'
import { useAuth } from '../auth/useAuth'
import { currentTheme, setTheme, type Theme } from '../theme'
import { t, type Key } from '../i18n'
import { apiDay, clockTime, dayName, shortDate } from '../lib/format'
import { useNow } from '../lib/useNow'
import { usePageFocus } from '../lib/usePageFocus'
import { usePageTitle } from '../lib/usePageTitle'
import { AssistantChat } from './AssistantChat'
import { LanguagePicker } from './LanguagePicker'
import { SessionWarning } from './SessionWarning'

const STUDENT_MENU = [
  { to: '/', icon: LayoutDashboard, label: 'menu.dashboard' as Key, end: true },
  { to: '/timetable', icon: CalendarDays, label: 'menu.timetable' as Key },
  { to: '/courses', icon: BookOpen, label: 'menu.myCourses' as Key },
  { to: '/enroll', icon: CirclePlus, label: 'menu.enroll' as Key },
  { to: '/study-plan', icon: ListChecks, label: 'menu.studyPlan' as Key },
  { to: '/attendance', icon: ClipboardCheck, label: 'menu.attendance' as Key },
  { to: '/transcript', icon: GraduationCap, label: 'menu.transcript' as Key },
  { to: '/messages', icon: MessageSquare, label: 'menu.messages' as Key },
]

const TEACHER_MENU = [
  { to: '/', icon: LayoutDashboard, label: 'menu.dashboard' as Key, end: true },
  { to: '/timetable', icon: CalendarDays, label: 'menu.timetable' as Key },
  { to: '/sections', icon: BookOpen, label: 'menu.mySections' as Key },
  { to: '/exams', icon: FileText, label: 'menu.examPapers' as Key },
  { to: '/ratings', icon: Star, label: 'menu.myRatings' as Key },
  { to: '/messages', icon: MessageSquare, label: 'menu.messages' as Key },
]

const ADMIN_MENU = [
  { to: '/', icon: LayoutDashboard, label: 'menu.dashboard' as Key, end: true },
  { to: '/admin/users', icon: Users, label: 'menu.users' as Key },
  { to: '/admin/departments', icon: Landmark, label: 'menu.departments' as Key },
  { to: '/admin/courses', icon: BookOpen, label: 'menu.courses' as Key },
  { to: '/admin/study-plans', icon: ListChecks, label: 'menu.studyPlans' as Key },
  { to: '/admin/sections', icon: Layers, label: 'menu.sections' as Key },
  { to: '/admin/timetable', icon: CalendarDays, label: 'menu.timetable' as Key },
  { to: '/admin/rooms', icon: Building2, label: 'menu.rooms' as Key },
  { to: '/admin/rules', icon: ScrollText, label: 'menu.rules' as Key },
  { to: '/admin/semesters', icon: CalendarRange, label: 'menu.semesters' as Key },
  { to: '/admin/exams', icon: FileText, label: 'menu.examPapers' as Key },
  { to: '/admin/import', icon: Upload, label: 'menu.import' as Key },
  { to: '/admin/audit', icon: History, label: 'menu.audit' as Key },
  { to: '/admin/email', icon: Mail, label: 'menu.email' as Key },
  { to: '/admin/messages', icon: Flag, label: 'menu.messageReports' as Key },
  { to: '/messages', icon: MessageSquare, label: 'menu.messages' as Key },
]

/** Office staff: the admin screens for students, courses, sections, timetable and rooms. */
const REGISTRAR_MENU = [
  { to: '/', icon: LayoutDashboard, label: 'menu.dashboard' as Key, end: true },
  { to: '/admin/users', icon: Users, label: 'menu.users' as Key },
  { to: '/admin/departments', icon: Landmark, label: 'menu.departments' as Key },
  { to: '/admin/courses', icon: BookOpen, label: 'menu.courses' as Key },
  { to: '/admin/study-plans', icon: ListChecks, label: 'menu.studyPlans' as Key },
  { to: '/admin/sections', icon: Layers, label: 'menu.sections' as Key },
  { to: '/admin/timetable', icon: CalendarDays, label: 'menu.timetable' as Key },
  { to: '/admin/rooms', icon: Building2, label: 'menu.rooms' as Key },
  { to: '/admin/rules', icon: ScrollText, label: 'menu.rules' as Key },
  { to: '/admin/import', icon: Upload, label: 'menu.import' as Key },
  { to: '/messages', icon: MessageSquare, label: 'menu.messages' as Key },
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

/** The date and time in the top bar, in the chosen language. */
function Clock() {
  const now = useNow()
  return (
    <span className="clock">
      <span>{clockTime(now)}</span>
      <span className="clock-date">
        <CalendarDays size={15} aria-hidden="true" />
        {dayName(apiDay(now))}, {shortDate(now)}
      </span>
    </span>
  )
}

/**
 * A black bar at the top (where the user is, the date, colors, language, account and Log out), the menu for the
 * user's role down the left side, and the current page beside it. The round button on the menu's edge folds it to its
 * icons (kept in this browser). On a narrow screen the menu is hidden until the Menu button in the bar opens it.
 */
export function Layout() {
  const { user, logout } = useAuth()
  const menu = MENUS[user?.role ?? 'STUDENT']
  const unread = useUnread().data?.count ?? 0
  const news = useUnreadNotifications().data?.count ?? 0
  const [open, setOpen] = useState(false)
  const [folded, setFolded] = useState(storedFolded)
  const [theme, setShownTheme] = useState<Theme>(currentTheme)
  const { pathname } = useLocation()
  const page = useRef<HTMLElement>(null)
  usePageTitle(page)
  usePageFocus(page)
  // Going to another page closes the opened menu again.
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

  const here = menu.find((item) => (item.to === '/' ? pathname === '/' : pathname === item.to || pathname.startsWith(`${item.to}/`)))
  const HereIcon = here?.icon ?? CircleUser
  const themeLabel = t(nextTheme === 'dark' ? 'layout.toDark' : 'layout.toLight')
  const ThemeIcon = nextTheme === 'dark' ? Moon : Sun

  return (
    <div className={user?.role === 'STUDENT' ? 'shell with-assistant' : 'shell'}>
      <a href="#page" className="skip-link" onClick={(e) => { e.preventDefault(); page.current?.focus() }}>{t('layout.skip')}</a>
      <header className="topbar">
        <button type="button" className="icon-btn menu-toggle" aria-expanded={open} aria-controls="main-menu"
                aria-label={t(open ? 'layout.close' : 'layout.menu')} onClick={() => setOpen(!open)}>
          {open ? <X size={20} aria-hidden="true" /> : <Menu size={20} aria-hidden="true" />}
        </button>
        {/* The page's own heading says this too: here it is only for the eye. */}
        {here && <span className="here" aria-hidden="true"><HereIcon size={18} /> <span data-text={t(here.label)} /></span>}
        <div className="top-tools">
          <Clock />
          {/* Only while the menu itself is hidden, on a phone. */}
          {unread > 0 && <Link to="/messages" className="badge head-badge" aria-label={t('msg.unread', { n: unread })}>{unread}</Link>}
          <NavLink to="/notifications" className="icon-btn bell" title={t('notif.title')}
                   aria-label={news > 0 ? t('notif.bell', { n: news }) : t('notif.title')}>
            <Bell size={18} aria-hidden="true" />
            {news > 0 && <span className="badge" aria-hidden="true">{news > 99 ? '99+' : news}</span>}
          </NavLink>
          <LanguagePicker />
          <button type="button" className="icon-btn" onClick={switchTheme} aria-label={themeLabel} title={themeLabel}>
            <ThemeIcon size={18} aria-hidden="true" />
          </button>
          <NavLink to="/account" className="who-name">
            <span className="avatar" aria-hidden="true" data-text={`${user?.firstName?.charAt(0) ?? ''}${user?.lastName?.charAt(0) ?? ''}`} />
            <span className="who-text">{user?.firstName} {user?.lastName}</span>
          </NavLink>
          <button type="button" className="icon-btn" onClick={logout} aria-label={t('layout.logout')} title={t('layout.logout')}>
            <LogOut size={18} aria-hidden="true" />
          </button>
        </div>
      </header>
      <aside className={['sidebar', open && 'open', folded && 'collapsed'].filter(Boolean).join(' ')}>
        <div className="brand">
          <img src="/favicon.svg" alt="" width="32" height="32" />
          <span className="brand-text">Student LMS</span>
        </div>
        <button type="button" className="fold-btn" onClick={fold} aria-expanded={!folded}
                aria-controls="main-menu" aria-label={t(folded ? 'layout.showMenu' : 'layout.hideMenu')}
                title={t(folded ? 'layout.showMenu' : 'layout.hideMenu')}>
          {folded ? <ChevronRight size={16} aria-hidden="true" /> : <ChevronLeft size={16} aria-hidden="true" />}
        </button>
        <nav id="main-menu" aria-label={t('layout.mainMenu')} className="menu">
          {menu.map((item) => (
            <NavLink key={item.to} to={item.to} end={'end' in item} title={folded ? t(item.label) : undefined}>
              <item.icon size={18} aria-hidden="true" />
              <span className="menu-text">{t(item.label)}</span>
              {item.to === '/messages' && unread > 0 && (
                <> <span className="badge" aria-label={t('msg.unread', { n: unread })}>{unread}</span></>
              )}
            </NavLink>
          ))}
        </nav>
      </aside>
      <main id="page" className="page" ref={page} tabIndex={-1}>
        <SessionWarning />
        <Outlet />
      </main>
      {user?.role === 'STUDENT' && <AssistantChat />}
    </div>
  )
}
