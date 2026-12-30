import { useLanguage } from './i18n'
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
import { SsoReturnPage } from './pages/SsoReturnPage'
import { MessagesPage } from './pages/MessagesPage'
import { TimetablePage } from './pages/TimetablePage'
import { StudyPlanPage } from './pages/StudyPlanPage'
import { AssistantPage } from './pages/AssistantPage'
import { TranscriptPage } from './pages/TranscriptPage'
import { MyTranscriptPrintPage, StudentTranscriptPrintPage } from './pages/TranscriptPrintPages'
import { AdminDashboard } from './pages/admin/AdminDashboard'
import { NotificationsPage } from './pages/NotificationsPage'
import { AdminExamsPage } from './pages/admin/AdminExamsPage'
import { AdminSectionPage } from './pages/admin/AdminSectionPage'
import { AdminTimetablePage } from './pages/admin/AdminTimetablePage'
import { AuditPage } from './pages/admin/AuditPage'
import { ImportPage } from './pages/admin/ImportPage'
import { EmailPage } from './pages/admin/EmailPage'
import { MessageReportsPage } from './pages/admin/MessageReportsPage'
import { CoursesPage as AdminCoursesPage } from './pages/admin/CoursesPage'
import { AdminStudentPage, AdminTeacherPage } from './pages/admin/PersonPages'
import { FailedPrerequisitesPage } from './pages/admin/FailedPrerequisitesPage'
import { ReadyToGraduatePage } from './pages/admin/ReadyToGraduatePage'
import { ProofOfStudyPage } from './pages/admin/ProofOfStudyPage'
import { DepartmentsPage } from './pages/admin/DepartmentsPage'
import { UniversityRulesPage } from './pages/admin/UniversityRulesPage'
import { RoomsPage } from './pages/admin/RoomsPage'
import { SectionsPage } from './pages/admin/SectionsPage'
import { SemestersPage } from './pages/admin/SemestersPage'
import { StudyPlansPage } from './pages/admin/StudyPlansPage'
import { UsersPage } from './pages/admin/UsersPage'
import { ExamsPage } from './pages/teacher/ExamsPage'
import { GradingPage } from './pages/teacher/GradingPage'
import { RatingsPage } from './pages/teacher/RatingsPage'
import { TeacherDashboard } from './pages/teacher/TeacherDashboard'
import { TeacherTimetablePage } from './pages/teacher/TeacherTimetablePage'
import { TeacherSectionPage } from './pages/teacher/TeacherSectionPage'
import { TeacherSectionsPage } from './pages/teacher/TeacherSectionsPage'

const student = (el: ReactNode) => <RequireAuth roles={['STUDENT']}>{el}</RequireAuth>
const teacher = (el: ReactNode) => <RequireAuth roles={['TEACHER']}>{el}</RequireAuth>
const adminOnly = (el: ReactNode) => <RequireAuth roles={['ADMIN']}>{el}</RequireAuth>
/** Admin screens the registrar uses too; their admin-only parts hide themselves (useIsAdmin). */
const office = (el: ReactNode) => <RequireAuth roles={['ADMIN', 'REGISTRAR']}>{el}</RequireAuth>

/** The home page depends on who is logged in. */
function Home() {
  const { user } = useAuth()
  if (user?.role === 'ADMIN' || user?.role === 'REGISTRAR') return <AdminDashboard />
  return user?.role === 'TEACHER' ? <TeacherDashboard /> : <DashboardPage />
}

function Timetable() {
  return useAuth().user?.role === 'TEACHER' ? <TeacherTimetablePage /> : <TimetablePage />
}

export default function App() {
  // A new language redraws every screen (keeping the login), so all texts change at once.
  const lang = useLanguage()
  return (
    <Routes key={lang}>
      <Route path="/login" element={<LoginPage />} />
      <Route path="/login/sso" element={<SsoReturnPage />} />
      <Route element={<RequireAuth><Layout /></RequireAuth>}>
        <Route index element={<Home />} />
        {/* students and teachers, each their own */}
        <Route path="timetable" element={<RequireAuth roles={['STUDENT', 'TEACHER']}><Timetable /></RequireAuth>} />
        {/* student */}
        <Route path="courses" element={student(<CoursesPage />)} />
        <Route path="courses/:sectionId" element={student(<CoursePage />)} />
        <Route path="enroll" element={student(<EnrollPage />)} />
        <Route path="study-plan" element={student(<StudyPlanPage />)} />
        <Route path="attendance" element={student(<AttendancePage />)} />
        <Route path="transcript" element={student(<TranscriptPage />)} />
        <Route path="assistant" element={student(<AssistantPage />)} />
        <Route path="transcript/print" element={student(<MyTranscriptPrintPage />)} />
        {/* teacher */}
        <Route path="sections" element={teacher(<TeacherSectionsPage />)} />
        <Route path="sections/:sectionId" element={teacher(<TeacherSectionPage />)} />
        <Route path="grading/:assessmentId" element={teacher(<GradingPage />)} />
        <Route path="exams" element={teacher(<ExamsPage />)} />
        <Route path="ratings" element={teacher(<RatingsPage />)} />
        {/* admin */}
        <Route path="admin/users" element={office(<UsersPage />)} />
        <Route path="admin/students/:studentId" element={office(<AdminStudentPage />)} />
        <Route path="admin/students/:studentId/transcript" element={office(<StudentTranscriptPrintPage />)} />
        <Route path="admin/students/:studentId/proof-of-study" element={office(<ProofOfStudyPage />)} />
        <Route path="admin/teachers/:teacherId" element={office(<AdminTeacherPage />)} />
        <Route path="admin/courses" element={office(<AdminCoursesPage />)} />
        <Route path="admin/failed-prerequisites" element={office(<FailedPrerequisitesPage />)} />
        <Route path="admin/ready-to-graduate" element={office(<ReadyToGraduatePage />)} />
        <Route path="admin/study-plans" element={office(<StudyPlansPage />)} />
        <Route path="admin/sections" element={office(<SectionsPage />)} />
        <Route path="admin/sections/:sectionId" element={office(<AdminSectionPage />)} />
        <Route path="admin/timetable" element={office(<AdminTimetablePage />)} />
        <Route path="admin/departments" element={office(<DepartmentsPage />)} />
        <Route path="admin/rules" element={office(<UniversityRulesPage />)} />
        <Route path="admin/rooms" element={office(<RoomsPage />)} />
        <Route path="admin/semesters" element={adminOnly(<SemestersPage />)} />
        <Route path="admin/exams" element={adminOnly(<AdminExamsPage />)} />
        <Route path="admin/audit" element={adminOnly(<AuditPage />)} />
        <Route path="admin/import" element={office(<ImportPage />)} />
        <Route path="admin/email" element={adminOnly(<EmailPage />)} />
        <Route path="admin/messages" element={adminOnly(<MessageReportsPage />)} />
        {/* everyone */}
        <Route path="messages" element={<MessagesPage />} />
        <Route path="messages/:conversationId" element={<MessagesPage />} />
        <Route path="notifications" element={<NotificationsPage />} />
        <Route path="account" element={<AccountPage />} />
      </Route>
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  )
}
