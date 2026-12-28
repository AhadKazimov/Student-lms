// Shapes of the backend's JSON responses used by the app.

export type Role = 'ADMIN' | 'REGISTRAR' | 'TEACHER' | 'STUDENT'

export interface LoginResponse {
  token: string
  email: string
  role: Role
  /** Logged in with a one-time code (or a starting password): a new password must be chosen first. */
  mustChangePassword: boolean
}

/** GET /api/account/me */
export interface Me {
  id: number
  firstName: string
  lastName: string
  email: string
  role: Role
  studentId: number | null
  teacherId: number | null
  /** For students: only ACTIVE ones can enroll. */
  studentStatus?: string | null
  /** Until a new password is chosen, nothing else can be used. */
  mustChangePassword: boolean
  /** en, az or ru: the language they last used here, which their emails are written in. */
  language?: string
}

// Times come as "09:00:00", dates as "2026-09-07", date-times as "2026-10-15T23:59:00" (server local time).
// Decimal numbers (grades, weights) come as JSON numbers.

export interface TeacherRef {
  id: number
  name: string
}

/** GET /api/student/schedule */
export interface TimetableEntry {
  scheduleId: number
  dayOfWeek: string
  startTime: string
  endTime: string
  courseSectionId: number
  courseCode: string
  courseName: string
  sectionCode: string
  semester: string
  /** The class meets weekly between these days; null when the semester has no dates. */
  semesterStart?: string | null
  semesterEnd?: string | null
  building: string
  roomNumber: string
  teachers: TeacherRef[]
}

/** GET /api/student/enrollments */
export interface MyEnrollment {
  enrollmentId: number
  courseSectionId: number
  courseCode: string
  courseName: string
  credits: number | null
  sectionCode: string
  semester: string
  sectionStatus: string | null
  status: string
  enrollmentDate: string | null
  finalGrade: number | null
  letterGrade: string | null
  teachers: TeacherRef[]
  /** The final grade is only filled in once the teacher has submitted it. */
  gradesSubmitted: boolean
  /** The last day to drop it yourself ("2026-09-15"); null: no deadline. */
  dropUntil?: string | null
  /** Whether you can drop it yourself today. */
  canDrop?: boolean
}

export interface ClassTime {
  dayOfWeek: string
  startTime: string
  endTime: string
  building: string
  roomNumber: string
}

/** GET /api/student/sections/open */
export interface OpenSection {
  courseSectionId: number
  courseCode: string
  courseName: string
  credits: number | null
  description: string | null
  sectionCode: string
  semesterId: number
  semester: string
  capacity: number | null
  enrolled: number
  seatsLeft: number | null
  myEnrollmentStatus: string | null
  teachers: TeacherRef[]
  classes: ClassTime[]
  /** The last day a student who joins can drop it themselves; null: no deadline. */
  dropUntil?: string | null
  /** How many students wait for a seat. */
  waitlistLength?: number
  /** This student's place in the waitlist (1 is next); null: not waiting. */
  myWaitlistPosition?: number | null
  /** The student's section of the same course this semester, when it is another one: they cannot join this one. */
  inOtherSection?: string | null
  /** What the student's study plan says about the course. */
  suggestion?: 'PLANNED' | 'REPEAT' | 'ELECTIVE' | 'LATER' | 'OTHER'
  /** The elective list(s) of the plan the course is on. */
  electiveList?: string | null
  /** The best submitted grade so far; canRepeat false: C or better, so it cannot be taken again. */
  lastGrade?: string | null
  canRepeat?: boolean
  /** Courses to pass first; met: passed, or being taken in an earlier semester. */
  prerequisites?: { courseCode: string; courseName: string; met: boolean }[]
  /** It would take the student over the semester's credit limit. */
  overCreditLimit?: boolean
}

/** creditLimit: the most credits a student may take in it (null: no limit); credits: what this one takes now;
 * yearOfStudy: the year this student will be in then. */
export interface OpenSemester { id: number; name: string; creditLimit?: number | null; credits?: number; yearOfStudy?: number | null }

export type Season = 'FALL' | 'SPRING' | 'SUMMER'
export type PlanProgress = 'PASSED' | 'TAKING' | 'FAILED' | 'TODO'
export interface PlanCourse {
  courseId: number
  courseCode: string
  courseName: string
  credits: number | null
  status: PlanProgress | null
  letterGrade: string | null
  semester: string | null
  /** Codes of the courses to pass first. */
  prerequisites?: string[]
}
/** A course, or a choice from a list (listName set); course is then what the student chose, once they have. */
export interface PlanItem {
  id: number
  listId: number | null
  listName: string | null
  credits: number
  course: PlanCourse | null
  status: PlanProgress | null
}
export interface PlanTerm { year: number; season: Season; credits: number; current: boolean; items: PlanItem[] }
export interface CourseList { id: number; name: string; courses: PlanCourse[] }
/** A program's study plan; statuses are null when it is shown without a student. */
export interface StudyPlan {
  programId: number
  programCode: string | null
  programName: string
  totalCredits: number
  earnedCredits: number
  takingCredits: number
  terms: PlanTerm[]
  lists: CourseList[]
  others: PlanCourse[]
  /** The year the student is in now; null when unknown or without a student. */
  yearOfStudy?: number | null
}

/** A waitlist the student is in; position 1 is next. */
export interface MyWaitlist {
  courseSectionId: number
  courseCode: string
  courseName: string
  sectionCode: string
  semester: string
  position: number
  waiting: number
}

/** A file of a submission, a material or an exam paper; its content is at /api/files/{id}. */
export interface FileRef {
  id: number
  name: string
  size: number
}

export interface MySubmission {
  submissionId: number
  status: string
  submittedAt: string | null
  late: boolean
  score: number | null
  feedback: string | null
  fileUrl: string | null
  textAnswer: string | null
  files: FileRef[]
  version: number | null
  /** Until the due date, and while it is not graded. */
  canChange: boolean
}

/** GET /api/student/assessments/{sectionId} */
export interface MyAssessment {
  assessmentId: number
  title: string
  description: string | null
  type: string | null
  maxPoints: number | null
  weight: number | null
  dueDate: string | null
  submission: MySubmission | null
}

/** An announcement to a section, for its students and its teachers. */
export interface Announcement {
  announcementId: number
  courseSectionId: number
  courseCode: string
  sectionCode: string
  title: string
  text: string
  teacherName: string
  createdAt: string
  editedAt: string | null
  /** Send it back when editing. */
  version: number
}

/** GET /api/student/materials/{sectionId} */
export interface Material {
  materialId: number
  title: string
  description: string | null
  fileUrl: string | null
  materialType: string | null
  files: FileRef[]
  courseSectionCode: string
  /** Only in a teacher's own list: send it back when editing. */
  version?: number | null
}

export interface GradeLine {
  title: string
  type: string | null
  score: number | null
  maxPoints: number | null
  weight: number | null
  contribution: number | null
  status: string | null
  /** The score is from an exam retake. */
  retake?: boolean
}

/** GET /api/student/grade/{sectionId} */
export interface FinalGrade {
  studentId: number
  courseSectionId: number
  /** Counts work not graded yet as 0: low mid-term however well the student does. */
  finalGrade: number | null
  letterGrade: string | null
  /** The grade on the work graded so far, in percent; null while nothing is graded. */
  gradedPercent?: number | null
  gradedLetter?: string | null
  breakdown: GradeLine[]
}

/** Taking only the final exam of a failed course again. While score is null it waits for the teacher. */
export interface ExamRetake {
  enrollmentId: number
  studentId: number
  studentName: string
  courseSectionId: number
  courseCode: string
  courseName: string
  assessment: string
  maxPoints: number | null
  examAt: string
  place: string
  /** The least that passes the course. */
  scoreToPass: number | null
  score: number | null
  /** The final grade before the retake, once it is graded. */
  previousGrade: number | null
  previousLetter: string | null
  finalGrade: number | null
  letterGrade: string | null
}

/** GET /api/student/transcript */
export interface Transcript {
  studentId: number
  /** Whose it is, for the printed transcript. universityName: null when the server has none set. */
  studentName?: string | null
  universityNumber?: string | null
  specializationName?: string | null
  departmentName?: string | null
  admissionYear?: number | null
  status?: string | null
  graduationYear?: number | null
  universityName?: string | null
  cumulativeGpa: number | null
  totalCreditsCompleted: number | null
  courses: {
    courseCode: string
    courseName: string
    credits: number | null
    sectionCode: string
    semester: string | null
    finalGrade: number | null
    letterGrade: string | null
    /** False when a better attempt at the same course counts instead. */
    counted: boolean
    /** Set when an exam retake was graded: the final grade before it. */
    gradeBeforeRetake?: number | null
    letterBeforeRetake?: string | null
  }[]
}

export interface AttendanceRecord {
  date: string
  dayOfWeek: string
  startTime: string
  endTime: string
  status: string
  note: string | null
}

/** GET /api/student/attendance */
export interface SectionAttendance {
  courseSectionId: number
  courseCode: string
  courseName: string
  sectionCode: string
  present: number
  late: number
  excused: number
  absent: number
  total: number
  attendanceRate: number | null
  /** Absences at or over the limit: warnPercent of the marked classes, once enough are marked. */
  overAbsenceLimit?: boolean
  warnPercent?: number
  records: AttendanceRecord[]
}

/** POST /api/student/submit */
export interface SubmissionResult {
  submissionId: number
  assessmentTitle: string
  status: string
  late: boolean
}

export interface Conversation {
  conversationId: number
  otherUserId: number
  otherUserName: string
  otherUserRole: string
  lastMessage: string | null
  lastMessageAt: string | null
  unreadCount: number
  createdAt: string | null
}

export interface Message {
  messageId: number
  conversationId: number
  senderId: number
  senderName: string
  messageText: string | null
  fileUrl: string | null
  sentAt: string
  isRead: boolean | null
  editedAt: string | null
  /** The text was deleted by its sender, or removed by an admin (removedByAdmin). */
  deleted: boolean
  removedByAdmin: boolean
  /** Your own message: until when you can still edit or delete it; null once you cannot. */
  editableUntil: string | null
  reportedByMe: boolean
  task: TaskLink | null
}

/**
 * An assessment linked in a message, as you see it. openPath: where it opens for you (null: nowhere).
 * The student fields are about whose work it is; submissionStatus null means nothing handed in.
 */
export interface TaskLink {
  assessmentId: number
  title: string
  type: string | null
  courseSectionId: number
  courseCode: string
  sectionCode: string
  dueDate: string | null
  studentId: number | null
  studentName: string | null
  submissionStatus: string | null
  submittedAt: string | null
  openPath: string | null
}

export interface UserSummary {
  userId: number
  fullName: string
  email: string
  role: string
}

/** One page of a longer list; page counts from 0. Every paged endpoint answers in this shape. */
export interface Page<T> {
  items: T[]
  page: number
  size: number
  total: number
}

/** GET /api/messages/conversations/{id}: some messages, oldest first, and whether older ones exist. */
export interface MessageSlice {
  items: Message[]
  hasOlder: boolean
}
