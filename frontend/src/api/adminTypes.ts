// Shapes of the admin endpoints' JSON (see AdminViews.java and the admin DTOs).
import type { Page, Role, TeacherRef } from './types'

export interface AdminUser {
  id: number
  firstName: string
  lastName: string
  email: string
  role: Role
  active: boolean
  universityNumber: string | null
  studentId: number | null
  teacherId: number | null
}

export interface AcademicYear { id: number; name: string; startDate: string | null; endDate: string | null; semesters: number; version: number }
export interface Semester {
  id: number
  name: string
  academicYear: string | null
  startDate: string | null
  endDate: string | null
  academicYearId: number | null
  /** Send it back with an edit: a save based on an older version is refused. */
  version: number
  /** The semester's own last day for students to drop a course; null: the default. */
  dropDeadline?: string | null
  /** The last day that applies, own or default (14 days after the start); null: none. */
  dropUntil?: string | null
  /** The most credits a student may take in it; null: no limit. */
  creditLimit?: number | null
}
/** A program and the credits of its study plan (0: none yet). */
export interface Program { id: number; code: string | null; name: string; credits: number }
export interface Department { id: number; code: string | null; name: string; version: number }
export interface Specialization { id: number; code: string | null; name: string; departmentId: number; departmentCode: string; version: number }
export interface Course {
  id: number
  courseCode: string
  courseName: string
  description: string | null
  credits: number | null
  departmentId: number
  departmentCode: string
  /** Send it back with an edit: a save based on an older version is refused. */
  version: number
  /** Codes of the courses to pass first. */
  prerequisites?: string[]
}
export interface FailedPrerequisite {
  enrollmentId: number; studentId: number; studentName: string; email: string
  courseSectionId: number; courseCode: string; courseName: string; sectionCode: string; semester: string
  /** letterGrade null: they left it without a final grade. */
  missing: { courseCode: string; courseName: string; letterGrade: string | null }[]
}
export interface Graduate {
  studentId: number; studentName: string; email: string; specializationName: string; admissionYear: number | null; credits: number
  /** Courses they are still in, whose grades are not submitted. */
  unfinished: number
}
export interface Prerequisite { courseId: number; courseCode: string; courseName: string }
export interface Section {
  id: number
  courseId: number
  courseCode: string
  courseName: string
  semesterId: number
  semester: string
  sectionCode: string
  status: string | null
  capacity: number | null
  enrolled: number
  teachers: TeacherRef[]
  gradesSubmittedAt: string | null
  /** Send it back with an edit: a save based on an older version is refused. */
  version: number
}
export interface Building { id: number; name: string; address: string | null; version: number }
export interface Classroom {
  id: number
  buildingId: number
  building: string
  roomNumber: string
  capacity: number | null
  roomType: string | null
  /** Send it back with an edit: a save based on an older version is refused. */
  version: number
}
export interface Schedule {
  id: number
  courseSectionId: number
  courseCode: string
  sectionCode: string
  semester: string
  dayOfWeek: string
  startTime: string
  endTime: string
  classroomId: number
  building: string
  roomNumber: string
  teachers: TeacherRef[]
  /** Send it back with an edit: a save based on an older version is refused. */
  version: number
}
/** A student on a section's waitlist; position 1 is next. */
export interface Waiting {
  position: number
  studentId: number
  name: string
  universityNumber: string | null
  email: string
  joinedAt: string
}
export interface Enrollment {
  id: number
  studentId: number
  userId: number
  studentName: string
  email: string
  status: string
  enrollmentDate: string | null
  finalGrade: number | null
  letterGrade: string | null
}
export interface StudentDetail {
  studentId: number
  firstName: string
  lastName: string
  email: string
  universityNumber: string | null
  specializationName: string | null
  departmentName: string | null
  admissionYear: number | null
  yearOfStudy: number | null
  currentGpa: number | null
  /** ACTIVE, ON_LEAVE, GRADUATED or WITHDRAWN. */
  status: string | null
  graduationYear?: number | null
  /** False once the account has moved to another role. */
  studentAccount?: boolean
  /** For the proof of study; null when the server has none set. */
  universityName?: string | null
}
export interface TeacherInfo {
  teacherId: number
  firstName: string
  lastName: string
  email: string
  departmentName: string | null
  specializationName: string | null
  academicTitle: string | null
  officeNumber: string | null
}
export interface TeacherRating { feedbackId: number; rating: number; comment: string | null; sectionCode: string | null }

/** One audit log entry. details is usually { before: {...}, after: {...} } plus other facts. */
export interface AuditEntry {
  id: number
  at: string
  actorUserId: number | null
  actorEmail: string | null
  actorRole: string | null
  action: string
  entityType: string
  entityId: number | null
  sectionId: number | null
  section: string | null
  subjectUserId: number | null
  subjectName: string | null
  details: Record<string, unknown> | null
  reason: string | null
}
export type AuditPage = Page<AuditEntry>

/** GET /api/admin/dashboard: counts, and the first few sections that need attention. */
export interface Dashboard {
  activeStudents: number
  activeTeachers: number
  sections: number
  withoutTeacher: Section[]
  withoutTeacherCount: number
  nearlyFull: Section[]
  nearlyFullCount: number
  /** Students in a course who failed or left one it requires. */
  failedPrerequisiteCount?: number
  /** Active students who have passed everything in their study plan. */
  readyToGraduateCount?: number
}

/** GET /api/admin/users/{id} */
export interface UserAccount { id: number; firstName: string; lastName: string; email: string; role: string; active: boolean }
export interface AuditFilter { sectionId: number | null; userId: number | null; action: string; from: string; to: string; page: number }
