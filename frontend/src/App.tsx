import { Navigate, Route, Routes } from 'react-router'
import { RequireAuth } from './auth/RequireAuth'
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

export default function App() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route path="/not-yet" element={<RequireAuth><NotYetPage /></RequireAuth>} />
      <Route element={<RequireAuth roles={['STUDENT']}><Layout /></RequireAuth>}>
        <Route index element={<DashboardPage />} />
        <Route path="timetable" element={<TimetablePage />} />
        <Route path="courses" element={<CoursesPage />} />
        <Route path="courses/:sectionId" element={<CoursePage />} />
        <Route path="enroll" element={<EnrollPage />} />
        <Route path="attendance" element={<AttendancePage />} />
        <Route path="transcript" element={<TranscriptPage />} />
        <Route path="messages" element={<MessagesPage />} />
        <Route path="messages/:conversationId" element={<MessagesPage />} />
        <Route path="account" element={<AccountPage />} />
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  )
}
