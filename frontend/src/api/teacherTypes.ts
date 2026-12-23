import type { FileRef } from './types'

// Shapes of the teacher endpoints' JSON (see TeacherViews.java).

export interface ClassSlot {
  scheduleId: number
  dayOfWeek: string
  startTime: string
  endTime: string
  building: string
  roomNumber: string
}

/** A row of an uploaded score sheet: what saving it would do. */
export interface SheetRow {
  row: number
  universityNumber: string | null
  studentName: string | null
  outcome: 'NEW' | 'CHANGED' | 'SAME' | 'NO_SCORE' | 'NOT_IN_SECTION' | 'PROBLEM'
  message: string | null
  studentId: number | null
  /** null with a NEW grade: nothing was handed in. */
  submissionId: number | null
  version: number | null
  oldScore: number | null
  score: number | null
  feedback: string | null
}

export interface TeacherSection {
  courseSectionId: number
  courseCode: string
  courseName: string
  credits: number | null
  sectionCode: string
  semesterId: number
  semester: string
  semesterStart: string | null
  semesterEnd: string | null
  status: string | null
  myRole: string | null
  capacity: number | null
  activeStudents: number
  classes: ClassSlot[]
  /** Set once the final grades are submitted: the section is then locked until an admin reopens it. */
  gradesSubmittedAt: string | null
}

export interface SectionStudent {
  studentId: number
  enrollmentId: number
  firstName: string
  lastName: string
  email: string
  universityNumber: string | null
  status: string
  finalGrade: number | null
  letterGrade: string | null
  /** On the work graded so far, as a percentage; null before anything is graded. */
  gradeSoFar?: number | null
  gradeSoFarLetter?: string | null
  /** Classes marked absent and classes marked so far. */
  absent?: number
  marked?: number
  /** At or over the absence limit. */
  overAbsenceLimit?: boolean
}

export interface AssessmentSummary {
  assessmentId: number
  title: string
  description: string | null
  type: string | null
  maxPoints: number
  weight: number
  dueDate: string | null
  submitted: number
  /** Of the submitted work. */
  graded: number
  /** Grades of students who handed nothing in, such as for an exam on paper. */
  gradedWithoutWork: number
  version: number
}

export interface SectionAssessments {
  totalWeight: number
  weightLeft: number
  activeStudents: number
  assessments: AssessmentSummary[]
}

export interface SubmissionRow {
  studentId: number
  studentName: string
  universityNumber: string | null
  enrollmentStatus: string
  submissionId: number | null
  status: string | null
  submittedAt: string | null
  late: boolean
  textAnswer: string | null
  fileUrl: string | null
  score: number | null
  feedback: string | null
  files: FileRef[]
  version: number | null
}

export interface AssessmentSubmissions {
  courseSectionId: number
  courseCode: string
  sectionCode: string
  assessment: AssessmentSummary
  rows: SubmissionRow[]
}

export interface AttendanceRow {
  studentId: number
  studentName: string
  universityNumber: string | null
  status: string | null
  note: string | null
}

export interface ClassMeeting {
  scheduleId: number
  courseSectionId: number
  courseCode: string
  sectionCode: string
  date: string
  dayOfWeek: string
  startTime: string
  endTime: string
  students: AttendanceRow[]
}

export interface MyRatings {
  average: number | null
  count: number
  ratings: { rating: number; comment: string | null; courseCode: string; sectionCode: string; createdAt: string | null }[]
}

export interface ClassGrade {
  studentId: number
  studentName: string
  finalGrade: number | null
  letterGrade: string | null
}

export interface ExamPaper {
  examId: number
  courseSectionId: number
  courseCode: string
  teacherId: number
  examType: string
  fileUrl: string | null
  files: FileRef[]
  status: string
  adminComment: string | null
}

export interface MaterialInput {
  title: string
  description: string
  fileUrl: string
  materialType: string
  /** Files to add, and the ids of attached ones to delete. */
  files: File[]
  removeFiles: number[]
}

export interface AssessmentInput {
  title: string
  description: string
  type: string
  maxPoints: number
  weight: number
  /** "2026-10-15T23:59" or empty for none */
  dueDate: string
}
