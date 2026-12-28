import { tokenStore } from '../api/client'
import type { Me, MyAssessment, MyEnrollment, OpenSection, TimetableEntry } from '../api/types'
import { fakeServer, ok, type Reply } from './fakeServer'

export const ali: Me = {
  id: 3, firstName: 'Ali', lastName: 'Valiyev', email: 'ali@uni.edu', role: 'STUDENT', studentId: 1, teacherId: null, mustChangePassword: false,
}

export const nigar = { id: 7, name: 'Nigar Huseynova' }

export const cs101: MyEnrollment = {
  enrollmentId: 1, courseSectionId: 1, courseCode: 'CS101', courseName: 'Intro to Programming', credits: 3,
  sectionCode: 'A', semester: 'Fall 2026', sectionStatus: 'ACTIVE', status: 'ACTIVE', enrollmentDate: '2026-09-01',
  finalGrade: null, letterGrade: null, teachers: [nigar], gradesSubmitted: false,
}

export const monday9: TimetableEntry = {
  scheduleId: 1, dayOfWeek: 'MONDAY', startTime: '09:00:00', endTime: '10:30:00', courseSectionId: 1,
  courseCode: 'CS101', courseName: 'Intro to Programming', sectionCode: 'A', semester: 'Fall 2026',
  building: 'Main Building', roomNumber: '101', teachers: [nigar],
}

export function assessment(id: number, title: string, extra: Partial<MyAssessment> = {}): MyAssessment {
  return {
    assessmentId: id, title, description: null, type: 'HOMEWORK', maxPoints: 100, weight: 20,
    dueDate: '2099-01-01T23:59:00', submission: null, ...extra,
  }
}

export function section(id: number, code: string, extra: Partial<OpenSection> = {}): OpenSection {
  return {
    courseSectionId: id, courseCode: code, courseName: `${code} course`, credits: 3, description: null,
    sectionCode: 'A', semesterId: 1, semester: 'Fall 2026', capacity: 30, enrolled: 5, seatsLeft: 25,
    myEnrollmentStatus: null, teachers: [nigar], classes: [], ...extra,
  }
}

/** A student's email choices while the LMS sends no email yet. */
export const emailOff = {
  emailEnabled: false,
  kinds: [
    { kind: 'ACCOUNT_CODE', label: 'Login codes for your account', on: true, canTurnOff: false },
    { kind: 'NEW_ASSESSMENT', label: 'A new assessment in one of your courses', on: true, canTurnOff: true },
    { kind: 'ABSENT', label: 'You were marked absent', on: true, canTurnOff: true },
  ],
}

/** A logged-in student plus the given routes. */
export function studentBackend(routes: Record<string, (body: unknown) => Reply>) {
  tokenStore.set('tok-1')
  return fakeServer({
    'GET /api/account/me': () => ok(ali),
    'GET /api/student/enrollments': () => ok([cs101]),
    'GET /api/student/schedule': () => ok([monday9]),
    'GET /api/messages/unread': () => ok({ count: 0 }),
    'GET /api/notifications/unread': () => ok({ count: 0 }),
    'GET /api/account/email-settings': () => ok(emailOff),
    'GET /api/student/waitlist': () => ok([]),
    'GET /api/student/exam-retakes': () => ok([]),
    'GET /api/student/announcements': () => ok([]),
    'GET /api/student/sections/open/semesters': () => ok([{ id: 1, name: 'Fall 2026', creditLimit: 19, credits: 3, yearOfStudy: 2 }]),
    ...routes,
  })
}
