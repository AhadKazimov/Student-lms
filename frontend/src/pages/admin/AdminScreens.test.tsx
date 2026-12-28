import { screen, within, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { AdminUser, AuditEntry, Enrollment, Schedule, Section, Semester } from '../../api/adminTypes'
import type { ExamPaper } from '../../api/teacherTypes'
import { currentSemester } from '../../lib/semesters'
import { adminBackend, fall, section, slot, spring, users, year } from '../../test/admin'
import { fail, ok, paged, stale, text } from '../../test/fakeServer'
import { renderApp } from '../../test/renderApp'

beforeEach(() => {
  // Only the date is faked (timers stay real): Wednesday 16 September 2026, noon.
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date(2026, 8, 16, 12, 0))
})
afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

const exam = (id: number, status: string): ExamPaper => ({
  examId: id, courseSectionId: 1, courseCode: 'CS101', teacherId: 1, examType: 'MIDTERM', fileUrl: 'https://x.test/m.pdf', files: [],
  status, adminComment: null,
})

describe('currentSemester', () => {
  it('picks the running semester, else the next, else the newest', () => {
    expect(currentSemester([spring, fall], '2026-09-16')?.name).toBe('Fall 2026')
    expect(currentSemester([spring, fall], '2027-01-20')?.name).toBe('Spring 2027')
    expect(currentSemester([spring, fall], '2028-01-01')?.name).toBe('Spring 2027')
  })
})

describe('dashboard', () => {
  it('shows papers to review, sections without a teacher and full sections of the current semester', async () => {
    // Counted on the server; the lists hold only the first few, with the full counts.
    adminBackend({
      'GET /api/admin/exams': () => ok([exam(1, 'PENDING'), exam(2, 'APPROVED')]),
      'GET /api/admin/dashboard?semesterId=1': () => ok({
        activeStudents: 1240, activeTeachers: 85, sections: 3,
        withoutTeacher: [section(2, { sectionCode: 'B', teachers: [] })], withoutTeacherCount: 12,
        nearlyFull: [section(3, { sectionCode: 'C', capacity: 20, enrolled: 19 })], nearlyFullCount: 1,
      }),
    })
    renderApp('/')

    expect(await screen.findByRole('link', { name: 'CS101 Section B' })).toHaveAttribute('href', '/admin/sections/2')
    expect(screen.getByText(/and 11 more/)).toBeInTheDocument()
    expect(screen.getByText('1,240')).toBeInTheDocument()
    expect(screen.getByText('19 of 20')).toBeInTheDocument()
    expect(screen.getByText('CS101: Midterm')).toBeInTheDocument()
    expect(screen.getByText('Sections in Fall 2026')).toBeInTheDocument()
  })
})

describe('users', () => {
  it('filters by role and search, and links students and teachers to their pages', async () => {
    const server = adminBackend({
      'GET /api/admin/users': () => paged(users),
      'GET /api/admin/users?role=STUDENT': () => paged([users[2]]),
      'GET /api/admin/users?role=STUDENT&q=0001': () => paged([users[2]]),
    })
    renderApp('/admin/users')
    const user = userEvent.setup()

    expect(await screen.findByRole('link', { name: 'Nigar Huseynova' })).toHaveAttribute('href', '/admin/teachers/1')
    await user.selectOptions(screen.getByLabelText('Role'), 'STUDENT')
    await user.type(screen.getByLabelText('Search'), '0001')

    expect(await screen.findByRole('link', { name: 'Ali Valiyev' })).toHaveAttribute('href', '/admin/students/1')
    await vi.waitFor(() => expect(server.calls.some((c) => c.path === '/api/admin/users?role=STUDENT&q=0001')).toBe(true))
  })

  it('keeps the search and role when coming back from a person', async () => {
    adminBackend({
      'GET /api/admin/users': () => paged(users),
      'GET /api/admin/users?q=ali': () => paged([users[2]]),
      'GET /api/admin/users?role=STUDENT&q=ali': () => paged([users[2]]),
      'GET /api/admin/students/1': () => ok({ studentId: 1, firstName: 'Ali', lastName: 'Valiyev', email: 'ali@uni.edu', status: 'ACTIVE' }),
    })
    renderApp('/admin/users')
    const user = userEvent.setup()
    await user.type(await screen.findByLabelText('Search'), 'ali')
    await user.selectOptions(screen.getByLabelText('Role'), 'STUDENT')
    await user.click(await screen.findByRole('link', { name: 'Ali Valiyev' }))

    expect(await screen.findByRole('heading', { name: 'Ali Valiyev' })).toBeInTheDocument()
    expect(document.title).toBe('Ali Valiyev · Student LMS')
    await user.click(screen.getByRole('link', { name: '← Users' }))

    expect(await screen.findByLabelText('Search')).toHaveValue('ali')
    expect(screen.getByLabelText('Role')).toHaveValue('STUDENT')
    // The menu link starts over.
    await user.click(screen.getByRole('link', { name: 'Users' }))
    expect(screen.getByLabelText('Search')).toHaveValue('')
    expect(screen.getByLabelText('Role')).toHaveValue('')
    expect(document.title).toBe('Users · Student LMS')
  })

  it('creates a student and shows their one-time login code once', async () => {
    const server = adminBackend({
      'GET /api/admin/users': () => paged(users),
      'GET /api/admin/specializations': () => ok([{ id: 4, code: 'SE', name: 'Software Engineering', departmentId: 1, departmentCode: 'CS' }]),
      'GET /api/admin/departments': () => ok([]),
      'POST /api/students/register': (b) => ok({ ...(b as object), oneTimeCode: 'ABCD-EFGH-JKMN', codeExpiresAt: '2026-09-17T12:00:00' }),
    })
    renderApp('/admin/users')
    const user = userEvent.setup()

    await user.click(await screen.findByRole('button', { name: 'New student' }))
    const form = screen.getByRole('form', { name: 'New student' })
    await user.type(within(form).getByLabelText('First name'), 'Leyla')
    await user.type(within(form).getByLabelText('Last name'), 'Mammadova')
    await user.type(within(form).getByLabelText('Email'), 'leyla@uni.edu')
    expect(within(form).queryByLabelText(/password/i)).not.toBeInTheDocument()
    await user.type(within(form).getByLabelText('University number'), '2026-0002')
    await user.selectOptions(within(form).getByLabelText('Specialization'), '4')
    await user.type(within(form).getByLabelText('Admission year'), '2026')
    await user.click(within(form).getByRole('button', { name: 'Create account' }))

    expect(await screen.findByRole('status')).toHaveTextContent('One-time login code for Leyla Mammadova: ABCD-EFGH-JKMN')
    expect(server.calls.find((c) => c.method === 'POST')?.body).toEqual({
      firstName: 'Leyla', lastName: 'Mammadova', email: 'leyla@uni.edu',
      universityNumber: '2026-0002', specializationId: 4, admissionYear: 2026,
    })
  })

  it('deactivates after confirming, never offers it for your own account, and issues a login code', async () => {
    let list: AdminUser[] = users
    const server = adminBackend({
      'GET /api/admin/users': () => paged(list),
      'POST /api/admin/users/3/deactivate': () => { list = list.map((u) => u.id === 3 ? { ...u, active: false } : u); return ok({}) },
      'POST /api/admin/users/2/reset-code': () => ok({ userId: 2, email: 'nigar@uni.edu', code: 'PQRS-TUVW-XYZ2', expiresAt: '2026-09-17T12:00:00' }),
    })
    renderApp('/admin/users')
    const user = userEvent.setup()

    const row = (name: string) => screen.getByRole('link', { name }).closest('tr')!
    await screen.findByRole('link', { name: 'Ali Valiyev' })
    const me = within(screen.getByRole('table')).getByText('System Admin').closest('tr')!
    expect(within(me).queryByRole('button', { name: /^Deactivate(:|$)/ })).not.toBeInTheDocument()
    expect(within(me).queryByRole('button', { name: /^Issue login code(:|$)/ })).not.toBeInTheDocument()

    await user.click(within(row('Ali Valiyev')).getByRole('button', { name: /^Deactivate(:|$)/ }))
    expect(server.calls.some((c) => c.path.endsWith('/deactivate'))).toBe(false)
    await user.click(within(row('Ali Valiyev')).getByRole('button', { name: /^Deactivate(:|$)/ }))
    expect(await within(row('Ali Valiyev')).findByText('Deactivated')).toBeInTheDocument()

    await user.click(within(row('Nigar Huseynova')).getByRole('button', { name: /^Issue login code(:|$)/ }))
    expect(server.calls.some((c) => c.path.endsWith('/reset-code'))).toBe(false)
    await user.click(within(row('Nigar Huseynova')).getByRole('button', { name: 'Issue code' }))

    expect(await screen.findByRole('status')).toHaveTextContent('One-time login code for Nigar Huseynova: PQRS-TUVW-XYZ2')
    expect(screen.queryByRole('button', { name: /^Email login code(:|$)/ })).not.toBeInTheDocument()
  })

  it('changes a student into a teacher, asking for teacher details, and shows a refusal', async () => {
    let refuse = true
    const server = adminBackend({
      'GET /api/admin/users': () => paged(users),
      'GET /api/admin/specializations': () => ok([]),
      'GET /api/admin/departments': () => ok([{ id: 7, code: 'CS', name: 'Computer Science' }]),
      'POST /api/admin/users/3/role': () => refuse
        ? fail(409, 'Ali Valiyev is enrolled in 1 section whose grades are not submitted yet.')
        : ok({ id: 3, role: 'TEACHER' }),
    })
    renderApp('/admin/users')
    const user = userEvent.setup()

    const me = within(await screen.findByRole('table')).getByText('System Admin').closest('tr')!
    expect(within(me).queryByRole('button', { name: /^Change role…(:|$)/ })).not.toBeInTheDocument()
    const ali = screen.getByRole('link', { name: 'Ali Valiyev' }).closest('tr')!
    await user.click(within(ali).getByRole('button', { name: /^Change role…(:|$)/ }))

    await user.selectOptions(screen.getByLabelText(/Change Ali Valiyev from student to/), 'TEACHER')
    const form = screen.getByRole('form', { name: 'Make Ali Valiyev a teacher' })
    await user.selectOptions(within(form).getByLabelText('Department'), '7')
    await user.type(within(form).getByLabelText(/Academic title/), 'Lecturer')
    await user.click(within(form).getByRole('button', { name: 'Change role' }))
    expect(await within(form).findByRole('alert')).toHaveTextContent('enrolled in 1 section')

    refuse = false
    await user.click(within(form).getByRole('button', { name: 'Change role' }))
    expect(await screen.findByRole('status')).toHaveTextContent('Ali Valiyev is now a teacher.')
    expect(server.calls.filter((c) => c.path === '/api/admin/users/3/role').at(-1)?.body).toEqual({
      role: 'TEACHER', specializationId: null, admissionYear: null, universityNumber: null,
      departmentId: 7, academicTitle: 'Lecturer', officeNumber: null,
    })
  })

  it('asks for no details when the account had the role before', async () => {
    const former = { ...users[1], role: 'ADMIN', teacherId: 1 }
    const server = adminBackend({
      'GET /api/admin/users': () => paged([users[0], former]),
      'GET /api/admin/specializations': () => ok([]),
      'GET /api/admin/departments': () => ok([]),
      'POST /api/admin/users/2/role': () => ok({ id: 2, role: 'TEACHER' }),
    })
    renderApp('/admin/users')
    const user = userEvent.setup()

    const row = within(await screen.findByRole('table')).getByText('Nigar Huseynova').closest('tr')!
    await user.click(within(row).getByRole('button', { name: /^Change role…(:|$)/ }))
    await user.selectOptions(screen.getByLabelText(/Change Nigar Huseynova from admin to/), 'TEACHER')
    const form = screen.getByRole('form', { name: 'Make Nigar Huseynova a teacher' })
    expect(within(form).queryByLabelText('Department')).not.toBeInTheDocument()
    await user.click(within(form).getByRole('button', { name: 'Change role' }))

    expect(await screen.findByRole('status')).toHaveTextContent('Nigar Huseynova is now a teacher.')
    expect((server.calls.find((c) => c.method === 'POST')!.body as { role: string }).role).toBe('TEACHER')
  })

  it('emails a login code when email is on', async () => {
    const server = adminBackend({
      'GET /api/admin/users': () => paged(users),
      'GET /api/admin/email/counts': () => ok({ emailEnabled: true, waiting: 0, failed: 0, sentLastDay: 0 }),
      'POST /api/admin/users/2/reset-code?email=true': () =>
        ok({ userId: 2, email: 'nigar@uni.edu', code: 'PQRS-TUVW-XYZ2', expiresAt: '2026-09-17T12:00:00', emailed: true }),
    })
    renderApp('/admin/users')
    const user = userEvent.setup()

    const row = (await screen.findByRole('link', { name: 'Nigar Huseynova' })).closest('tr')!
    await user.click(await within(row).findByRole('button', { name: /^Email login code(:|$)/ }))
    await user.click(within(row).getByRole('button', { name: 'Issue and email' }))

    expect(await screen.findByRole('status')).toHaveTextContent('It is also being emailed to them.')
    expect(server.calls.filter((c) => c.method === 'POST').map((c) => c.path)).toEqual(['/api/admin/users/2/reset-code?email=true'])
  })
})

describe('email', () => {
  const row = (id: number, status: string, extra: object = {}) => ({
    id, createdAt: '2026-12-12T10:00:00', toAddress: `u${id}@uni.edu`, kind: 'GRADES_AVAILABLE', subject: `Final grades ${id}`,
    status, attempts: 0, lastError: null, sendAfter: '2026-12-12T10:00:00', sentAt: null, failedAt: null, ...extra,
  })

  it('says when email is off and lists the outbox by status', async () => {
    const server = adminBackend({
      'GET /api/admin/email/outbox?page=0': () => paged([row(1, 'SENT', { sentAt: '2026-12-12T10:01:00' }), row(2, 'WAITING')]),
      'GET /api/admin/email/outbox?page=0&status=FAILED': () =>
        paged([row(3, 'FAILED', { attempts: 6, lastError: 'Connection refused', failedAt: '2026-12-13T10:00:00' })]),
    })
    renderApp('/admin/email')
    const user = userEvent.setup()

    expect(await screen.findByText('Email is off.')).toBeInTheDocument()
    expect(await screen.findByRole('cell', { name: 'Final grades 1' })).toBeInTheDocument()
    expect(screen.getByRole('cell', { name: 'Waiting' })).toBeInTheDocument()

    await user.selectOptions(screen.getByLabelText('Status'), 'FAILED')
    expect(await screen.findByRole('cell', { name: 'Connection refused' })).toBeInTheDocument()
    expect(screen.queryByRole('cell', { name: 'Final grades 1' })).not.toBeInTheDocument()
    expect(server.calls.some((c) => c.path === '/api/admin/email/outbox?page=0&status=FAILED')).toBe(true)
  })
})

describe('person pages', () => {
  it('shows a student with their transcript', async () => {
    adminBackend({
      'GET /api/admin/students/1': () => ok({ studentId: 1, firstName: 'Ali', lastName: 'Valiyev', email: 'ali@uni.edu',
        universityNumber: '2026-0001', specializationName: 'Software Engineering', departmentName: 'Computer Science',
        admissionYear: 2026, yearOfStudy: 1, currentGpa: null, status: 'ACTIVE' }),
      'GET /api/admin/students/1/transcript': () => ok({ studentId: 1, cumulativeGpa: 0, totalCreditsCompleted: 3,
        courses: [{ courseCode: 'CS101', courseName: 'Intro', credits: 3, sectionCode: 'A', finalGrade: 26.1, letterGrade: 'F', counted: true }] }),
    })
    renderApp('/admin/students/1')

    expect(await screen.findByRole('heading', { name: 'Ali Valiyev' })).toBeInTheDocument()
    expect(screen.getByText('Software Engineering, Computer Science')).toBeInTheDocument()
    expect(await screen.findByText('26.1')).toBeInTheDocument()
  })

  it('changes a student\'s status, and shows why it is refused', async () => {
    const user = userEvent.setup()
    let status = 'ACTIVE'
    let refuse = true
    const server = adminBackend({
      'GET /api/admin/students/1': () => ok({ studentId: 1, firstName: 'Ali', lastName: 'Valiyev', email: 'ali@uni.edu',
        universityNumber: null, specializationName: 'Software Engineering', departmentName: null, admissionYear: 2022,
        yearOfStudy: null, currentGpa: null, status, graduationYear: status === 'GRADUATED' ? 2026 : null }),
      'POST /api/admin/students/1/status': () => {
        if (refuse) { refuse = false; return fail(409, 'Ali Valiyev is enrolled in 1 section') }
        status = 'GRADUATED'
        return ok({})
      },
    })
    renderApp('/admin/students/1')

    const select = await screen.findByLabelText('Change status')
    expect(screen.getByLabelText('Enroll in a section')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Save' })).not.toBeInTheDocument()
    await user.selectOptions(select, 'GRADUATED')
    await user.click(screen.getByRole('button', { name: 'Save' }))
    expect(await screen.findByText('Ali Valiyev is enrolled in 1 section')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Save' }))
    expect(await screen.findByText('Graduated · 2026')).toBeInTheDocument()
    expect(server.calls.filter((c) => c.method === 'POST').map((c) => c.body)).toEqual([{ status: 'GRADUATED' }, { status: 'GRADUATED' }])
    // No enrolling a graduate.
    expect(screen.queryByLabelText('Enroll in a section')).not.toBeInTheDocument()
  })

  it('shows a teacher with sections taught and ratings', async () => {
    adminBackend({
      'GET /api/admin/teachers': () => ok([{ teacherId: 1, firstName: 'Nigar', lastName: 'Huseynova', email: 'nigar@uni.edu',
        departmentName: 'Computer Science', specializationName: null, academicTitle: 'Dr.', officeNumber: '204' }]),
      // The server picks this teacher's sections.
      'GET /api/admin/course-sections?teacherId=1': () => paged([section(1)]),
      'GET /api/admin/teachers/1/feedback': () => ok([{ feedbackId: 1, rating: 4, comment: 'Clear', sectionCode: 'A' }]),
    })
    renderApp('/admin/teachers/1')

    expect(await screen.findByRole('heading', { name: 'Dr. Nigar Huseynova' })).toBeInTheDocument()
    expect(await screen.findByRole('link', { name: 'CS101 Section A' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'CS101 Section B' })).not.toBeInTheDocument()
    expect(await screen.findByText('4 / 5')).toBeInTheDocument()
  })
})

describe('courses', () => {
  it('creates a course (the API answers in plain text) and explains a refused delete', async () => {
    let list = [{ id: 1, courseCode: 'CS101', courseName: 'Intro', description: null, credits: 3, departmentId: 1, departmentCode: 'CS' }]
    const server = adminBackend({
      'GET /api/admin/courses': () => paged(list),
      'GET /api/admin/departments': () => ok([{ id: 1, code: 'CS', name: 'Computer Science' }]),
      'POST /api/admin/courses': () => { list = [...list, { ...list[0], id: 2, courseCode: 'CS102', courseName: 'Data' }]; return text('Course created with ID: 2') },
      'DELETE /api/admin/courses/1': () => fail(409, 'Course CS101 has sections; delete them first'),
    })
    renderApp('/admin/courses')
    const user = userEvent.setup()

    await user.click(await screen.findByRole('button', { name: 'New course' }))
    const form = screen.getByRole('form', { name: 'New course' })
    await user.type(within(form).getByLabelText('Code'), 'cs102')
    await user.selectOptions(within(form).getByLabelText('Department'), '1')
    await user.type(within(form).getByLabelText('Name'), 'Data')
    await user.type(within(form).getByLabelText(/Credits/), '40')
    expect(within(form).getByText('Credits must be 0 to 30.')).toBeInTheDocument()
    await user.clear(within(form).getByLabelText(/Credits/))
    await user.type(within(form).getByLabelText(/Credits/), '4')
    await user.click(within(form).getByRole('button', { name: 'Create course' }))

    expect(await screen.findByText('CS102')).toBeInTheDocument()
    expect(server.calls.find((c) => c.method === 'POST')?.body)
      .toEqual({ departmentId: 1, courseCode: 'cs102', courseName: 'Data', description: null, credits: 4 })

    const row = screen.getByText('CS101').closest('tr')!
    await user.click(within(row).getByRole('button', { name: /^Delete(:|$)/ }))
    await user.click(within(row).getByRole('button', { name: /^Delete(:|$)/ }))
    expect(await screen.findByRole('alert')).toHaveTextContent('has sections')
  })
})

describe('sections', () => {
  it('lists the current semester by default and flags sections without a teacher', async () => {
    adminBackend({
      'GET /api/admin/courses': () => paged([]),
      'GET /api/admin/course-sections?semesterId=1': () => paged([section(1), section(2, { sectionCode: 'B', teachers: [] })]),
    })
    renderApp('/admin/sections')

    expect(await screen.findByRole('link', { name: /CS101 Section B/ })).toBeInTheDocument()
    expect(screen.getByText('None')).toBeInTheDocument()
    expect(screen.getByLabelText('Semester')).toHaveValue('1')
  })

  it('searches sections and picks the course of a new one by typing', async () => {
    const server = adminBackend({
      'GET /api/admin/course-sections?semesterId=1': () => paged([section(1), section(2, { courseCode: 'MA101' })]),
      'GET /api/admin/course-sections?semesterId=1&q=ma': () => paged([section(2, { courseCode: 'MA101' })]),
      'GET /api/admin/courses?q=ma1&size=10': () => paged([{ id: 9, courseCode: 'MA101', courseName: 'Calculus', description: null,
        credits: 4, departmentId: 1, departmentCode: 'MA' }]),
      'POST /api/admin/course-sections': () => text('Course section created with ID: 3'),
    })
    renderApp('/admin/sections')
    const user = userEvent.setup()

    await user.click(await screen.findByLabelText('Search'))
    await user.paste('ma')
    expect(await screen.findByText('1–1 of 1')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /CS101/ })).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'New section' }))
    const form = screen.getByRole('form', { name: 'New section' })
    expect(within(form).getByRole('button', { name: 'Create section' })).toBeDisabled()
    await user.click(within(form).getByLabelText('Course'))
    await user.paste('ma1')
    await user.click(await within(form).findByRole('button', { name: /MA101 Calculus/ }))
    await user.type(within(form).getByLabelText('Section code'), 'C')
    await user.click(within(form).getByRole('button', { name: 'Create section' }))

    await vi.waitFor(() => expect(server.calls.find((c) => c.method === 'POST')?.body)
      .toEqual({ courseId: 9, semesterId: 1, sectionCode: 'C', capacity: null }))
  })

  it('assigns and unassigns teachers, shows a clash, and drops a student after confirming', async () => {
    let current: Section = section(1, { teachers: [] })
    let enrollments: Enrollment[] = [{ id: 7, studentId: 1, userId: 3, studentName: 'Ali Valiyev', email: 'ali@uni.edu',
      status: 'ACTIVE', enrollmentDate: '2026-09-02', finalGrade: null, letterGrade: null }]
    const server = adminBackend({
      'GET /api/admin/course-sections/1': () => ok(current),
      'GET /api/admin/teachers': () => ok([
        { teacherId: 1, firstName: 'Nigar', lastName: 'Huseynova', email: 'n@uni.edu', departmentName: null, specializationName: null, academicTitle: null, officeNumber: null },
        { teacherId: 2, firstName: 'Busy', lastName: 'Teacher', email: 'b@uni.edu', departmentName: null, specializationName: null, academicTitle: null, officeNumber: null },
      ]),
      'GET /api/admin/class-schedules?courseSectionId=1': () => ok([slot(1)]),
      'GET /api/admin/course-sections/1/enrollments': () => paged(enrollments),
      'POST /api/admin/assign-teacher': (b) => {
        if ((b as { teacherId: number }).teacherId === 2) return fail(409, 'Teacher already teaches Monday 09:00–10:30, which overlaps')
        current = { ...current, teachers: [{ id: 1, name: 'Nigar Huseynova' }] }
        return text('Teacher 1 assigned to section 1')
      },
      'DELETE /api/admin/course-sections/1/teachers/1': () => { current = { ...current, teachers: [] }; return ok({ message: 'done' }) },
      'POST /api/admin/enrollments/7/drop': () => { enrollments = [{ ...enrollments[0], status: 'DROPPED' }]; return ok({ message: 'done' }) },
    })
    renderApp('/admin/sections/1')
    const user = userEvent.setup()

    expect(await screen.findByText('No teacher yet.')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'History' })).toHaveAttribute('href', '/admin/audit?sectionId=1')
    expect(await screen.findByText('Monday 09:00–10:30, Main 101')).toBeInTheDocument()
    await user.selectOptions(screen.getByLabelText('Teacher to assign'), '2')
    await user.click(screen.getByRole('button', { name: 'Assign' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('overlaps')

    await user.selectOptions(screen.getByLabelText('Teacher to assign'), '1')
    await user.click(screen.getByRole('button', { name: 'Assign' }))
    expect(await screen.findByRole('link', { name: 'Nigar Huseynova' })).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: /^Unassign(:|$)/ }))
    await user.click(screen.getByRole('button', { name: /^Unassign(:|$)/ }))
    expect(await screen.findByText('No teacher yet.')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: /^Drop(:|$)/ }))
    expect(server.calls.some((c) => c.path.endsWith('/drop'))).toBe(false)
    await user.click(screen.getByRole('button', { name: /^Drop(:|$)/ }))
    expect(await screen.findByRole('button', { name: /^Reinstate(:|$)/ })).toBeInTheDocument()
  })
})

describe('section waitlist', () => {
  it('lists who waits in order and takes someone off after confirming', async () => {
    let waiting = [
      { position: 1, studentId: 4, name: 'Aysel Mammadli', universityNumber: 'S1', email: 'aysel@uni.edu', joinedAt: '2026-12-01T10:00:00' },
      { position: 2, studentId: 5, name: 'Murad Aliyev', universityNumber: 'S2', email: 'murad@uni.edu', joinedAt: '2026-12-02T11:30:00' },
    ]
    const server = adminBackend({
      'GET /api/admin/course-sections/1': () => ok(section(1, { capacity: 1, enrolled: 1 })),
      'GET /api/admin/teachers': () => ok([]),
      'GET /api/admin/class-schedules?courseSectionId=1': () => ok([]),
      'GET /api/admin/course-sections/1/enrollments': () => paged([]),
      'GET /api/admin/course-sections/1/waitlist': () => ok(waiting),
      'DELETE /api/admin/course-sections/1/waitlist/4': () => {
        waiting = [{ ...waiting[1], position: 1 }]
        return { status: 204 }
      },
    })
    renderApp('/admin/sections/1')
    const user = userEvent.setup()

    const first = (await screen.findByRole('link', { name: 'Aysel Mammadli' })).closest('tr') as HTMLElement
    expect(within(first).getByText('1')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Murad Aliyev' })).toHaveAttribute('href', '/admin/students/5')

    await user.click(within(first).getByRole('button', { name: /^Remove(:|$)/ }))
    expect(screen.getByText('Take Aysel Mammadli off the waitlist?')).toBeInTheDocument()
    await user.click(within(first).getByRole('button', { name: /^Remove(:|$)/ }))

    await vi.waitFor(() => expect(screen.queryByRole('link', { name: 'Aysel Mammadli' })).not.toBeInTheDocument())
    expect(server.calls.some((c) => c.method === 'DELETE' && c.path === '/api/admin/course-sections/1/waitlist/4')).toBe(true)
  })
})

describe('timetable', () => {
  it('shows the week, filters by teacher, and shows a clash when adding', async () => {
    const list: Schedule[] = [slot(1), slot(2, { dayOfWeek: 'WEDNESDAY', courseCode: 'MA101', courseSectionId: 2,
      teachers: [{ id: 2, name: 'Other Teacher' }] })]
    const server = adminBackend({
      'GET /api/admin/class-schedules?semesterId=1': () => ok(list),
      'GET /api/admin/classrooms': () => ok([{ id: 1, buildingId: 1, building: 'Main', roomNumber: '101', capacity: 30, roomType: null }]),
      'GET /api/admin/course-sections?semesterId=1&q=CS101&size=10': () => paged([section(1)]),
      'POST /api/admin/class-schedules': () => fail(409, 'Room 101 is already booked on MONDAY 09:00–10:30'),
    })
    renderApp('/admin/timetable')
    const user = userEvent.setup()

    expect(await screen.findByRole('article', { name: 'CS101 A Monday' })).toBeInTheDocument()
    expect(screen.getByRole('article', { name: 'MA101 A Wednesday' })).toBeInTheDocument()
    await user.selectOptions(screen.getByLabelText('Teacher'), '2')
    expect(screen.queryByRole('article', { name: 'CS101 A Monday' })).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Add class time' }))
    const form = screen.getByRole('form', { name: 'New class time' })
    // Sections are searched, not listed: a semester may have hundreds.
    await user.click(within(form).getByLabelText('Section'))
    await user.paste('CS101')
    await user.click(await within(form).findByRole('button', { name: /CS101 Section A/ }))
    expect(within(form).getByRole('button', { name: 'Change section' })).toBeInTheDocument()
    await user.selectOptions(within(form).getByLabelText('Room'), '1')
    await user.selectOptions(within(form).getByLabelText('Day'), 'MONDAY')
    await user.type(within(form).getByLabelText('Starts'), '10:00')
    await user.type(within(form).getByLabelText('Ends'), '09:00')
    expect(within(form).getByText('The class must end after it starts.')).toBeInTheDocument()
    await user.clear(within(form).getByLabelText('Ends'))
    await user.type(within(form).getByLabelText('Ends'), '11:00')
    await user.click(within(form).getByRole('button', { name: 'Add' }))

    expect(await within(form).findByRole('alert')).toHaveTextContent('already booked')
    expect(server.calls.find((c) => c.method === 'POST')?.body)
      .toEqual({ courseSectionId: 1, classroomId: 1, dayOfWeek: 'MONDAY', startTime: '10:00', endTime: '11:00' })
  })

  it('warns about students with two classes at once, and saves the same values anyway', async () => {
    const server = adminBackend({
      'GET /api/admin/semesters': () => ok([{ id: 1, name: 'Fall 2026', academicYearId: 1, academicYear: '2026-2027', startDate: '2026-09-01', endDate: '2027-01-15' }]),
      'GET /api/admin/class-schedules?semesterId=1': () => ok([slot(1)]),
      'GET /api/admin/classrooms': () => ok([{ id: 1, buildingId: 1, building: 'Main', roomNumber: '101', capacity: 30, roomType: null }]),
      [`PUT /api/admin/class-schedules/${slot(1).id}`]: (b) => (b as { allowStudentClashes?: boolean }).allowStudentClashes
        ? ok({ message: 'done' })
        : { status: 409, body: { error: 'Enrolled students who would have two classes at the same time: 3', code: 'STUDENT_CLASHES' } },
    })
    renderApp('/admin/timetable')
    const user = userEvent.setup()

    await user.click(await screen.findByRole('button', { name: /^Edit/ }))
    const form = screen.getByRole('form')
    expect(form).toContainElement(document.activeElement as HTMLElement)
    await user.selectOptions(within(form).getByLabelText('Day'), 'TUESDAY')
    await user.click(within(form).getByRole('button', { name: 'Save changes' }))
    expect(await within(form).findByRole('alert')).toHaveTextContent('two classes at the same time: 3')

    // Another day is another question: the old warning goes.
    await user.selectOptions(within(form).getByLabelText('Day'), 'FRIDAY')
    expect(within(form).queryByRole('button', { name: 'Save anyway' })).not.toBeInTheDocument()
    await user.click(within(form).getByRole('button', { name: 'Save changes' }))
    await user.click(await within(form).findByRole('button', { name: 'Save anyway' }))

    await waitFor(() => expect(screen.queryByRole('form')).not.toBeInTheDocument())
    expect(server.calls.filter((c) => c.method === 'PUT').map((c) => c.body)).toMatchObject([
      { dayOfWeek: 'TUESDAY' }, { dayOfWeek: 'FRIDAY' }, { dayOfWeek: 'FRIDAY', allowStudentClashes: true }])
  })
})

describe('departments', () => {
  it('adds a specialization to a department and shows why a department cannot be deleted', async () => {
    let specs = [{ id: 4, code: 'SE', name: 'Software Engineering', departmentId: 1, departmentCode: 'CE', version: 0 }]
    const why = 'Department Computer Engineering has specializations; delete or move them first'
    const server = adminBackend({
      'GET /api/admin/departments': () => ok([{ id: 1, code: 'CE', name: 'Computer Engineering', version: 2 }, { id: 2, code: 'LAW', name: 'Law', version: 0 }]),
      'GET /api/admin/specializations': () => ok(specs),
      'POST /api/admin/specializations': () => { specs = [...specs, { ...specs[0], id: 5, code: 'IS', name: 'Information Security' }]; return ok({ id: 5 }) },
      'PUT /api/admin/specializations/4': () => { specs = specs.map((s) => (s.id === 4 ? { ...s, departmentId: 2 } : s)); return ok({}) },
      'DELETE /api/admin/departments/1': () => ({ status: 409, body: { error: why } }),
    })
    renderApp('/admin/departments')
    const user = userEvent.setup()

    const card = await screen.findByRole('article', { name: 'Computer Engineering' })
    await user.click(within(card).getByRole('button', { name: /^Add specialization/ }))
    const form = within(card).getByRole('form', { name: 'New specialization' })
    await user.type(within(form).getByLabelText('Code'), 'IS')
    await user.type(within(form).getByLabelText('Name'), 'Information Security')
    await user.click(within(form).getByRole('button', { name: 'Create specialization' }))
    expect(await within(card).findByText('Information Security')).toBeInTheDocument()
    expect(server.calls.find((c) => c.method === 'POST')?.body).toEqual({ departmentId: 1, code: 'IS', name: 'Information Security' })

    // Move one to another department.
    await user.click(within(card).getByRole('button', { name: 'Edit: Software Engineering' }))
    const edit = within(card).getByRole('form', { name: 'Edit Software Engineering' })
    await user.selectOptions(within(edit).getByLabelText('Department'), 'Law')
    await user.click(within(edit).getByRole('button', { name: 'Save changes' }))
    expect(await within(screen.getByRole('article', { name: 'Law' })).findByText('Software Engineering')).toBeInTheDocument()
    expect(server.calls.find((c) => c.method === 'PUT')?.body).toEqual({ departmentId: 2, code: 'SE', name: 'Software Engineering', version: 0 })

    await user.click(within(card).getByRole('button', { name: 'Delete: Computer Engineering' }))
    await user.click(within(card).getByRole('button', { name: 'Delete' }))
    expect(await screen.findByText(why)).toBeInTheDocument()
  })
})

describe('rooms', () => {
  it('adds a room to a building', async () => {
    let rooms = [{ id: 1, buildingId: 1, building: 'Main', roomNumber: '101', capacity: 30, roomType: null }]
    const server = adminBackend({
      'GET /api/admin/buildings': () => ok([{ id: 1, name: 'Main', address: null }]),
      'GET /api/admin/classrooms': () => ok(rooms),
      'POST /api/admin/classrooms': () => { rooms = [...rooms, { ...rooms[0], id: 2, roomNumber: '102' }]; return text('Classroom created with ID: 2') },
    })
    renderApp('/admin/rooms')
    const user = userEvent.setup()

    await user.click(await screen.findByRole('button', { name: /^Add room(:|$)/ }))
    const form = screen.getByRole('form', { name: 'New room' })
    await user.type(within(form).getByLabelText('Room number'), '102')
    await user.type(within(form).getByLabelText(/Seats/), '25')
    await user.click(within(form).getByRole('button', { name: 'Create room' }))

    expect(await screen.findByText('102')).toBeInTheDocument()
    expect(server.calls.find((c) => c.method === 'POST')?.body).toEqual({ buildingId: 1, roomNumber: '102', capacity: 25, roomType: null })
  })

  it('sends the version it opened, and after someone else saved first reloads theirs but keeps what was typed', async () => {
    let building = { id: 1, name: 'Main', address: null, version: 0 }
    const server = adminBackend({
      'GET /api/admin/buildings': () => ok([building]),
      'GET /api/admin/classrooms': () => ok([]),
      'PUT /api/admin/buildings/1': (b) => {
        if ((b as { version: number }).version !== building.version) return stale()
        building = { ...building, name: (b as { name: string }).name, version: building.version + 1 }
        return text('Building updated')
      },
    })
    renderApp('/admin/rooms')
    const user = userEvent.setup()

    await user.click(within(await screen.findByRole('article', { name: 'Main' })).getByRole('button', { name: /^Edit(:|$)/ }))
    const form = screen.getByRole('form', { name: 'Edit Main' })
    // Meanwhile another admin renames it.
    building = { ...building, name: 'Main Hall', version: 1 }
    await user.clear(within(form).getByLabelText('Name'))
    await user.type(within(form).getByLabelText('Name'), 'North Wing')
    await user.click(within(form).getByRole('button', { name: 'Save changes' }))

    expect(await within(form).findByRole('alert')).toHaveTextContent('Someone else changed this since you opened it.')
    expect(server.calls.filter((c) => c.method === 'PUT')[0].body).toEqual({ name: 'North Wing', address: null, version: 0 })
    expect(await screen.findByRole('article', { name: 'Main Hall' })).toBeInTheDocument()

    await user.click(within(form).getByRole('button', { name: 'Reload' }))
    expect(within(form).getByRole('status')).toHaveTextContent('Their change is loaded and yours is still in the form.')
    expect(within(form).getByLabelText('Name')).toHaveValue('North Wing')

    await user.click(within(form).getByRole('button', { name: 'Save changes' }))
    expect(await screen.findByRole('article', { name: 'North Wing' })).toBeInTheDocument()
    expect(server.calls.filter((c) => c.method === 'PUT')[1].body).toEqual({ name: 'North Wing', address: null, version: 1 })
  })
})

describe('semesters', () => {
  it('adds a semester to a year and explains a refused delete', async () => {
    let semesters: Semester[] = [{ ...fall, dropUntil: '2026-09-15' }]
    const server = adminBackend({
      'GET /api/admin/academic-years': () => ok([year]),
      'GET /api/admin/semesters': () => ok(semesters),
      'POST /api/admin/semesters': () => {
        semesters = [...semesters, { ...spring, dropDeadline: '2027-02-20', dropUntil: '2027-02-20' }]
        return ok({ id: 2, message: 'Semester created' })
      },
      'DELETE /api/admin/semesters/1': () => fail(409, 'Semester Fall 2026 has course sections; delete or move them first'),
    })
    renderApp('/admin/semesters')
    const user = userEvent.setup()

    await user.click(await screen.findByRole('button', { name: /^Add semester(:|$)/ }))
    const form = screen.getByRole('form', { name: 'New semester' })
    await user.type(within(form).getByLabelText('Name'), 'Spring 2027')
    await user.type(within(form).getByLabelText('Starts'), '2027-02-01')
    await user.type(within(form).getByLabelText('Ends'), '2027-01-01')
    expect(within(form).getByText('The end date must be after the start date.')).toBeInTheDocument()
    await user.clear(within(form).getByLabelText('Ends'))
    await user.type(within(form).getByLabelText('Ends'), '2027-06-15')
    // The last day to drop is optional, but must lie inside the semester.
    await user.type(within(form).getByLabelText(/Last day to drop/), '2027-07-01')
    expect(within(form).getByText('The last day to drop must be between the start and end dates.')).toBeInTheDocument()
    await user.clear(within(form).getByLabelText(/Last day to drop/))
    await user.type(within(form).getByLabelText(/Last day to drop/), '2027-02-20')
    await user.click(within(form).getByRole('button', { name: 'Save' }))

    expect(await screen.findByText('Spring 2027')).toBeInTheDocument()
    expect(server.calls.find((c) => c.method === 'POST')?.body)
      .toEqual({ academicYearId: 1, name: 'Spring 2027', startDate: '2027-02-01', endDate: '2027-06-15', dropDeadline: '2027-02-20', creditLimit: 19 })
    expect(screen.getByText(/drop until Feb 20, 2027$/)).toBeInTheDocument()
    expect(screen.getByText(/drop until Sep 15, 2026 \(default\)/)).toBeInTheDocument()

    const fallRow = screen.getByText('Fall 2026').closest('li')!
    await user.click(within(fallRow).getByRole('button', { name: /^Delete(:|$)/ }))
    await user.click(within(fallRow).getByRole('button', { name: /^Delete(:|$)/ }))
    expect(await screen.findByRole('alert')).toHaveTextContent('has course sections')
  })
})

describe('exam papers', () => {
  it('approves after confirming and rejects only with a comment', async () => {
    let papers = [{ ...exam(1, 'PENDING'), fileUrl: null, files: [{ id: 6, name: 'midterm.pdf', size: 2048 }] }, exam(2, 'PENDING'), exam(3, 'APPROVED')]
    const server = adminBackend({
      'GET /api/admin/exams': () => ok(papers),
      'GET /api/admin/teachers': () => ok([{ teacherId: 1, firstName: 'Nigar', lastName: 'Huseynova', email: 'n@uni.edu',
        departmentName: null, specializationName: null, academicTitle: null, officeNumber: null }]),
      'POST /api/admin/exams/2/review': (b) => {
        papers = papers.map((p) => p.examId === 2 ? { ...p, status: 'APPROVED' } : p); return ok(b)
      },
      'POST /api/admin/exams/1/review': (b) => {
        papers = papers.map((p) => p.examId === 1 ? { ...p, status: 'REJECTED', adminComment: 'Fix Q3' } : p); return ok(b)
      },
    })
    renderApp('/admin/exams')
    const user = userEvent.setup()

    expect(await screen.findAllByText(/from Nigar Huseynova/)).toHaveLength(2)
    const [second, first] = screen.getAllByRole('article')
    expect(within(first).getByRole('button', { name: 'Download midterm.pdf' })).toBeInTheDocument()
    expect(within(first).queryByRole('link')).not.toBeInTheDocument()
    await user.click(within(second).getByRole('button', { name: /^Approve(:|$)/ }))
    await user.click(within(second).getByRole('button', { name: /^Approve(:|$)/ }))
    await vi.waitFor(() => expect(screen.getAllByRole('article')).toHaveLength(1))

    await user.click(within(first).getByRole('button', { name: /^Reject…/ }))
    expect(within(first).getByRole('button', { name: 'Reject with this comment' })).toBeDisabled()
    await user.type(within(first).getByLabelText(/What should the teacher change/), 'Fix Q3')
    await user.click(within(first).getByRole('button', { name: 'Reject with this comment' }))

    expect(await screen.findByText('Nothing waiting for review.')).toBeInTheDocument()
    expect(server.calls.filter((c) => c.method === 'POST').map((c) => c.body)).toEqual([
      { decision: 'APPROVED', comment: null }, { decision: 'REJECTED', comment: 'Fix Q3' },
    ])
    await user.click(screen.getByLabelText(/Show reviewed papers too/))
    expect(screen.getByText('Comment: Fix Q3')).toBeInTheDocument()
  })
})

describe('final grades on the section page', () => {
  it('reopens submitted grades only with a reason', async () => {
    let current: Section = section(1, { gradesSubmittedAt: '2027-01-20T12:00:00' })
    const server = adminBackend({
      'GET /api/admin/course-sections/1': () => ok(current),
      'GET /api/admin/teachers': () => ok([]),
      'GET /api/admin/class-schedules?courseSectionId=1': () => ok([]),
      'GET /api/admin/course-sections/1/enrollments': () => paged([]),
      'POST /api/admin/course-sections/1/reopen-grades': () => { current = { ...current, gradesSubmittedAt: null }; return ok({ message: 'done' }) },
    })
    renderApp('/admin/sections/1')
    const user = userEvent.setup()

    expect(await screen.findByRole('note')).toHaveTextContent('Final grades submitted on')
    await user.click(screen.getByRole('button', { name: 'Reopen grades…' }))
    expect(screen.getByRole('button', { name: 'Reopen' })).toBeDisabled()
    await user.type(screen.getByLabelText('Why are the grades being reopened?'), 'Wrong HW1 score')
    await user.click(screen.getByRole('button', { name: 'Reopen' }))

    expect(await screen.findByText('not submitted yet')).toBeInTheDocument()
    expect(server.calls.find((c) => c.method === 'POST')?.body).toEqual({ reason: 'Wrong HW1 score' })
  })
})

const entry = (id: number, extra: Partial<AuditEntry>): AuditEntry => ({
  id, at: '2026-09-15T10:30:00', actorUserId: 2, actorEmail: 'nigar@uni.edu', actorRole: 'TEACHER',
  action: 'GRADE_CHANGED', entityType: 'submission', entityId: 7, sectionId: 1, section: 'CS101-A (Fall 2026)',
  subjectUserId: 3, subjectName: 'Ali Valiyev', details: null, reason: null, ...extra,
})

describe('audit log', () => {
  it('shows who changed what, filtered by the section in the address', async () => {
    const server = adminBackend({
      'GET /api/admin/audit?sectionId=1&page=0&size=50': () => ok({ page: 0, size: 50, total: 2, items: [
        entry(2, { details: { before: { score: 8, feedback: 'ok', status: 'GRADED' },
                              after: { score: 9, feedback: 'ok', status: 'GRADED' }, assessment: 'HW1' } }),
        entry(1, { action: 'EXAM_REJECTED', actorEmail: 'admin@uni.edu', actorRole: 'ADMIN', subjectName: 'Nigar Huseynova',
                   details: { examType: 'MIDTERM' }, reason: 'Fix Q3' }),
      ] }),
      'GET /api/admin/course-sections/1': () => ok(section(1)),
    })
    renderApp('/admin/audit?sectionId=1')

    const rows = await screen.findAllByRole('row')
    expect(rows).toHaveLength(3)
    const changed = within(rows[1])
    expect(changed.getByText('Grade changed')).toBeInTheDocument()
    expect(changed.getByText('Ali Valiyev')).toBeInTheDocument()
    expect(changed.getByText('CS101-A (Fall 2026)')).toBeInTheDocument()
    expect(changed.getByText('Score: 8 → 9')).toBeInTheDocument()
    expect(changed.queryByText(/Feedback/)).not.toBeInTheDocument()
    expect(changed.getByText('Assessment: HW1')).toBeInTheDocument()
    const rejected = within(rows[2])
    expect(rejected.getByText('Exam rejected')).toBeInTheDocument()
    expect(rejected.getByText('Reason: Fix Q3')).toBeInTheDocument()
    expect(screen.getByText('1–2 of 2')).toBeInTheDocument()
    expect(server.calls.map((c) => c.path)).toContain('/api/admin/audit?sectionId=1&page=0&size=50')
    // The section filter shows which section it is.
    expect(screen.getByText('CS101 Section A (Fall 2026)')).toBeInTheDocument()
  })

  it('finds a person to filter by', async () => {
    const server = adminBackend({
      'GET /api/admin/audit?page=0&size=50': () => ok({ page: 0, size: 50, total: 0, items: [] }),
      'GET /api/admin/users?q=nig&size=10': () => paged([users[1]]),
      'GET /api/admin/audit?userId=2&page=0&size=50': () => ok({ page: 0, size: 50, total: 1, items: [entry(5, {})] }),
      'GET /api/admin/users/2': () => ok({ id: 2, firstName: 'Nigar', lastName: 'Huseynova', email: 'nigar@uni.edu', role: 'TEACHER', active: true }),
    })
    renderApp('/admin/audit')
    const user = userEvent.setup()

    await user.click(await screen.findByLabelText('Person'))
    await user.paste('nig')
    await user.click(await screen.findByRole('button', { name: /Nigar Huseynova/ }))

    expect(await screen.findByText('1–1 of 1')).toBeInTheDocument()
    expect(server.calls.map((c) => c.path)).toContain('/api/admin/audit?userId=2&page=0&size=50')
    await user.click(screen.getByRole('button', { name: 'Change person' }))
    expect(screen.getByLabelText('Person')).toHaveValue('')
  })

  it('filters by action and pages through older entries', async () => {
    const many = Array.from({ length: 50 }, (_, i) => entry(100 - i, {}))
    const server = adminBackend({
      'GET /api/admin/audit?page=0&size=50': () => ok({ page: 0, size: 50, total: 51, items: many }),
      'GET /api/admin/audit?page=1&size=50': () => ok({ page: 1, size: 50, total: 51, items: [entry(1, { action: 'ACCOUNT_CREATED' })] }),
      'GET /api/admin/audit?action=PASSWORD_RESET&page=0&size=50': () => ok({ page: 0, size: 50, total: 0, items: [] }),
    })
    renderApp('/admin/audit')
    const user = userEvent.setup()

    expect(await screen.findByText('1–50 of 51')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '← Newer' })).toBeDisabled()
    await user.click(screen.getByRole('button', { name: 'Older →' }))
    expect(await within(screen.getByRole('table')).findByText('Account created')).toBeInTheDocument()
    expect(screen.getByText('51–51 of 51')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Older →' })).toBeDisabled()

    await user.selectOptions(screen.getByLabelText('Action'), 'PASSWORD_RESET')
    expect(await screen.findByText('No changes recorded.')).toBeInTheDocument()
    await vi.waitFor(() => expect(server.calls.some((c) => c.path === '/api/admin/audit?action=PASSWORD_RESET&page=0&size=50')).toBe(true))
  })
})

describe('import', () => {
  const { createObjectURL, revokeObjectURL } = URL
  afterEach(() => {
    vi.restoreAllMocks()
    Object.assign(URL, { createObjectURL, revokeObjectURL })
  })

  /** Captures what the page saves as a download. */
  function captureDownloads() {
    const saved: { name: string; blob: Blob }[] = []
    let last: Blob | null = null
    const create = vi.fn((b: Blob) => { last = b; return 'blob:x' })
    Object.assign(URL, { createObjectURL: create, revokeObjectURL: vi.fn() })
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) {
      saved.push({ name: this.download, blob: last! })
    })
    return saved
  }
  const file = (text: string) => new File([text], 'students.csv', { type: 'text/csv' })

  it('checks the file first and lists each row with a problem, saving nothing', async () => {
    const server = adminBackend({
      'POST /api/admin/import/students/check': () => ok({
        kind: 'students', fileName: 'students.csv', rows: 3, okRows: 1, fileProblems: [], canImport: false,
        problems: [{ row: 3, message: 'Unknown specialization "Nowhere".' }, { row: 4, message: 'Same email as row 2.' }],
      }),
    })
    renderApp('/admin/import')
    const user = userEvent.setup()

    await user.upload(await screen.findByLabelText(/CSV file/), file('a,b'))

    const check = await screen.findByLabelText('Check')
    expect(within(check).getByRole('status')).toHaveTextContent('3 rows checked: 1 OK, 2 with problems.')
    expect(within(check).getByRole('row', { name: '4 Same email as row 2.' })).toBeInTheDocument()
    expect(within(check).queryByRole('button', { name: /Import/ })).not.toBeInTheDocument()
    const sent = server.calls.find((c) => c.method === 'POST')?.body as FormData
    expect((sent.get('file') as File).name).toBe('students.csv')
    expect(server.calls.filter((c) => c.path === '/api/admin/import/students')).toHaveLength(0)
  })

  it('imports a clean file after confirming and offers the login codes once', async () => {
    const saved = captureDownloads()
    const server = adminBackend({
      'POST /api/admin/import/students/check': () => ok({
        kind: 'students', fileName: 'students.csv', rows: 2, okRows: 2, fileProblems: [], problems: [], canImport: true,
      }),
      'POST /api/admin/import/students': () => ok({
        kind: 'students', fileName: 'students.csv', imported: 2, accounts: [
          { firstName: 'Aysel', lastName: 'Mammadova', email: 'aysel@uni.edu', universityNumber: '2026-0101', code: 'ABCD-EFGH-JKMN', expiresAt: '2026-09-17T12:00:00' },
          { firstName: 'Kamal', lastName: 'Aliyev, Jr', email: 'kamal@uni.edu', universityNumber: '2026-0102', code: 'PQRS-TUVW-XYZ2', expiresAt: '2026-09-17T12:00:00' },
        ],
      }),
    })
    renderApp('/admin/import')
    const user = userEvent.setup()

    await user.upload(await screen.findByLabelText(/CSV file/), file('a,b'))
    await user.click(await screen.findByRole('button', { name: 'Import 2 students' }))
    expect(server.calls.filter((c) => c.path === '/api/admin/import/students')).toHaveLength(0)
    await user.click(screen.getByRole('button', { name: 'Import' }))

    expect(await screen.findByText('Imported 2 students from students.csv.')).toBeInTheDocument()
    expect(screen.getByText(/The file contains login codes: hand them out, then delete it./)).toBeInTheDocument()

    // Leaving without the codes asks first.
    await user.click(screen.getByRole('button', { name: 'Import another file' }))
    expect(screen.getByText(/cannot be shown again/)).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Download 2 login codes' }))
    expect(saved[0].name).toBe('login-codes-students.csv')
    expect(await saved[0].blob.text()).toBe(
      'firstName,lastName,email,universityNumber,loginCode,validUntil\r\n'
      + 'Aysel,Mammadova,aysel@uni.edu,2026-0101,ABCD-EFGH-JKMN,2026-09-17T12:00:00\r\n'
      + 'Kamal,"Aliyev, Jr",kamal@uni.edu,2026-0102,PQRS-TUVW-XYZ2,2026-09-17T12:00:00\r\n')
  })

  it('shows the columns of each kind and downloads its template', async () => {
    const saved = captureDownloads()
    adminBackend({ 'GET /api/admin/import/sections/template': () => text('courseCode,semester,sectionCode,capacity\r\n') })
    renderApp('/admin/import')
    const user = userEvent.setup()

    await user.selectOptions(await screen.findByLabelText('What to import'), 'sections')
    expect(screen.getByText('courseCode, semester, sectionCode')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Download the template' }))

    await vi.waitFor(() => expect(saved[0]?.name).toBe('sections-template.csv'))
    expect(await saved[0].blob.text()).toBe('courseCode,semester,sectionCode,capacity\r\n')
  })

  it('explains a file that cannot be read', async () => {
    adminBackend({
      'POST /api/admin/import/students/check': () => ok({
        kind: 'students', fileName: 'students.csv', rows: 0, okRows: 0, problems: [], canImport: false,
        fileProblems: ['The file is not UTF-8 text. In Excel, save it as "CSV UTF-8".'],
      }),
    })
    renderApp('/admin/import')
    const user = userEvent.setup()

    await user.upload(await screen.findByLabelText(/CSV file/), file('x'))

    expect(await screen.findByText(/save it as "CSV UTF-8"/)).toBeInTheDocument()
    expect(screen.getByRole('alert')).toHaveTextContent('This file cannot be imported:')
  })
})

describe('message reports', () => {
  const report = { reportId: 1, messageId: 30, conversationId: 4, messageText: 'You are useless', fileUrl: null, linkedTask: null, senderDeleted: false,
    sentAt: '2026-09-10T10:00:00', senderId: 2, senderName: 'Nigar Huseynova', senderRole: 'TEACHER', reportedById: 3,
    reportedByName: 'Ali Valiyev', reason: 'Insulting', reportedAt: '2026-09-10T11:00:00' }

  it('shows what a deleted message said, and does not call a link without text deleted', async () => {
    adminBackend({
      'GET /api/admin/messages/reports': () => paged([{ ...report, senderDeleted: true },
        { ...report, reportId: 2, messageId: 31, senderName: 'Sam Smith', messageText: null, fileUrl: 'https://x.example/a' }]),
      'GET /api/admin/messages/blocked-words': () => ok([]),
    })
    renderApp('/admin/messages')

    const deleted = await screen.findByRole('article', { name: /Nigar Huseynova/ })
    expect(within(deleted).getByText('You are useless')).toBeInTheDocument()
    expect(within(deleted).getByText(/already deleted/)).toBeInTheDocument()
    const link = screen.getByRole('article', { name: /Sam Smith/ })
    expect(within(link).getByText(/x\.example/)).toBeInTheDocument()
    expect(within(link).queryByText(/already deleted/)).not.toBeInTheDocument()
  })

  it('removes a reported message only with a reason, and manages the blocked words', async () => {
    let reports = [report]
    let words = [{ id: 1, word: 'idiot*' }]
    const server = adminBackend({
      'GET /api/admin/messages/reports': () => paged(reports),
      'POST /api/admin/messages/30/remove': () => { reports = []; return ok({ message: 'Message removed' }) },
      'GET /api/admin/messages/blocked-words': () => ok(words),
      'POST /api/admin/messages/blocked-words': (b) => {
        words = [...words, { id: 2, word: (b as { text: string }).text }]
        return ok(words[1])
      },
    })
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    renderApp('/admin/messages')
    const user = userEvent.setup()

    const card = await screen.findByRole('article', { name: /Nigar Huseynova/ })
    expect(within(card).getByText('You are useless')).toBeInTheDocument()
    expect(within(card).getByRole('button', { name: /^Remove message(:|$)/ })).toBeDisabled()
    await user.type(within(card).getByLabelText('Reason for removing'), 'Insulting a student')
    await user.click(within(card).getByRole('button', { name: /^Remove message(:|$)/ }))
    expect(await screen.findByText('No open reports.')).toBeInTheDocument()
    expect(server.calls.find((c) => c.path === '/api/admin/messages/30/remove')?.body).toEqual({ text: 'Insulting a student' })

    expect(await screen.findByText('idiot*')).toBeInTheDocument()
    await user.type(screen.getByLabelText('Word or phrase'), 'lazybones')
    await user.click(screen.getByRole('button', { name: 'Add' }))
    expect(await screen.findByText('lazybones')).toBeInTheDocument()
  })
})
