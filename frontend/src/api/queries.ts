import { useQuery } from '@tanstack/react-query'
import {
  fetchAnnouncements, fetchAssessments, fetchAttendance, fetchEnrollments, fetchGrade, fetchMaterials, fetchOpenSections,
  fetchOpenSemesters, type OpenSectionFilter,
  fetchMyRetakes, fetchMyWaitlists, fetchRecentAnnouncements, fetchSchedule, fetchStudyPlan, fetchTranscript, fetchUnread,
} from './endpoints'

// One hook per API read, so every screen shares the same cache keys.

export const keys = {
  schedule: ['schedule'] as const,
  enrollments: ['enrollments'] as const,
  openSections: ['open-sections'] as const,
  waitlists: ['waitlists'] as const,
  retakes: ['exam-retakes'] as const,
  openSemesters: ['open-semesters'] as const,
  studyPlan: ['study-plan'] as const,
  assessments: (id: number) => ['assessments', id] as const,
  announcements: ['announcements'] as const,
  materials: (id: number) => ['materials', id] as const,
  grade: (id: number) => ['grade', id] as const,
  transcript: ['transcript'] as const,
  attendance: ['attendance'] as const,
  conversations: ['conversations'] as const,
  messages: (id: number) => ['messages', id] as const,
}

/** Checked every 30 seconds; under the conversations key, so reading a conversation refreshes it too. */
export const useUnread = () =>
  useQuery({ queryKey: [...keys.conversations, 'unread'], queryFn: fetchUnread, refetchInterval: 30_000 })
export const useSchedule = () => useQuery({ queryKey: keys.schedule, queryFn: fetchSchedule })
export const useMyWaitlists = () => useQuery({ queryKey: keys.waitlists, queryFn: fetchMyWaitlists })
export const useMyRetakes = () => useQuery({ queryKey: keys.retakes, queryFn: fetchMyRetakes })
export const useEnrollments = () => useQuery({ queryKey: keys.enrollments, queryFn: fetchEnrollments })
export const useOpenSections = (filter: OpenSectionFilter = {}) =>
  useQuery({ queryKey: [...keys.openSections, filter], queryFn: () => fetchOpenSections(filter) })
export const useOpenSemesters = () => useQuery({ queryKey: keys.openSemesters, queryFn: fetchOpenSemesters })
export const useStudyPlan = () => useQuery({ queryKey: keys.studyPlan, queryFn: fetchStudyPlan })
export const useAssessments = (id: number) =>
  useQuery({ queryKey: keys.assessments(id), queryFn: () => fetchAssessments(id) })
export const useRecentAnnouncements = () =>
  useQuery({ queryKey: [...keys.announcements, 'recent'], queryFn: fetchRecentAnnouncements })
export const useAnnouncements = (id: number) =>
  useQuery({ queryKey: [...keys.announcements, id], queryFn: () => fetchAnnouncements(id) })
export const useMaterials = (id: number) => useQuery({ queryKey: keys.materials(id), queryFn: () => fetchMaterials(id) })
export const useGrade = (id: number) => useQuery({ queryKey: keys.grade(id), queryFn: () => fetchGrade(id) })
export const useTranscript = () => useQuery({ queryKey: keys.transcript, queryFn: fetchTranscript })
export const useAttendance = () => useQuery({ queryKey: keys.attendance, queryFn: fetchAttendance })
