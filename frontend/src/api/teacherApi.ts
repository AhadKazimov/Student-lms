import { useQuery } from '@tanstack/react-query'
import { api, formOf } from './client'
import type {
  AssessmentInput, AssessmentSubmissions, ClassGrade, ClassMeeting, ExamPaper, MaterialInput, MyRatings,
  SectionAssessments, SectionStudent, SheetRow, TeacherSection,
} from './teacherTypes'
import type { Announcement, ExamRetake, Material } from './types'

const T = '/api/teacher'

// ---------- reads ----------

export const fetchTeacherSections = () => api<TeacherSection[]>(`${T}/sections`)
export const fetchSectionStudents = (id: number) => api<SectionStudent[]>(`${T}/sections/${id}/students`)
export const fetchSectionAssessments = (id: number) => api<SectionAssessments>(`${T}/sections/${id}/assessments`)
export const fetchSectionMaterials = (id: number) => api<Material[]>(`${T}/sections/${id}/materials`)
export const fetchSectionAnnouncements = (id: number) => api<Announcement[]>(`${T}/sections/${id}/announcements`)
export const fetchSubmissions = (assessmentId: number) =>
  api<AssessmentSubmissions>(`${T}/assessments/${assessmentId}/submissions`)
export const fetchClassMeeting = (scheduleId: number, date: string) =>
  api<ClassMeeting>(`${T}/attendance?scheduleId=${scheduleId}&date=${encodeURIComponent(date)}`)
export const fetchRatings = () => api<MyRatings>(`${T}/feedback`)
export const fetchExams = () => api<ExamPaper[]>(`${T}/exams`)

// ---------- writes ----------

const assessmentBody = (a: AssessmentInput) => ({
  title: a.title.trim(),
  description: a.description.trim() || null,
  type: a.type,
  maxPoints: a.maxPoints,
  weight: a.weight,
  dueDate: a.dueDate || null,
})

export const createAssessment = (courseSectionId: number, a: AssessmentInput) =>
  api<unknown>(`${T}/assessments`, { method: 'POST', body: { courseSectionId, ...assessmentBody(a) } })
/** `version` is the one the edit started from: a save based on an older version is refused. */
export const updateAssessment = (id: number, a: AssessmentInput, version: number) =>
  api<unknown>(`${T}/assessments/${id}`, { method: 'PUT', body: { ...assessmentBody(a), version } })
export const deleteAssessment = (id: number) => api<unknown>(`${T}/assessments/${id}`, { method: 'DELETE' })

export const createAnnouncement = (courseSectionId: number, a: { title: string; text: string }) =>
  api<Announcement>(`${T}/announcements`, { method: 'POST', body: { courseSectionId, title: a.title.trim(), text: a.text.trim() } })
export const updateAnnouncement = (id: number, a: { title: string; text: string }, version: number) =>
  api<Announcement>(`${T}/announcements/${id}`, { method: 'PUT', body: { title: a.title.trim(), text: a.text.trim(), version } })
export const deleteAnnouncement = (id: number) => api<void>(`${T}/announcements/${id}`, { method: 'DELETE' })

/** Says what each row of the file would do; saves nothing. */
export const checkScores = (assessmentId: number, file: File) => {
  const form = new FormData()
  form.append('file', file)
  return api<{ rows: SheetRow[] }>(`${T}/assessments/${assessmentId}/scores/check`, { method: 'POST', body: form })
}
/** Saves the scores as checked: all of them, or none when one was graded since. */
export const saveScores = (assessmentId: number, rows: SheetRow[]) =>
  api<{ saved: number }>(`${T}/assessments/${assessmentId}/scores`, {
    method: 'POST',
    body: { scores: rows.map(({ studentId, submissionId, score, feedback, version }) => ({ studentId, submissionId, score, feedback, version })) },
  })

const materialBody = (m: MaterialInput) => ({
  title: m.title.trim(),
  description: m.description.trim() || null,
  fileUrl: m.fileUrl.trim() || null,
  materialType: m.materialType.trim() || null,
})

export const createMaterial = (courseSectionId: number, m: MaterialInput) => {
  const body = { courseSectionId, ...materialBody(m) }
  return api<unknown>(`${T}/materials`, { method: 'POST', body: m.files.length > 0 ? formOf(body, m.files) : body })
}
export const updateMaterial = (id: number, m: MaterialInput, version: number | null | undefined) => {
  const body = { ...materialBody(m), version }
  const changed = m.files.length > 0 || m.removeFiles.length > 0
  return api<unknown>(`${T}/materials/${id}`, {
    method: 'PUT', body: changed ? formOf({ ...body, removeFiles: m.removeFiles }, m.files) : body,
  })
}
export const deleteMaterial = (id: number) => api<unknown>(`${T}/materials/${id}`, { method: 'DELETE' })

/** Answers with the work's new version, for the next change from the same screen. */
export const gradeSubmission = (submissionId: number, score: number, feedback: string, version: number | null) =>
  api<{ submissionId: number; version: number | null }>(`${T}/grade`, { method: 'POST', body: { submissionId, score, feedback: feedback.trim() || null, version } })
/** For a student who handed nothing in, such as for an exam on paper. */
export const gradeWithoutWork = (assessmentId: number, studentId: number, score: number, feedback: string) =>
  api<{ submissionId: number; version: number | null }>(`${T}/grade`, { method: 'POST', body: { assessmentId, studentId, score, feedback: feedback.trim() || null } })
/** Only for a grade given with nothing handed in. */
export const removeGrade = (submissionId: number, version: number | null) =>
  api<unknown>(`${T}/grade/${submissionId}?version=${version ?? ''}`, { method: 'DELETE' })

export const markAttendance = (scheduleId: number, studentId: number, date: string, status: string, note: string) =>
  api<string>(`${T}/attendance`, { method: 'POST', body: { scheduleId, studentId, date, status, note: note.trim() || null } })

export const calculateGrades = (sectionId: number) =>
  api<ClassGrade[]>(`${T}/sections/${sectionId}/calculate-grades`, { method: 'POST' })

export const submitGrades = (sectionId: number) =>
  api<{ courseSectionId: number; submittedAt: string; grades: ClassGrade[] }>(
    `${T}/sections/${sectionId}/submit-grades`, { method: 'POST' })

/** Once: the final grade follows from it, and only an admin can take it away. */
export const scoreRetake = (enrollmentId: number, score: number) =>
  api<ExamRetake>(`${T}/enrollments/${enrollmentId}/exam-retake/score`, { method: 'POST', body: { score } })

export const submitExam = (courseSectionId: number, examType: string, fileUrl: string, files: File[]) => {
  const body = { courseSectionId, examType, fileUrl: fileUrl.trim() || null }
  return api<ExamPaper>(`${T}/exams`, { method: 'POST', body: files.length > 0 ? formOf(body, files) : body })
}

// ---------- hooks ----------

export const tkeys = {
  sections: ['t-sections'] as const,
  retakes: (id: number) => ['t-retakes', id] as const,
  students: (id: number) => ['t-students', id] as const,
  assessments: (id: number) => ['t-assessments', id] as const,
  announcements: (id: number) => ['t-announcements', id] as const,
  materials: (id: number) => ['t-materials', id] as const,
  submissions: (id: number) => ['t-submissions', id] as const,
  meeting: (scheduleId: number, date: string) => ['t-meeting', scheduleId, date] as const,
  ratings: ['t-ratings'] as const,
  exams: ['t-exams'] as const,
}

export const useTeacherSections = () => useQuery({ queryKey: tkeys.sections, queryFn: fetchTeacherSections })
export const useSectionStudents = (id: number) =>
  useQuery({ queryKey: tkeys.students(id), queryFn: () => fetchSectionStudents(id) })
export const useSectionRetakes = (id: number) =>
  useQuery({ queryKey: tkeys.retakes(id), queryFn: () => api<ExamRetake[]>(`${T}/sections/${id}/exam-retakes`) })
export const useSectionAssessments = (id: number) =>
  useQuery({ queryKey: tkeys.assessments(id), queryFn: () => fetchSectionAssessments(id) })
export const useSectionAnnouncements = (id: number) =>
  useQuery({ queryKey: tkeys.announcements(id), queryFn: () => fetchSectionAnnouncements(id) })
export const useSectionMaterials = (id: number) =>
  useQuery({ queryKey: tkeys.materials(id), queryFn: () => fetchSectionMaterials(id) })
export const useSubmissions = (id: number) =>
  useQuery({ queryKey: tkeys.submissions(id), queryFn: () => fetchSubmissions(id) })
export const useClassMeeting = (scheduleId: number | null, date: string | null) =>
  useQuery({
    queryKey: tkeys.meeting(scheduleId ?? 0, date ?? ''),
    queryFn: () => fetchClassMeeting(scheduleId!, date!),
    enabled: scheduleId !== null && !!date,
  })
export const useRatings = () => useQuery({ queryKey: tkeys.ratings, queryFn: fetchRatings })
export const useExams = () => useQuery({ queryKey: tkeys.exams, queryFn: fetchExams })
