import { api } from './client'
import type {
  Conversation, FinalGrade, LoginResponse, Material, Me, Message, MyAssessment, MyEnrollment, OpenSection,
  SectionAttendance, SubmissionResult, TimetableEntry, Transcript, UserSummary,
} from './types'

export const login = (email: string, password: string) =>
  api<LoginResponse>('/api/auth/login', { method: 'POST', body: { email, password } })

export const fetchMe = () => api<Me>('/api/account/me')

/** Other sessions end; the returned token replaces this one. currentPassword is not needed after a one-time code. */
export const changePassword = (currentPassword: string | null, newPassword: string) =>
  api<{ message: string; token: string }>('/api/account/password', { method: 'POST', body: { currentPassword, newPassword } })

// ---------- student ----------

export const fetchSchedule = () => api<TimetableEntry[]>('/api/student/schedule')
export const fetchEnrollments = () => api<MyEnrollment[]>('/api/student/enrollments')
export const fetchOpenSections = () => api<OpenSection[]>('/api/student/sections/open')
export const fetchAssessments = (sectionId: number) => api<MyAssessment[]>(`/api/student/assessments/${sectionId}`)
export const fetchMaterials = (sectionId: number) => api<Material[]>(`/api/student/materials/${sectionId}`)
export const fetchGrade = (sectionId: number) => api<FinalGrade>(`/api/student/grade/${sectionId}`)
export const fetchTranscript = () => api<Transcript>('/api/student/transcript')
export const fetchAttendance = () => api<SectionAttendance[]>('/api/student/attendance')

export const enroll = (courseSectionId: number) =>
  api<unknown>('/api/student/enroll', { method: 'POST', body: { courseSectionId } })

export const submitWork = (assessmentId: number, answer: { fileUrl?: string; textAnswer?: string }) =>
  api<SubmissionResult>('/api/student/submit', { method: 'POST', body: { assessmentId, ...answer } })

export const rateTeacher = (teacherId: number, courseSectionId: number, rating: number, comment: string) =>
  api<unknown>('/api/student/feedback', { method: 'POST', body: { teacherId, courseSectionId, rating, comment } })

// ---------- messages ----------

export const fetchConversations = () => api<Conversation[]>('/api/messages/conversations')
export const fetchMessages = (conversationId: number) =>
  api<Message[]>(`/api/messages/conversations/${conversationId}`)
export const sendMessage = (conversationId: number, messageText: string) =>
  api<Message>(`/api/messages/conversations/${conversationId}`, { method: 'POST', body: { messageText } })
export const startConversation = (recipientId: number) =>
  api<Conversation>('/api/messages/conversations', { method: 'POST', body: { recipientId } })
export const searchUsers = (query: string) =>
  api<UserSummary[]>(`/api/messages/users?query=${encodeURIComponent(query)}`)
