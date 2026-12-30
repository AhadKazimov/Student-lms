import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from './client'
import { t } from '../i18n'
import { label } from '../lib/format'
import type {
  AcademicYear, AdminUser, AuditFilter, AuditPage, Building, Classroom, Course, Dashboard, Department, Enrollment, FailedPrerequisite, Graduate, Prerequisite, Program, Schedule, Section,
  Semester, Specialization, StudentDetail, TeacherInfo, TeacherRating, UserAccount,
} from './adminTypes'
import type { Waiting } from './adminTypes'
import type { ExamPaper } from './teacherTypes'
import type { ExamRetake, MyEnrollment, Page, StudyPlan, Transcript } from './types'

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

/** page counts from 0 and is left out of the address when 0. */
const pageParam = (page: number) => (page > 0 ? page : null)

export const useUsers = (role: string, q: string, page = 0) =>
  useRead<Page<AdminUser>>(['users', role, q, page], `${A}/users${query({ role, q, page: pageParam(page) })}`)
export const useUser = (id: number | null) => useRead<UserAccount>(['user', id], `${A}/users/${id}`, id != null)
export const useAcademicYears = () => useRead<AcademicYear[]>(['years'], `${A}/academic-years`)
export const useSemesters = () => useRead<Semester[]>(['semesters'], `${A}/semesters`)
export interface UniversityRules { text: string; updatedAt: string | null; version: number }
export const useUniversityRules = () => useRead<UniversityRules>(['university-rules'], `${A}/university-rules`)
export const useDepartments = () => useRead<Department[]>(['departments'], `${A}/departments`)
export const useSpecializations = () => useRead<Specialization[]>(['specializations'], `${A}/specializations`)
export const useCourses = (q = '', page = 0) =>
  useRead<Page<Course>>(['courses', q, page], `${A}/courses${query({ q, page: pageParam(page) })}`)

export const useExamRetakes = (sectionId: number) =>
  useRead<ExamRetake[]>(['exam-retakes', sectionId], `${A}/course-sections/${sectionId}/exam-retakes`)
export const useReadyToGraduate = (page = 0) =>
  useRead<Page<Graduate>>(['ready-to-graduate', page], `${A}/students/ready-to-graduate${query({ page: pageParam(page) })}`)
export const useFailedPrerequisites = (page = 0) =>
  useRead<Page<FailedPrerequisite>>(['failed-prerequisites', page], `${A}/enrollments/failed-prerequisites${query({ page: pageParam(page) })}`)
export const usePrerequisites = (courseId: number) =>
  useRead<Prerequisite[]>(['prerequisites', courseId], `${A}/courses/${courseId}/prerequisites`)

/** Every filter is optional; q matches the course code or name, or "CS101-A". */
export interface SectionFilter { semesterId?: number | null; teacherId?: number | null; q?: string; page?: number; size?: number }
export const useSections = (f: SectionFilter = {}) =>
  useRead<Page<Section>>(['sections', f], `${A}/course-sections${query({
    semesterId: f.semesterId, teacherId: f.teacherId, q: f.q, page: pageParam(f.page ?? 0), size: f.size,
  })}`)
export const useSection = (id: number | null) => useRead<Section>(['section', id], `${A}/course-sections/${id}`, id != null)
export const useDashboard = (semesterId: number | null, enabled: boolean) =>
  useRead<Dashboard>(['dashboard', semesterId], `${A}/dashboard${query({ semesterId })}`, enabled)
export const useBuildings = () => useRead<Building[]>(['buildings'], `${A}/buildings`)
export const useClassrooms = () => useRead<Classroom[]>(['classrooms'], `${A}/classrooms`)
export const useSchedules = (semesterId?: number | null, courseSectionId?: number | null) =>
  useRead<Schedule[]>(['schedules', semesterId ?? null, courseSectionId ?? null],
    `${A}/class-schedules${query({ semesterId, courseSectionId })}`, semesterId !== undefined || courseSectionId !== undefined)
export const useWaitlist = (sectionId: number) =>
  useRead<Waiting[]>(['waitlist', sectionId], `${A}/course-sections/${sectionId}/waitlist`)
export const useEnrollments = (sectionId: number, page = 0) =>
  useRead<Page<Enrollment>>(['enrollments', sectionId, page], `${A}/course-sections/${sectionId}/enrollments${query({ page: pageParam(page) })}`)

/** How many matches a search picker shows. */
export const PICK_SIZE = 10
export type OptionKind = 'user' | 'student' | 'course' | 'section'
export interface Option { id: number; label: string; detail?: string }
/** The matches for a search picker: people, courses or sections (sections optionally of one semester). */
export function useOptions(kind: OptionKind, q: string, semesterId?: number | null) {
  const path = kind === 'user' ? `${A}/users${query({ q, size: PICK_SIZE })}`
    : kind === 'student' ? `${A}/users${query({ role: 'STUDENT', q, size: PICK_SIZE })}`
    : kind === 'course' ? `${A}/courses${query({ q, size: PICK_SIZE })}`
    : `${A}/course-sections${query({ semesterId, q, size: PICK_SIZE })}`
  return useQuery({
    queryKey: ['a', 'options', kind, q, semesterId ?? null],
    queryFn: async (): Promise<Option[]> => {
      const page = await api<Page<AdminUser | Course | Section>>(path)
      return page.items.map((x) => toOption(kind, x))
    },
    enabled: q.trim().length > 0,
  })
}

function toOption(kind: OptionKind, x: AdminUser | Course | Section): Option {
  if (kind === 'user') { const u = x as AdminUser; return { id: u.id, label: `${u.firstName} ${u.lastName}`, detail: `${u.email} · ${label(u.role).toLowerCase()}` } }
  if (kind === 'student') { const u = x as AdminUser; return { id: u.studentId!, label: `${u.firstName} ${u.lastName}`, detail: [u.universityNumber, u.email].filter(Boolean).join(' · ') } }
  if (kind === 'course') { const c = x as Course; return { id: c.id, label: `${c.courseCode} ${c.courseName}` } }
  const s = x as Section
  return { id: s.id, label: `${s.courseCode} ${t('common.sectionCode', { code: s.sectionCode })}`, detail: s.semester }
}
export const useTeachers = () => useRead<TeacherInfo[]>(['teachers'], `${A}/teachers`)
export const useStudent = (id: number) => useRead<StudentDetail>(['student', id], `${A}/students/${id}`)
export const useStudentPlan = (id: number) => useRead<StudyPlan>(['student-plan', id], `${A}/students/${id}/study-plan`)
export const usePrograms = () => useRead<Program[]>(['programs'], `${A}/study-plans`)
export const useProgramPlan = (id: number) => useRead<StudyPlan>(['program-plan', id], `${A}/study-plans/${id}`)
export const useStudentTranscript = (id: number) => useRead<Transcript>(['transcript', id], `${A}/students/${id}/transcript`)
export const useStudentEnrollments = (id: number) => useRead<MyEnrollment[]>(['student-enrollments', id], `${A}/students/${id}/enrollments`)
export const useTeacherRatings = (id: number, enabled = true) =>
  useRead<TeacherRating[]>(['ratings', id], `${A}/teachers/${id}/feedback`, enabled)
export const useAdminExams = (enabled = true) => useRead<ExamPaper[]>(['exams'], `${A}/exams`, enabled)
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
