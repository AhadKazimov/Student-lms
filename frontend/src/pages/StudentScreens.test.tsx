import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import type { MyAssessment, OpenSection } from '../api/types'
import { fail, ok, paged } from '../test/fakeServer'
import { renderApp } from '../test/renderApp'
import { ali, assessment, cs101, emailOff, nigar, section, studentBackend } from '../test/student'

afterEach(() => vi.unstubAllGlobals())

describe('timetable', () => {
  it('puts each class under its day', async () => {
    studentBackend({})
    renderApp('/timetable')

    const monday = await screen.findByLabelText('Monday')
    expect(within(monday).getByText('09:00–10:30')).toBeInTheDocument()
    expect(within(monday).getByText(/Room 101, Main Building/)).toBeInTheDocument()
    expect(within(screen.getByLabelText('Tuesday')).getByText('No classes')).toBeInTheDocument()
    expect(screen.queryByLabelText('Saturday')).not.toBeInTheDocument()
  })

  it('explains an empty timetable', async () => {
    studentBackend({ 'GET /api/student/schedule': () => ok([]) })
    renderApp('/timetable')

    expect(await screen.findByText(/No classes yet/)).toBeInTheDocument()
  })

  it('shows an error with a retry', async () => {
    studentBackend({ 'GET /api/student/schedule': () => fail(500, 'Database down') })
    renderApp('/timetable')

    expect(await screen.findByRole('alert')).toHaveTextContent('Database down')
    expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument()
  })
})

describe('course page', () => {
  it('shows graded work with score and feedback', async () => {
    studentBackend({
      'GET /api/student/assessments/1': () => ok([assessment(1, 'Midterm', {
        submission: { submissionId: 9, status: 'GRADED', submittedAt: '2026-09-11T12:00:00', late: false,
                      score: 87, feedback: 'Good work', fileUrl: null, textAnswer: 'my answer' },
      })]),
    })
    renderApp('/courses/1')

    const card = await screen.findByRole('article', { name: 'Midterm' })
    expect(within(card).getByText('Graded')).toBeInTheDocument()
    expect(within(card).getByText(/Score: 87 \/ 100/)).toBeInTheDocument()
    expect(within(card).getByText(/Good work/)).toBeInTheDocument()
    expect(within(card).queryByRole('button', { name: 'Submit work' })).not.toBeInTheDocument()
  })

  it('submits work and then shows it as submitted', async () => {
    let list: MyAssessment[] = [assessment(2, 'Homework 1')]
    const server = studentBackend({
      'GET /api/student/assessments/1': () => ok(list),
      'POST /api/student/submit': () => {
        list = [assessment(2, 'Homework 1', { submission: { submissionId: 5, status: 'SUBMITTED',
          submittedAt: '2026-09-12T10:00:00', late: false, score: null, feedback: null, fileUrl: 'https://x.test/a.pdf', textAnswer: null } })]
        return ok({ submissionId: 5, assessmentTitle: 'Homework 1', status: 'SUBMITTED', late: false })
      },
    })
    renderApp('/courses/1')
    const user = userEvent.setup()

    await user.click(await screen.findByRole('button', { name: 'Submit work' }))
    const submit = screen.getByRole('button', { name: 'Submit' })
    expect(submit).toBeDisabled()
    await user.type(screen.getByLabelText('Link to your file'), 'not a link')
    expect(screen.getByText('The link must start with http:// or https://')).toBeInTheDocument()
    await user.clear(screen.getByLabelText('Link to your file'))
    await user.type(screen.getByLabelText('Link to your file'), 'https://x.test/a.pdf')
    await user.click(submit)

    const card = await screen.findByRole('article', { name: 'Homework 1' })
    expect(await within(card).findByText('Submitted')).toBeInTheDocument()
    expect(server.calls.find((c) => c.method === 'POST')?.body).toEqual({ assessmentId: 2, fileUrl: 'https://x.test/a.pdf' })
  })

  it("shows the backend's reason when a submission is refused", async () => {
    studentBackend({
      'GET /api/student/assessments/1': () => ok([assessment(2, 'Homework 1')]),
      'POST /api/student/submit': () => fail(409, 'You have already submitted this assessment'),
    })
    renderApp('/courses/1')
    const user = userEvent.setup()

    await user.click(await screen.findByRole('button', { name: 'Submit work' }))
    await user.type(screen.getByLabelText('Answer'), 'my answer')
    await user.click(screen.getByRole('button', { name: 'Submit' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('You have already submitted this assessment')
  })

  it('warns that work past its due date will be late', async () => {
    studentBackend({ 'GET /api/student/assessments/1': () => ok([assessment(2, 'Old', { dueDate: '2020-01-01T00:00:00' })]) })
    renderApp('/courses/1')
    const user = userEvent.setup()

    expect(await screen.findByText('Past due')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Submit work' }))
    expect(screen.getByText(/will be marked late/)).toBeInTheDocument()
  })

  it('lists materials and the grade breakdown on their tabs', async () => {
    studentBackend({
      'GET /api/student/assessments/1': () => ok([]),
      'GET /api/student/materials/1': () => ok([{ materialId: 1, title: 'Week 1 slides', description: 'Intro',
        fileUrl: 'https://x.test/w1.pdf', materialType: 'LECTURE', courseSectionCode: 'A' }]),
      'GET /api/student/grade/1': () => ok({ studentId: 1, courseSectionId: 1, finalGrade: 26.1, letterGrade: 'F',
        breakdown: [{ title: 'Midterm', type: 'MIDTERM', score: 87, maxPoints: 100, weight: 30, contribution: 26.1, status: 'GRADED' },
                    { title: 'Final', type: 'FINAL', score: null, maxPoints: 100, weight: 70, contribution: 0, status: 'NOT_SUBMITTED' }] }),
    })
    renderApp('/courses/1')
    const user = userEvent.setup()

    await user.click(await screen.findByRole('tab', { name: 'Materials' }))
    expect(await screen.findByRole('link', { name: 'Week 1 slides' })).toHaveAttribute('href', 'https://x.test/w1.pdf')

    await user.click(screen.getByRole('tab', { name: 'Grade' }))
    expect(await screen.findByText('26.1 F')).toBeInTheDocument()
    expect(screen.getByRole('cell', { name: '87 / 100' })).toBeInTheDocument()
    expect(screen.getByText('87%')).toBeInTheDocument()
    expect(screen.getByText('26.1 of 30 points graded so far')).toBeInTheDocument()
  })

  it('rates a teacher once', async () => {
    const server = studentBackend({
      'GET /api/student/assessments/1': () => ok([]),
      'POST /api/student/feedback': () => ok({ feedbackId: 1 }),
    })
    renderApp('/courses/1?tab=teachers')
    const user = userEvent.setup()

    const card = await screen.findByRole('article', { name: nigar.name })
    expect(within(card).getByRole('button', { name: 'Send rating' })).toBeDisabled()
    await user.click(within(card).getByRole('radio', { name: '4 of 5' }))
    await user.type(within(card).getByLabelText('Comment (optional)'), ' Clear lectures ')
    await user.click(within(card).getByRole('button', { name: 'Send rating' }))

    expect(await within(card).findByText('Thank you, your rating was saved.')).toBeInTheDocument()
    expect(server.calls.find((c) => c.method === 'POST')?.body)
      .toEqual({ teacherId: 7, courseSectionId: 1, rating: 4, comment: 'Clear lectures' })
  })

  it('says so for a section the student is not in', async () => {
    studentBackend({})
    renderApp('/courses/99')

    expect(await screen.findByRole('alert')).toHaveTextContent('You are not enrolled in this course section.')
  })
})

describe('enroll', () => {
  it('pages through many sections', async () => {
    const server = studentBackend({
      'GET /api/student/sections/open': () => paged([section(1, 'CS101')], 0, 1, 2),
      'GET /api/student/sections/open?page=1': () => paged([section(2, 'MA201')], 1, 1, 2),
    })
    renderApp('/enroll')
    const user = userEvent.setup()

    expect(await screen.findByText('1–1 of 2')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Next →' }))

    expect(await screen.findByRole('article', { name: 'MA201 section A' })).toBeInTheDocument()
    expect(screen.getByText('2–2 of 2')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Next →' })).toBeDisabled()
    expect(server.calls.at(-1)?.path).toBe('/api/student/sections/open?page=1')
  })

  it('shows seats, full sections, clashes and the student own status', async () => {
    studentBackend({
      'GET /api/student/sections/open': () => paged([
        section(1, 'CS101', { myEnrollmentStatus: 'ACTIVE' }),
        section(2, 'MA201', { seatsLeft: 0, capacity: 20, enrolled: 20 }),
        section(3, 'PH101', { classes: [{ dayOfWeek: 'MONDAY', startTime: '10:00:00', endTime: '11:00:00', building: 'B', roomNumber: '2' }] }),
        section(4, 'HI101', { myEnrollmentStatus: 'DROPPED' }),
      ]),
    })
    renderApp('/enroll')

    expect(within(await screen.findByRole('article', { name: 'CS101 section A' })).getByText(/Enrolled/)).toBeInTheDocument()
    expect(within(screen.getByRole('article', { name: 'MA201 section A' })).getByText('Full')).toBeInTheDocument()
    const ph = screen.getByRole('article', { name: 'PH101 section A' })
    expect(within(ph).getByText(/Time clash with CS101 \(Monday 09:00–10:30\)/)).toBeInTheDocument()
    expect(within(ph).getByText('25 of 30 seats left', { exact: false })).toBeInTheDocument()
    expect(within(screen.getByRole('article', { name: 'HI101 section A' })).getByText(/Ask an admin to reinstate you/)).toBeInTheDocument()
  })

  it('enrolls and refreshes the list', async () => {
    let sections: OpenSection[] = [section(5, 'CS201')]
    const server = studentBackend({
      'GET /api/student/sections/open': () => paged(sections),
      'POST /api/student/enroll': () => {
        sections = [section(5, 'CS201', { myEnrollmentStatus: 'ACTIVE', seatsLeft: 24, enrolled: 6 })]
        return ok({ enrollmentId: 2 })
      },
    })
    renderApp('/enroll')
    const user = userEvent.setup()

    await user.click(await screen.findByRole('button', { name: 'Enroll' }))

    expect(await screen.findByText(/Enrolled/)).toBeInTheDocument()
    expect(server.calls.find((c) => c.method === 'POST')?.body).toEqual({ courseSectionId: 5 })
  })

  it('filters by search text', async () => {
    // The server searches: there may be far too many sections to load them all.
    const server = studentBackend({
      'GET /api/student/sections/open': () => paged([section(1, 'CS101'), section(2, 'MA201')]),
      'GET /api/student/sections/open?q=ma2': () => paged([section(2, 'MA201')]),
    })
    renderApp('/enroll')
    const user = userEvent.setup()

    await user.click(await screen.findByLabelText('Search'))
    await user.paste('ma2')

    expect(await screen.findByRole('article', { name: 'MA201 section A' })).toBeInTheDocument()
    expect(screen.queryByRole('article', { name: 'CS101 section A' })).not.toBeInTheDocument()
    expect(server.calls.some((c) => c.path === '/api/student/sections/open?q=ma2')).toBe(true)
  })
})

describe('attendance and transcript', () => {
  it('shows the rate and counts per course', async () => {
    studentBackend({
      'GET /api/student/attendance': () => ok([{ courseSectionId: 1, courseCode: 'CS101', courseName: 'Intro', sectionCode: 'A',
        present: 3, late: 1, excused: 0, absent: 1, total: 5, attendanceRate: 80,
        records: [{ date: '2026-09-07', dayOfWeek: 'MONDAY', startTime: '09:00:00', endTime: '10:30:00', status: 'ABSENT', note: 'sick' }] }]),
    })
    renderApp('/attendance')

    expect(await screen.findByText('80%')).toBeInTheDocument()
    expect(screen.getByText('3 present')).toBeInTheDocument()
    expect(screen.getByText('1 absent')).toBeInTheDocument()
    expect(screen.getByText('sick')).toBeInTheDocument()
  })

  it('shows GPA, credits and courses', async () => {
    studentBackend({
      'GET /api/student/transcript': () => ok({ studentId: 1, cumulativeGpa: 3.25, totalCreditsCompleted: 12,
        courses: [{ courseCode: 'CS101', courseName: 'Intro', credits: 3, sectionCode: 'A', finalGrade: 91.5, letterGrade: 'A' }] }),
    })
    renderApp('/transcript')

    expect(await screen.findByText('3.25')).toBeInTheDocument()
    expect(screen.getByText('12')).toBeInTheDocument()
    expect(screen.getByRole('cell', { name: '91.5' })).toBeInTheDocument()
  })
})

describe('courses and dashboard', () => {
  it('lists courses by semester with status and grade', async () => {
    studentBackend({
      'GET /api/student/enrollments': () => ok([cs101, { ...cs101, enrollmentId: 2, courseSectionId: 2, courseCode: 'MA101',
        semester: 'Spring 2026', status: 'DROPPED', finalGrade: 72.5, letterGrade: 'C' }]),
    })
    renderApp('/courses')

    expect(await screen.findByRole('heading', { name: 'Fall 2026' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Spring 2026' })).toBeInTheDocument()
    expect(screen.getByText('Dropped')).toBeInTheDocument()
    expect(screen.getByText('72.5 C')).toBeInTheDocument()
  })

  it('shows upcoming work and the latest grade', async () => {
    studentBackend({
      'GET /api/student/assessments/1': () => ok([
        assessment(1, 'Essay'),
        assessment(2, 'Quiz', { submission: { submissionId: 1, status: 'GRADED', submittedAt: '2026-09-11T12:00:00',
          late: false, score: 18, feedback: null, fileUrl: null, textAnswer: 'x' }, maxPoints: 20 }),
      ]),
    })
    renderApp('/')

    expect(await screen.findByRole('link', { name: 'CS101: Essay' })).toBeInTheDocument()
    expect(screen.getByText('18 / 20')).toBeInTheDocument()
  })
})

describe('account', () => {
  it('turns emails off and on, except login codes', async () => {
    let off: string[] = []
    const server = studentBackend({
      'PUT /api/account/email-settings': (body) => {
        off = (body as { off: string[] }).off
        return ok({ ...emailOff, kinds: emailOff.kinds.map((k) => ({ ...k, on: !off.includes(k.kind) })) })
      },
    })
    renderApp('/account')
    const user = userEvent.setup()

    const card = await screen.findByRole('form', { name: 'Emails' })
    expect(within(card).getByText('The LMS does not send email yet. Your choices apply once it does.')).toBeInTheDocument()
    expect(within(card).getByRole('checkbox', { name: /Login codes/ })).toBeDisabled()
    expect(within(card).getByRole('button', { name: 'Save email choices' })).toBeDisabled()

    await user.click(within(card).getByRole('checkbox', { name: 'You were marked absent' }))
    await user.click(within(card).getByRole('button', { name: 'Save email choices' }))

    expect(await within(screen.getByRole('form', { name: 'Emails' })).findByRole('status')).toHaveTextContent('Saved.')
    expect(server.calls.find((c) => c.method === 'PUT')?.body).toEqual({ off: ['ABSENT'] })
    expect(screen.getByRole('checkbox', { name: 'You were marked absent' })).not.toBeChecked()
  })

  it('checks the new password before sending it', async () => {
    const server = studentBackend({ 'POST /api/account/password': () => ok({ message: 'Password changed', token: 'tok-2' }) })
    renderApp('/account')
    const user = userEvent.setup()

    await user.type(await screen.findByLabelText('Current password'), 'old-secret')
    await user.type(screen.getByLabelText('New password'), 'short')
    expect(screen.getByText('The new password must be at least 8 characters.')).toBeInTheDocument()
    await user.clear(screen.getByLabelText('New password'))
    await user.type(screen.getByLabelText('New password'), 'new-secret-1')
    await user.type(screen.getByLabelText('New password again'), 'new-secret-2')
    expect(screen.getByText('The two new passwords do not match.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Change password' })).toBeDisabled()

    await user.clear(screen.getByLabelText('New password again'))
    await user.type(screen.getByLabelText('New password again'), 'new-secret-1')
    await user.click(screen.getByRole('button', { name: 'Change password' }))

    expect(await screen.findByText('Password changed. You are logged out everywhere else.')).toBeInTheDocument()
    expect(server.calls.find((c) => c.method === 'POST')?.body).toEqual({ currentPassword: 'old-secret', newPassword: 'new-secret-1' })
    // The old token stops working: this session goes on with the new one.
    expect(server.calls.at(-1)?.headers.Authorization).toBe('Bearer tok-2')
    expect(screen.getByLabelText('Current password')).toHaveValue('')
  })

  it('shows a wrong current password', async () => {
    studentBackend({ 'POST /api/account/password': () => fail(400, 'Current password is incorrect') })
    renderApp('/account')
    const user = userEvent.setup()

    await user.type(await screen.findByLabelText('Current password'), 'nope-nope')
    await user.type(screen.getByLabelText('New password'), 'new-secret-1')
    await user.type(screen.getByLabelText('New password again'), 'new-secret-1')
    await user.click(screen.getByRole('button', { name: 'Change password' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Current password is incorrect')
  })
})

describe('messages', () => {
  it('opens a conversation, tells mine from theirs, and sends', async () => {
    const messages = [{ messageId: 1, conversationId: 4, senderId: 2, senderName: 'Nigar Huseynova', messageText: 'Hello Ali',
      fileUrl: null, sentAt: '2026-09-10T10:00:00', isRead: true }]
    const server = studentBackend({
      'GET /api/messages/conversations': () => paged([{ conversationId: 4, otherUserId: 2, otherUserName: 'Nigar Huseynova',
        otherUserRole: 'TEACHER', lastMessage: 'Hello Ali', lastMessageAt: '2026-09-10T10:00:00', unreadCount: 1, createdAt: null }]),
      'GET /api/messages/conversations/4': () => ok({ items: messages, hasOlder: false }),
      'POST /api/messages/conversations/4': (body) => {
        const m = { ...messages[0], messageId: 2, senderId: 3, senderName: 'Ali Valiyev', messageText: (body as { messageText: string }).messageText }
        messages.push(m)
        return ok(m)
      },
    })
    renderApp('/messages')
    const user = userEvent.setup()

    expect(await screen.findByLabelText('1 unread')).toBeInTheDocument()
    await user.click(screen.getByRole('link', { name: /Nigar Huseynova/ }))
    expect((await screen.findAllByText('Hello Ali')).length).toBeGreaterThan(0)

    await user.type(screen.getByLabelText('Message'), 'Thank you!{Enter}')

    const mine = await screen.findByText('Thank you!')
    expect(mine.closest('.bubble')).toHaveClass('mine')
    expect(server.calls.find((c) => c.method === 'POST')?.body).toEqual({ messageText: 'Thank you!' })
  })

  it('shows the newest messages and goes back to older ones on request', async () => {
    const msg = (id: number) => ({ messageId: id, conversationId: 4, senderId: 2, senderName: 'Nigar Huseynova',
      messageText: `Message ${id}`, fileUrl: null, sentAt: '2026-09-10T10:00:00', isRead: true })
    const server = studentBackend({
      'GET /api/messages/conversations': () => paged([{ conversationId: 4, otherUserId: 2, otherUserName: 'Nigar Huseynova',
        otherUserRole: 'TEACHER', lastMessage: 'Message 3', lastMessageAt: '2026-09-10T10:00:00', unreadCount: 0, createdAt: null }]),
      'GET /api/messages/conversations/4': () => ok({ items: [msg(2), msg(3)], hasOlder: true }),
      'GET /api/messages/conversations/4?before=2': () => ok({ items: [msg(1)], hasOlder: false }),
    })
    renderApp('/messages/4')
    const user = userEvent.setup()

    expect(await screen.findByText('Message 2')).toBeInTheDocument()
    expect(screen.queryByText('Message 1')).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Show older messages' }))

    expect(await screen.findByText('Message 1')).toBeInTheDocument()
    const shown = screen.getAllByText(/^Message \d$/).filter((e) => e.closest('.bubble')).map((e) => e.textContent)
    expect(shown).toEqual(['Message 1', 'Message 2', 'Message 3'])
    expect(screen.queryByRole('button', { name: 'Show older messages' })).not.toBeInTheDocument()
    expect(server.calls.map((c) => c.path)).toContain('/api/messages/conversations/4?before=2')
  })

  it('finds a person and starts a conversation', async () => {
    const server = studentBackend({
      'GET /api/messages/conversations': () => paged([]),
      'GET /api/messages/users?query=ni': () => ok([{ userId: 2, fullName: 'Nigar Huseynova', email: 'n@uni.edu', role: 'TEACHER' }]),
      'POST /api/messages/conversations': () => ok({ conversationId: 8, otherUserId: 2, otherUserName: 'Nigar Huseynova',
        otherUserRole: 'TEACHER', lastMessage: null, lastMessageAt: null, unreadCount: 0, createdAt: null }),
      'GET /api/messages/conversations/8': () => ok({ items: [], hasOlder: false }),
    })
    renderApp('/messages')
    const user = userEvent.setup()

    await user.type(await screen.findByLabelText('New message to'), 'ni')
    await user.click(await screen.findByRole('button', { name: 'Nigar Huseynova' }))

    expect(await screen.findByText('No messages yet. Say hello!')).toBeInTheDocument()
    expect(server.calls.find((c) => c.method === 'POST')?.body).toEqual({ recipientId: 2 })
  })
})

describe('choosing a new password after a one-time code', () => {
  it('shows only the new-password screen until it is saved, then the app', async () => {
    let mustChange = true
    const server = studentBackend({
      'GET /api/account/me': () => ok({ ...ali, mustChangePassword: mustChange }),
      'POST /api/account/password': () => { mustChange = false; return ok({ message: 'Password changed', token: 'tok-2' }) },
    })
    renderApp('/')
    const user = userEvent.setup()

    expect(await screen.findByRole('heading', { name: 'Choose a new password' })).toBeInTheDocument()
    expect(screen.queryByRole('navigation', { name: 'Main' })).not.toBeInTheDocument()
    await user.type(screen.getByLabelText('New password'), 'my-own-secret')
    await user.type(screen.getByLabelText('New password again'), 'my-own-secret')
    await user.click(screen.getByRole('button', { name: 'Save and continue' }))

    expect(await screen.findByRole('navigation', { name: 'Main' })).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Choose a new password' })).not.toBeInTheDocument()
    expect(server.calls.find((c) => c.method === 'POST')?.body).toEqual({ currentPassword: null, newPassword: 'my-own-secret' })
  })
})
