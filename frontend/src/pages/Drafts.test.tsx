import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { fail, ok, text } from '../test/fakeServer'
import { renderApp } from '../test/renderApp'
import { assessment, studentBackend } from '../test/student'
import { assessments, meeting, row, summary, teacherBackend } from '../test/teacher'
import { slot, section, adminBackend } from '../test/admin'

const drafts = () => Object.keys(sessionStorage).filter((k) => k.startsWith('lms.draft.'))

describe('unsent work', () => {
  const backend = (submit: () => ReturnType<typeof ok> = () => ok({})) => studentBackend({
    'GET /api/student/assessments/1': () => ok([assessment(2, 'Homework 1')]),
    'GET /api/student/transcript': () => ok({ studentId: 1, cumulativeGpa: null, totalCreditsCompleted: 0, courses: [] }),
    'POST /api/student/submit': submit,
  })

  it('is still there after visiting another page, marked as not submitted', async () => {
    backend()
    renderApp('/courses/1')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Submit work' }))
    await user.type(screen.getByLabelText('Answer'), 'half an answer')

    await user.click(screen.getByRole('link', { name: 'Transcript' }))
    await screen.findByRole('heading', { name: 'Transcript' })
    await user.click(screen.getByRole('link', { name: 'My courses' }))
    await user.click(await screen.findByRole('link', { name: /CS101/ }))

    expect(await screen.findByLabelText('Answer')).toHaveValue('half an answer')
    expect(screen.getByText(/It is not submitted yet/)).toBeInTheDocument()
    // Cancel closes the form but keeps the text.
    await user.click(screen.getByRole('button', { name: 'Cancel' }))
    await user.click(screen.getByRole('button', { name: 'Continue your draft' }))
    expect(screen.getByLabelText('Answer')).toHaveValue('half an answer')
  })

  it('asks for the files again, which the browser cannot keep', async () => {
    backend()
    renderApp('/courses/1')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Submit work' }))
    await user.upload(screen.getByLabelText('Attach files'), new File(['x'], 'essay.pdf'))
    await user.click(screen.getByRole('link', { name: 'Transcript' }))
    await screen.findByRole('heading', { name: 'Transcript' })
    await user.click(screen.getByRole('link', { name: 'My courses' }))
    await user.click(await screen.findByRole('link', { name: /CS101/ }))

    expect(await screen.findByText(/Choose your files again.*essay\.pdf/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Submit' })).toBeDisabled()
    await user.upload(screen.getByLabelText('Attach files'), new File(['x'], 'essay.pdf'))
    expect(screen.queryByText(/Choose your files again/)).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Submit' })).toBeEnabled()
  })

  it('is kept when submitting fails and deleted once it is submitted', async () => {
    let refuse = true
    backend(() => (refuse ? fail(500, 'Try later') : ok({})))
    renderApp('/courses/1')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Submit work' }))
    await user.type(screen.getByLabelText('Answer'), 'done')
    await user.click(screen.getByRole('button', { name: 'Submit' }))
    await screen.findByRole('alert')
    expect(drafts()).toHaveLength(1)

    refuse = false
    await user.click(screen.getByRole('button', { name: 'Submit' }))
    await waitFor(() => expect(drafts()).toHaveLength(0))
  })

  it('is deleted on logout, for the next person at this computer', async () => {
    backend()
    renderApp('/courses/1')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'Submit work' }))
    await user.type(screen.getByLabelText('Answer'), 'mine')
    expect(drafts()).toHaveLength(1)
    await user.click(screen.getByRole('button', { name: 'Log out' }))
    expect(drafts()).toHaveLength(0)
  })
})

describe('unsaved teacher work', () => {
  beforeEach(() => { vi.useFakeTimers({ now: new Date(2026, 8, 14, 8, 0), toFake: ['Date'] }) })
  afterEach(() => { vi.useRealTimers() })

  it('keeps a grade being typed, with the version it started from, and forgets it once saved', async () => {
    const paper = { submissionId: 5, status: 'SUBMITTED', submittedAt: '2026-09-10T10:00:00', textAnswer: 'x' }
    let version = 3
    const server = teacherBackend({
      'GET /api/teacher/assessments/1/submissions': () => ok({ courseSectionId: 1, courseCode: 'CS101', sectionCode: 'A',
        assessment: summary(1, 'Quiz', { submitted: 1 }), rows: [row(1, 'Ali Valiyev', { ...paper, version })] }),
      'GET /api/teacher/assessments?courseSectionId=1': () => ok(assessments([])),
      'POST /api/teacher/grade': () => ok({ version: 5 }),
      'PUT /api/teacher/grade': () => ok({ version: 5 }),
    })
    const first = renderApp('/grading/1')
    const user = userEvent.setup()
    await user.type(await screen.findByLabelText(/Feedback/), 'Good, but')
    await user.type(screen.getByLabelText(/Score/), '70')
    first.unmount()

    // Someone else changed the submission meanwhile.
    version = 4
    renderApp('/grading/1')
    expect(await screen.findByLabelText(/Feedback/)).toHaveValue('Good, but')
    expect(screen.getByLabelText(/Score/)).toHaveValue(70)
    expect(screen.getByText(/Not saved yet/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /^Save grade(:|$)/ }))
    await waitFor(() => expect(drafts()).toHaveLength(0))
    expect(server.calls.find((c) => c.method !== 'GET')?.body).toMatchObject({ version: 3 })
  })

  it('keeps attendance marks that were not saved', async () => {
    let marks: Record<number, string | null> = {}
    teacherBackend({
      'GET /api/teacher/attendance?scheduleId=1&date=2026-09-14': () => ok(meeting('2026-09-14', marks)),
      'POST /api/teacher/attendance': (body) => {
        const b = body as { studentId: number; status: string }
        marks = { ...marks, [b.studentId]: b.status }
        return text('Attendance marked')
      },
    })
    const first = renderApp('/sections/1?tab=attendance')
    const user = userEvent.setup()
    const ali = () => screen.findByRole('radiogroup', { name: /Ali Valiyev/ })
    await user.click(within(await ali()).getByRole('radio', { name: 'Late' }))
    first.unmount()

    renderApp('/sections/1?tab=attendance')
    expect(within(await ali()).getByRole('radio', { name: 'Late' })).toBeChecked()
    expect(screen.getByText(/Not saved yet/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /^Save/ }))
    await waitFor(() => expect(drafts()).toHaveLength(0))
    expect(screen.queryByText(/Not saved yet/)).not.toBeInTheDocument()
  })
})

describe('unread messages', () => {
  it('are counted in the menu and on the dashboard', async () => {
    studentBackend({
      'GET /api/student/assessments/1': () => ok([]),
      'GET /api/messages/unread': () => ok({ count: 3 }),
    })
    renderApp('/')
    expect(await screen.findByRole('link', { name: 'You have 3 unread messages' })).toHaveAttribute('href', '/messages')
    const menu = screen.getByRole('navigation', { name: 'Main' })
    expect(within(menu).getByRole('link', { name: /Messages/ })).toHaveTextContent('3')
  })

  it('show nothing when there are none', async () => {
    studentBackend({ 'GET /api/student/assessments/1': () => ok([]) })
    renderApp('/')
    await screen.findByRole('heading', { name: 'Welcome, Ali' })
    expect(screen.queryByText(/unread/)).not.toBeInTheDocument()
  })
})

describe('staff enroll a student', () => {
  const ali = { id: 3, firstName: 'Ali', lastName: 'Valiyev', email: 'ali@uni.edu', role: 'STUDENT', active: true,
    universityNumber: '2026-0001', studentId: 41, teacherId: null }
  const page = (items: unknown[]) => ok({ items, page: 0, size: 50, total: items.length })

  it('from the section page, and shows why it is refused', async () => {
    let full = true
    const server = adminBackend({
      'GET /api/admin/course-sections/1': () => ok(section(1)),
      'GET /api/admin/class-schedules?courseSectionId=1': () => ok([slot(1)]),
      'GET /api/admin/teachers': () => ok([]),
      'GET /api/admin/course-sections/1/enrollments': () => page([]),
      'GET /api/admin/users?role=STUDENT&q=ali&size=10': () => page([ali]),
      'POST /api/admin/course-sections/1/enrollments': () => (full ? fail(409, 'This course section is full') : ok({})),
    })
    renderApp('/admin/sections/1')
    const user = userEvent.setup()
    await user.type(await screen.findByLabelText('Enroll a student'), 'ali')
    await user.click(await screen.findByRole('button', { name: /Ali Valiyev/ }))
    await user.click(screen.getByRole('button', { name: /^Enroll(:|$)/ }))
    expect(await screen.findByRole('alert')).toHaveTextContent('This course section is full')

    full = false
    await user.click(screen.getByRole('button', { name: /^Enroll(:|$)/ }))
    expect(await screen.findByText('Ali Valiyev is enrolled.')).toBeInTheDocument()
    // The student id, not the user id.
    expect(server.calls.filter((c) => c.method === 'POST').at(-1)?.body).toEqual({ studentId: 41 })
    expect(screen.getByLabelText('Enroll a student')).toHaveValue('')
  })

  it('is not offered for a closed section', async () => {
    adminBackend({
      'GET /api/admin/course-sections/1': () => ok(section(1, { status: 'CLOSED' })),
      'GET /api/admin/course-sections/1/enrollments': () => page([]),
    })
    renderApp('/admin/sections/1')
    await screen.findByRole('heading', { name: 'Enrollments' })
    expect(screen.queryByLabelText('Enroll a student')).not.toBeInTheDocument()
  })

  it('from the student page, which lists their courses', async () => {
    const server = adminBackend({
      'GET /api/admin/students/41': () => ok({ studentId: 41, firstName: 'Ali', lastName: 'Valiyev', email: 'ali@uni.edu', status: 'ACTIVE' }),
      'GET /api/admin/students/41/transcript': () => ok({ studentId: 41, cumulativeGpa: 0, totalCreditsCompleted: 0, courses: [] }),
      'GET /api/admin/students/41/enrollments': () => ok([{ enrollmentId: 1, courseSectionId: 9, courseCode: 'MATH101',
        courseName: 'Calculus', sectionCode: 'B', semester: 'Fall 2026', status: 'ACTIVE' }]),
      'GET /api/admin/course-sections?q=cs101&size=10': () => page([section(1)]),
      'POST /api/admin/course-sections/1/enrollments': () => ok({}),
    })
    renderApp('/admin/students/41')
    const user = userEvent.setup()
    expect(await screen.findByText('MATH101')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: / Section B$/ })).toHaveAttribute('href', '/admin/sections/9')
    // Nothing graded yet: a dash, not a GPA of 0.
    expect((await screen.findByText(/GPA/)).textContent).toMatch(/GPA –/)
    await user.type(screen.getByLabelText('Enroll in a section'), 'cs101')
    await user.click(await screen.findByRole('button', { name: /CS101 Section A/ }))
    await user.click(screen.getByRole('button', { name: /^Enroll(:|$)/ }))
    expect(await screen.findByText('Enrolled in CS101 Section A.')).toBeInTheDocument()
    expect(server.calls.find((c) => c.method === 'POST')?.body).toEqual({ studentId: 41 })
  })
})
