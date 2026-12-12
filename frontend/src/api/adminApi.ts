import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from './client'
import type {
  AcademicYear, AdminUser, AuditFilter, AuditPage, Building, Classroom, Course, Department, Enrollment, Schedule, Section, Semester,
  Specialization, StudentDetail, TeacherInfo, TeacherRating,
} from './adminTypes'
import type { ExamPaper } from './teacherTypes'
import type { Transcript } from './types'

const A = '/api/admin'

/** Builds "?a=1&b=x" from the values that are set. */
function query(params: Record<string, string | number | null | undefined>): string {
  const q = new URLSearchParams()
  for (const [k, v] of Object.entries(params)) if (v !== null && v !== undefined && v !== '') q.set(k, String(v))
  const s = q.toString()
  return s ? `?${s}` : ''
}

// ---------- reads ----------
// Every admin query key starts with 'a', so one invalidation after a write refreshes all admin screens.

const useRead = <T,>(key: unknown[], path: string, enabled = true) =>
  useQuery({ queryKey: ['a', ...key], queryFn: () => api<T>(path), enabled })

export const useUsers = (role: string, q: string) => useRead<AdminUser[]>(['users', role, q], `${A}/users${query({ role, q })}`)
export const useAcademicYears = () => useRead<AcademicYear[]>(['years'], `${A}/academic-years`)
export const useSemesters = () => useRead<Semester[]>(['semesters'], `${A}/semesters`)
export const useDepartments = () => useRead<Department[]>(['departments'], `${A}/departments`)
export const useSpecializations = () => useRead<Specialization[]>(['specializations'], `${A}/specializations`)
export const useCourses = () => useRead<Course[]>(['courses'], `${A}/courses`)
export const useSections = (semesterId?: number | null, courseId?: number | null) =>
  useRead<Section[]>(['sections', semesterId ?? null, courseId ?? null], `${A}/course-sections${query({ semesterId, courseId })}`)
export const useBuildings = () => useRead<Building[]>(['buildings'], `${A}/buildings`)
export const useClassrooms = () => useRead<Classroom[]>(['classrooms'], `${A}/classrooms`)
export const useSchedules = (semesterId?: number | null, courseSectionId?: number | null) =>
  useRead<Schedule[]>(['schedules', semesterId ?? null, courseSectionId ?? null],
    `${A}/class-schedules${query({ semesterId, courseSectionId })}`, semesterId !== undefined || courseSectionId !== undefined)
export const useEnrollments = (sectionId: number) => useRead<Enrollment[]>(['enrollments', sectionId], `${A}/course-sections/${sectionId}/enrollments`)
export const useTeachers = () => useRead<TeacherInfo[]>(['teachers'], `${A}/teachers`)
export const useStudent = (id: number) => useRead<StudentDetail>(['student', id], `${A}/students/${id}`)
export const useStudentTranscript = (id: number) => useRead<Transcript>(['transcript', id], `${A}/students/${id}/transcript`)
export const useTeacherRatings = (id: number) => useRead<TeacherRating[]>(['ratings', id], `${A}/teachers/${id}/feedback`)
export const useAdminExams = () => useRead<ExamPaper[]>(['exams'], `${A}/exams`)
export const AUDIT_PAGE_SIZE = 50
export const useAudit = (f: AuditFilter) =>
  useRead<AuditPage>(['audit', f], `${A}/audit${query({ ...f, size: AUDIT_PAGE_SIZE })}`)

// ---------- writes ----------

/** "/api/admin" plus a path, for writes. */
export const admin = (path: string) => `${A}${path}`

/**
 * Sends one write (paths are full, e.g. admin('/courses') or '/api/students/register') and refreshes every
 * admin list afterwards, also when it fails: the data may have moved on.
 */
export function useWrite<V>(request: (v: V) => { method: 'POST' | 'PUT' | 'DELETE'; path: string; body?: unknown }) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (v: V) => {
      const r = request(v)
      return api<unknown>(r.path, { method: r.method, body: r.body })
    },
    onSettled: () => queryClient.invalidateQueries({ queryKey: ['a'] }),
  })
}

/** Text fields: trimmed, and empty means "not given". */
export const opt = (s: string): string | null => (s.trim() === '' ? null : s.trim())
/** Number fields: empty means "not given". */
export const optNum = (s: string): number | null => (s.trim() === '' ? null : Number(s))
