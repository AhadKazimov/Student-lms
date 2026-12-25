import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { ExamRetake } from '../api/types'
import { adminBackend, section } from '../test/admin'
import { ok, paged } from '../test/fakeServer'
import { renderApp } from '../test/renderApp'
import { studentBackend } from '../test/student'
import { cs101Section, teacherBackend } from '../test/teacher'

const retake = (extra: Partial<ExamRetake> = {}): ExamRetake => ({
  enrollmentId: 7, studentId: 1, studentName: 'Ali Valiyev', courseSectionId: 1, courseCode: 'CS101', courseName: 'Intro to Programming',
  assessment: 'Final exam', maxPoints: 100, examAt: '2027-02-01T10:00:00', place: 'Room 101', scoreToPass: 45, score: null,
  previousGrade: null, previousLetter: null, finalGrade: 50, letterGrade: 'F', ...extra,
})

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date(2027, 1, 2, 12, 0))
})
afterEach(() => { vi.useRealTimers() })

describe('exam retakes', () => {
  it('are allowed by staff for a student who failed, and can be cancelled', async () => {
    let list: ExamRetake[] = []
    const row = { id: 7, studentId: 1, userId: 3, studentName: 'Ali Valiyev', email: 'ali@uni.edu', status: 'ACTIVE', enrollmentDate: '2026-09-01', finalGrade: 50, letterGrade: 'F' }
    const server = adminBackend({
      'GET /api/admin/course-sections/1': () => ok(section(1, { gradesSubmittedAt: '2027-01-20T12:00:00' })),
      'GET /api/admin/course-sections/1/enrollments': () => paged([row, { ...row, id: 8, studentId: 2, studentName: 'Leyla Aliyeva', finalGrade: 90, letterGrade: 'A' }]),
      'GET /api/admin/course-sections/1/exam-retakes': () => ok(list),
      'POST /api/admin/enrollments/7/exam-retake': () => { list = [retake()]; return ok(list[0]) },
      'DELETE /api/admin/enrollments/7/exam-retake': () => { list = []; return { status: 204 } },
    })
    renderApp('/admin/sections/1')
    const user = userEvent.setup()

    await user.click(await screen.findByRole('button', { name: 'Allow exam retake: Ali Valiyev' }))
    expect(screen.queryByRole('button', { name: /Leyla/ })).not.toBeInTheDocument()
    const form = within(screen.getByRole('form', { name: 'Exam retake for Ali Valiyev' }))
    await user.type(form.getByLabelText('Exam date'), '2027-02-01')
    await user.type(form.getByLabelText('Exam time'), '10:00')
    await user.type(form.getByLabelText(/^Place/), 'Room 101')
    await user.click(form.getByRole('button', { name: 'Allow exam retake' }))

    const table = within(await screen.findByRole('table', { name: 'Exam retakes' }))
    expect(table.getByText('Not graded yet')).toBeInTheDocument()
    expect(server.calls.find((c) => c.method === 'POST')?.body).toEqual({ examAt: '2027-02-01T10:00', place: 'Room 101' })
    await user.click(table.getByRole('button', { name: /^Cancel retake/ }))
    await user.click(within(table.getByRole('group')).getByRole('button', { name: 'Cancel retake' }))
    await waitFor(() => expect(screen.queryByRole('table', { name: 'Exam retakes' })).not.toBeInTheDocument())
  })

  it('are graded once by the teacher, after the exam', async () => {
    let list = [retake(), retake({ enrollmentId: 9, studentName: 'Later Student', examAt: '2027-03-01T10:00:00' })]
    const server = teacherBackend({
      'GET /api/teacher/sections': () => ok([{ ...cs101Section, gradesSubmittedAt: '2027-01-20T12:00:00' }]),
      'GET /api/teacher/sections/1/students': () => ok([{ studentId: 1, enrollmentId: 7, firstName: 'Ali', lastName: 'Valiyev', email: 'ali@uni.edu', universityNumber: null, status: 'ACTIVE', finalGrade: 50, letterGrade: 'F' }]),
      'GET /api/teacher/sections/1/exam-retakes': () => ok(list),
      'POST /api/teacher/enrollments/7/exam-retake/score': () => {
        list = [list[1], retake({ score: 60, scoreToPass: null, previousGrade: 50, previousLetter: 'F', finalGrade: 66, letterGrade: 'D' })]
        return ok(list[1])
      },
    })
    renderApp('/sections/1')
    const user = userEvent.setup()

    expect(await screen.findByText('45 or more passes the course.')).toBeInTheDocument()
    expect(screen.getByText('You can enter the score after the exam.')).toBeInTheDocument()
    const input = screen.getByLabelText('Retake score (0–100)')
    await user.type(input, '101')
    expect(screen.queryByRole('button', { name: /^Save score/ })).not.toBeInTheDocument()
    await user.clear(input)
    await user.type(input, '60')
    await user.click(screen.getByRole('button', { name: /^Save score/ }))
    await user.click(within(within(screen.getByRole('main')).getByRole('group')).getByRole('button', { name: 'Save score' }))
    expect(await screen.findByText('Before: 50 F')).toBeInTheDocument()
    expect(server.calls.find((c) => c.method === 'POST')?.body).toEqual({ score: 60 })
  })

  it('are shown to the student on the dashboard until graded, then on the transcript', async () => {
    studentBackend({
      'GET /api/student/assessments/1': () => ok([]),
      'GET /api/student/sections/1/assessments': () => ok([]),
      'GET /api/student/exam-retakes': () => ok([retake(), retake({ enrollmentId: 9, courseCode: 'OLD1', score: 60 })]),
      'GET /api/student/transcript': () => ok({ studentId: 1, cumulativeGpa: 1, totalCreditsCompleted: 3, courses: [{ courseCode: 'CS101',
        courseName: 'Intro', credits: 3, sectionCode: 'A', semester: 'Fall 2026', finalGrade: 66, letterGrade: 'D', counted: true,
        gradeBeforeRetake: 50, letterBeforeRetake: 'F' }] }),
    })
    renderApp('/')
    expect(await screen.findByText('Exam retake in CS101 Intro to Programming:')).toBeInTheDocument()
    expect(screen.getByText(/You need at least 45 of 100 to pass/)).toBeInTheDocument()
    expect(screen.queryByText(/OLD1/)).not.toBeInTheDocument()
    await userEvent.setup().click(screen.getByRole('link', { name: 'Transcript' }))
    expect(await screen.findByText('After an exam retake. Before: 50 F')).toBeInTheDocument()
  })
})
