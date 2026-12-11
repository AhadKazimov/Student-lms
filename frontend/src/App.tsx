import type { ReactNode } from 'react'
import { Navigate, Route, Routes } from 'react-router'
import { RequireAuth } from './auth/RequireAuth'
import { useAuth } from './auth/useAuth'
import { Layout } from './components/Layout'
import { AccountPage } from './pages/AccountPage'
import { AttendancePage } from './pages/AttendancePage'
import { CoursePage } from './pages/CoursePage'
import { CoursesPage } from './pages/CoursesPage'
import { DashboardPage } from './pages/DashboardPage'
import { EnrollPage } from './pages/EnrollPage'
import { LoginPage } from './pages/LoginPage'
import { MessagesPage } from './pages/MessagesPage'
import { NotYetPage } from './pages/NotYetPage'
import { TimetablePage } from './pages/TimetablePage'
import { TranscriptPage } from './pages/TranscriptPage'
import { ExamsPage } from './pages/teacher/ExamsPage'
import { GradingPage } from './pages/teacher/GradingPage'
import { RatingsPage } from './pages/teacher/RatingsPage'
import { TeacherDashboard } from './pages/teacher/TeacherDashboard'
import { TeacherSectionPage } from './pages/teacher/TeacherSectionPage'
import { TeacherSectionsPage } from './pages/teacher/TeacherSectionsPage'

const student = (el: ReactNode) => <RequireAuth roles={['STUDENT']}>{el}</RequireAuth>
const teacher = (el: ReactNode) => <RequireAuth roles={['TEACHER']}>{el}</RequireAuth>

/** The home page depends on who is logged in. */
function Home() {
  const { user } = useAuth()
  return user?.role === 'TEACHER' ? <TeacherDashboard /> : <DashboardPage />
}

export default function App() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route path="/not-yet" element={<RequireAuth><NotYetPage /></RequireAuth>} />
      <Route element={<RequireAuth roles={['STUDENT', 'TEACHER']}><Layout /></RequireAuth>}>
        <Route index element={<Home />} />
        {/* student */}
        <Route path="timetable" element={student(<TimetablePage />)} />
        <Route path="courses" element={student(<CoursesPage />)} />
        <Route path="courses/:sectionId" element={student(<CoursePage />)} />
        <Route path="enroll" element={student(<EnrollPage />)} />
        <Route path="attendance" element={student(<AttendancePage />)} />
        <Route path="transcript" element={student(<TranscriptPage />)} />
        {/* teacher */}
        <Route path="sections" element={teacher(<TeacherSectionsPage />)} />
        <Route path="sections/:sectionId" element={teacher(<TeacherSectionPage />)} />
        <Route path="grading/:assessmentId" element={teacher(<GradingPage />)} />
        <Route path="exams" element={teacher(<ExamsPage />)} />
        <Route path="ratings" element={teacher(<RatingsPage />)} />
        {/* both */}
        <Route path="messages" element={<MessagesPage />} />
        <Route path="messages/:conversationId" element={<MessagesPage />} />
        <Route path="account" element={<AccountPage />} />
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  )
}
