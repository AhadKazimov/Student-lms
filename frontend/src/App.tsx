import { Navigate, Route, Routes } from 'react-router'
import { RequireAuth } from './auth/RequireAuth'
import { Layout } from './components/Layout'
import { ComingSoonPage } from './pages/ComingSoonPage'
import { DashboardPage } from './pages/DashboardPage'
import { LoginPage } from './pages/LoginPage'
import { NotYetPage } from './pages/NotYetPage'

const PLANNED = [
  { path: 'timetable', title: 'Timetable' },
  { path: 'courses', title: 'My courses' },
  { path: 'enroll', title: 'Enroll' },
  { path: 'attendance', title: 'Attendance' },
  { path: 'transcript', title: 'Transcript' },
  { path: 'messages', title: 'Messages' },
  { path: 'account', title: 'Account' },
]

export default function App() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route path="/not-yet" element={<RequireAuth><NotYetPage /></RequireAuth>} />
      <Route element={<RequireAuth roles={['STUDENT']}><Layout /></RequireAuth>}>
        <Route index element={<DashboardPage />} />
        {PLANNED.map((p) => (
          <Route key={p.path} path={p.path} element={<ComingSoonPage title={p.title} />} />
        ))}
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  )
}
