import { api, formOf } from './client'
import type {
  Announcement, Conversation, ExamRetake, FinalGrade, LoginResponse, Material, Me, Message, MessageSlice, MyAssessment, MyEnrollment, MyWaitlist, OpenSection, OpenSemester, Page, SectionAttendance, SubmissionResult, TaskLink, TimetableEntry, Transcript, UserSummary, StudyPlan,
} from './types'

export const login = (email: string, password: string) =>
  api<LoginResponse>('/api/auth/login', { method: 'POST', body: { email, password } })

export const fetchMe = () => api<Me>('/api/account/me')

/** The language this user's emails are written in: the one they use here. */
export const saveLanguage = (language: string) =>
  api<{ language: string }>('/api/account/language', { method: 'PUT', body: { language } })

/** Whether "Sign in with Microsoft" is offered, and whether passwords are for admins only. */
export const fetchSsoInfo = () => api<{ enabled: boolean; passwordsForAdminsOnly: boolean }>('/api/auth/sso')

/** Trades the single-use code from a Microsoft sign-in for a login token. */
export const exchangeSsoCode = (code: string) =>
  api<LoginResponse>('/api/auth/sso/exchange', { method: 'POST', body: { code } })

/** Other sessions end; the returned token replaces this one. currentPassword is not needed after a one-time code. */
export const changePassword = (currentPassword: string | null, newPassword: string) =>
  api<{ message: string; token: string }>('/api/account/password', { method: 'POST', body: { currentPassword, newPassword } })

// ---------- student ----------

export const fetchSchedule = () => api<TimetableEntry[]>('/api/student/schedule')
export const fetchEnrollments = () => api<MyEnrollment[]>('/api/student/enrollments')
/** q matches the course code or name; page counts from 0. */
export const fetchOpenSemesters = () => api<OpenSemester[]>('/api/student/sections/open/semesters')
export const fetchStudyPlan = () => api<StudyPlan>('/api/student/study-plan')
export interface OpenSectionFilter { q?: string; semesterId?: number | null; joinable?: boolean; page?: number }
export const fetchOpenSections = ({ q = '', semesterId = null, joinable = false, page = 0 }: OpenSectionFilter = {}) => {
  const params = new URLSearchParams()
  if (semesterId !== null) params.set('semesterId', String(semesterId))
  if (joinable) params.set('joinable', 'true')
  if (q) params.set('q', q)
  if (page > 0) params.set('page', String(page))
  const s = params.toString()
  return api<Page<OpenSection>>(`/api/student/sections/open${s ? `?${s}` : ''}`)
}
export const fetchAssessments = (sectionId: number) => api<MyAssessment[]>(`/api/student/assessments/${sectionId}`)
/** The newest of the last two weeks, across the student's current courses. */
export const fetchRecentAnnouncements = () => api<Announcement[]>('/api/student/announcements')
export const fetchAnnouncements = (sectionId: number) => api<Announcement[]>(`/api/student/announcements/${sectionId}`)
export const fetchMaterials = (sectionId: number) => api<Material[]>(`/api/student/materials/${sectionId}`)
export const fetchGrade = (sectionId: number) => api<FinalGrade>(`/api/student/grade/${sectionId}`)
export const fetchMyRetakes = () => api<ExamRetake[]>('/api/student/exam-retakes')
export const fetchTranscript = () => api<Transcript>('/api/student/transcript')
export const fetchAttendance = () => api<SectionAttendance[]>('/api/student/attendance')

/** "Stay logged in": a new token for this session, valid for the full time again. */
export const renewSession = () => api<{ token: string }>('/api/account/session', { method: 'POST' })

export const enroll = (courseSectionId: number) =>
  api<unknown>('/api/student/enroll', { method: 'POST', body: { courseSectionId } })

/** Until the drop deadline: takes the student out of the section. Joining again goes through an admin. */
export const joinWaitlist = (courseSectionId: number) =>
  api<{ courseSectionId: number; position: number; waiting: number }>('/api/student/waitlist', { method: 'POST', body: { courseSectionId } })

export const fetchMyWaitlists = () => api<MyWaitlist[]>('/api/student/waitlist')

export const leaveWaitlist = (courseSectionId: number) =>
  api<void>(`/api/student/waitlist/${courseSectionId}`, { method: 'DELETE' })

export const dropCourse = (courseSectionId: number) =>
  api<void>('/api/student/drop', { method: 'POST', body: { courseSectionId } })

export const submitWork = (assessmentId: number, answer: { fileUrl?: string; textAnswer?: string }, files: File[] = []) => {
  const body = { assessmentId, ...answer }
  return api<SubmissionResult>('/api/student/submit', { method: 'POST', body: files.length > 0 ? formOf(body, files) : body })
}

/** Replaces the answer and link, takes away the files in removeFiles and adds the others. */
export const replaceWork = (submissionId: number, answer: { fileUrl?: string; textAnswer?: string },
  files: File[], removeFiles: number[], version: number | null) => {
  const body = { ...answer, version, removeFiles }
  return api<SubmissionResult>(`/api/student/submissions/${submissionId}`, { method: 'PUT', body: files.length > 0 ? formOf(body, files) : body })
}

export const rateTeacher = (teacherId: number, courseSectionId: number, rating: number, comment: string) =>
  api<unknown>('/api/student/feedback', { method: 'POST', body: { teacherId, courseSectionId, rating, comment } })

// ---------- messages ----------

/** Most recent activity first; page counts from 0. */
/** How many messages wait to be read, in all conversations. */
export const fetchUnread = () => api<{ count: number }>('/api/messages/unread')
export const fetchConversations = (page = 0) =>
  api<Page<Conversation>>(`/api/messages/conversations${page > 0 ? `?page=${page}` : ''}`)
/** The newest messages, or with before the ones just before that message id. */
export const fetchMessages = (conversationId: number, before?: number) =>
  api<MessageSlice>(`/api/messages/conversations/${conversationId}${before ? `?before=${before}` : ''}`)
export const sendMessage = (conversationId: number, messageText: string, assessmentId?: number | null) =>
  api<Message>(`/api/messages/conversations/${conversationId}`, {
    method: 'POST', body: assessmentId ? { messageText, assessmentId } : { messageText },
  })
/** The tasks you can link in this conversation (a student with a teacher of theirs, or the other way round). */
export const fetchLinkableTasks = (conversationId: number) =>
  api<TaskLink[]>(`/api/messages/conversations/${conversationId}/tasks`)
/** Your own message, within 15 minutes of sending it. */
export const editMessage = (messageId: number, text: string) =>
  api<Message>(`/api/messages/${messageId}`, { method: 'PUT', body: { text } })
export const deleteMessage = (messageId: number) =>
  api<Message>(`/api/messages/${messageId}`, { method: 'DELETE' })
/** Someone else's message, to the admins; the reason is optional. */
export const reportMessage = (messageId: number, reason: string) =>
  api<Message>(`/api/messages/${messageId}/report`, { method: 'POST', body: { text: reason } })
export const startConversation = (recipientId: number) =>
  api<Conversation>('/api/messages/conversations', { method: 'POST', body: { recipientId } })
export const searchUsers = (query: string) =>
  api<UserSummary[]>(`/api/messages/users?query=${encodeURIComponent(query)}`)
