import { tokenStore } from '../api/client'
import type { AssessmentSummary, ClassMeeting, SectionAssessments, SubmissionRow, TeacherSection } from '../api/teacherTypes'
import type { Me } from '../api/types'
import { fakeServer, ok, type Reply } from './fakeServer'

export const nigarMe: Me = {
  id: 2, firstName: 'Nigar', lastName: 'Huseynova', email: 'nigar@uni.edu', role: 'TEACHER', studentId: null, teacherId: 1, mustChangePassword: false,
}

export const cs101Section: TeacherSection = {
  courseSectionId: 1, courseCode: 'CS101', courseName: 'Intro to Programming', credits: 3, sectionCode: 'A',
  semesterId: 1, semester: 'Fall 2026', semesterStart: '2026-09-01', semesterEnd: '2027-01-15', status: 'ACTIVE',
  myRole: 'PRIMARY', capacity: 30, activeStudents: 2,
  classes: [{ scheduleId: 1, dayOfWeek: 'MONDAY', startTime: '09:00:00', endTime: '10:30:00', building: 'Main', roomNumber: '101' }],
  gradesSubmittedAt: null,
}

export function summary(id: number, title: string, extra: Partial<AssessmentSummary> = {}): AssessmentSummary {
  return { assessmentId: id, title, description: null, type: 'HOMEWORK', maxPoints: 100, weight: 30, dueDate: null,
           submitted: 0, graded: 0, gradedWithoutWork: 0, version: 0, ...extra }
}

export function assessments(list: AssessmentSummary[]): SectionAssessments {
  const total = list.reduce((s, a) => s + a.weight, 0)
  return { totalWeight: total, weightLeft: Math.max(0, 100 - total), activeStudents: 2, assessments: list }
}

export function row(studentId: number, name: string, extra: Partial<SubmissionRow> = {}): SubmissionRow {
  return { studentId, studentName: name, universityNumber: `2026-000${studentId}`, enrollmentStatus: 'ACTIVE',
           submissionId: null, status: null, submittedAt: null, late: false, textAnswer: null, fileUrl: null, files: [],
           score: null, feedback: null, version: null, ...extra }
}

export function meeting(date: string, marks: Record<number, string | null> = {}): ClassMeeting {
  return {
    scheduleId: 1, courseSectionId: 1, courseCode: 'CS101', sectionCode: 'A', date, dayOfWeek: 'MONDAY',
    startTime: '09:00:00', endTime: '10:30:00',
    students: [
      { studentId: 1, studentName: 'Ali Valiyev', universityNumber: '2026-0001', status: marks[1] ?? null, note: null },
      { studentId: 2, studentName: 'Leyla Mammadova', universityNumber: '2026-0002', status: marks[2] ?? null, note: null },
    ],
  }
}

/** A logged-in teacher plus the given routes. */
export function teacherBackend(routes: Record<string, (body: unknown) => Reply>) {
  tokenStore.set('tok-1')
  return fakeServer({
    'GET /api/account/me': () => ok(nigarMe),
    'GET /api/teacher/sections': () => ok([cs101Section]),
    'GET /api/messages/unread': () => ok({ count: 0 }),
    'GET /api/notifications/unread': () => ok({ count: 0 }),
    'GET /api/account/email-settings': () => ok({ emailEnabled: false, kinds: [] }),
    ...routes,
  })
}
