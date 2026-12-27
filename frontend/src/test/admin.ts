import { tokenStore } from '../api/client'
import type { AcademicYear, AdminUser, Schedule, Section, Semester } from '../api/adminTypes'
import type { Me } from '../api/types'
import { fakeServer, ok, type Reply } from './fakeServer'

export const adminMe: Me = {
  id: 1, firstName: 'System', lastName: 'Admin', email: 'admin@uni.edu', role: 'ADMIN', studentId: null, teacherId: null, mustChangePassword: false,
}

export const year: AcademicYear = { id: 1, name: '2026-2027', startDate: '2026-09-01', endDate: '2027-06-30', semesters: 1, version: 0 }
export const fall: Semester = { id: 1, name: 'Fall 2026', academicYear: '2026-2027', startDate: '2026-09-01', endDate: '2027-01-15', academicYearId: 1, version: 0 }
export const spring: Semester = { id: 2, name: 'Spring 2027', academicYear: '2026-2027', startDate: '2027-02-01', endDate: '2027-06-15', academicYearId: 1, version: 0 }

export const users: AdminUser[] = [
  { id: 1, firstName: 'System', lastName: 'Admin', email: 'admin@uni.edu', role: 'ADMIN', active: true, universityNumber: null, studentId: null, teacherId: null },
  { id: 2, firstName: 'Nigar', lastName: 'Huseynova', email: 'nigar@uni.edu', role: 'TEACHER', active: true, universityNumber: null, studentId: null, teacherId: 1 },
  { id: 3, firstName: 'Ali', lastName: 'Valiyev', email: 'ali@uni.edu', role: 'STUDENT', active: true, universityNumber: '2026-0001', studentId: 1, teacherId: null },
]

export function section(id: number, extra: Partial<Section> = {}): Section {
  return { id, courseId: 1, courseCode: 'CS101', courseName: 'Intro to Programming', semesterId: 1, semester: 'Fall 2026',
           sectionCode: 'A', status: 'ACTIVE', capacity: 30, enrolled: 1, teachers: [{ id: 1, name: 'Nigar Huseynova' }], gradesSubmittedAt: null, version: 0, ...extra }
}

export function slot(id: number, extra: Partial<Schedule> = {}): Schedule {
  return { id, courseSectionId: 1, courseCode: 'CS101', sectionCode: 'A', semester: 'Fall 2026', dayOfWeek: 'MONDAY',
           startTime: '09:00:00', endTime: '10:30:00', classroomId: 1, building: 'Main', roomNumber: '101',
           teachers: [{ id: 1, name: 'Nigar Huseynova' }], version: 0, ...extra }
}

/** A logged-in admin plus the given routes. */
export function adminBackend(routes: Record<string, (body: unknown) => Reply>) {
  tokenStore.set('tok-1')
  return fakeServer({
    'GET /api/account/me': () => ok(adminMe),
    'GET /api/admin/semesters': () => ok([spring, fall]),
    'GET /api/admin/email/counts': () => ok({ emailEnabled: false, waiting: 0, failed: 0, sentLastDay: 0 }),
    'GET /api/messages/unread': () => ok({ count: 0 }),
    'GET /api/notifications/unread': () => ok({ count: 0 }),
    'GET /api/account/email-settings': () => ok({ emailEnabled: false, kinds: [] }),
    'GET /api/admin/course-sections/1/waitlist': () => ok([]),
    'GET /api/admin/course-sections/1/exam-retakes': () => ok([]),
    'GET /api/admin/course-sections/2/exam-retakes': () => ok([]),
    'GET /api/admin/course-sections/2/waitlist': () => ok([]),
    ...routes,
  })
}
