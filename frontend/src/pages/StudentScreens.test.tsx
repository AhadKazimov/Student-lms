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
                      score: 87, feedback: 'Good work', fileUrl: null, textAnswer: 'my answer', files: [], version: 0, canChange: false },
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
          submittedAt: '2026-09-12T10:00:00', late: false, score: null, feedback: null, fileUrl: 'https://x.test/a.pdf', textAnswer: null, files: [], version: 0, canChange: false } })]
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

  it('hands in files, after checking them', async () => {
    const server = studentBackend({
      'GET /api/student/assessments/1': () => ok([assessment(2, 'Homework 1')]),
      'POST /api/student/submit': () => ok({}),
    })
    renderApp('/courses/1')
    const user = userEvent.setup({ applyAccept: false })
    await user.click(await screen.findByRole('button', { name: 'Submit work' }))

    const picker = screen.getByLabelText('Attach files')
    await user.upload(picker, [new File(['x'], 'essay.pdf'), new File(['x'], 'run.exe'), new File([], 'blank.txt')])
    expect(screen.getByText('Files of this type are not accepted: run.exe')).toBeInTheDocument()
    expect(screen.getByText('The file is empty: blank.txt')).toBeInTheDocument()
    await user.upload(picker, [1, 2, 3, 4, 5].map((n) => new File(['x'], `page${n}.png`)))
    expect(screen.getByText('You can attach at most 5 files.')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Remove page4.png' }))
    expect(within(screen.getByRole('list', { name: 'Chosen files' })).getAllByRole('listitem')).toHaveLength(4)
    await user.click(screen.getByRole('button', { name: 'Submit' }))

    await vi.waitFor(() => expect(server.calls.some((c) => c.method === 'POST')).toBe(true))
    const form = server.calls.find((c) => c.method === 'POST')!.body as FormData
    expect(form.get('assessmentId')).toBe('2')
    expect(form.get('textAnswer')).toBeNull()
    expect(form.getAll('files').map((f) => (f as File).name)).toEqual(['essay.pdf', 'page1.png', 'page2.png', 'page3.png'])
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

  it('replaces handed-in work: another answer, one file out and one in', async () => {
    let submission: MyAssessment['submission'] = { submissionId: 5, status: 'SUBMITTED', submittedAt: '2026-09-12T10:00:00', late: false,
      score: null, feedback: null, fileUrl: null, textAnswer: 'Frist try', version: 3, canChange: true,
      files: [{ id: 7, name: 'wrong.pdf', size: 10 }, { id: 8, name: 'keep.pdf', size: 10 }] }
    const server = studentBackend({
      'GET /api/student/assessments/1': () => ok([assessment(2, 'Homework 1', { dueDate: '2099-01-01T00:00:00', submission })]),
      'PUT /api/student/submissions/5': () => {
        submission = { ...submission!, textAnswer: 'First try', version: 4, files: [{ id: 8, name: 'keep.pdf', size: 10 }, { id: 9, name: 'right.pdf', size: 10 }] }
        return ok({ submissionId: 5 })
      },
    })
    renderApp('/courses/1')
    const user = userEvent.setup()

    await user.click(await screen.findByRole('button', { name: 'Change work: Homework 1' }))
    const answer = screen.getByLabelText('Answer')
    expect(answer).toHaveValue('Frist try')
    expect(answer).toHaveFocus()
    await user.clear(answer)
    await user.type(answer, 'First try')
    await user.click(screen.getByRole('button', { name: 'Remove wrong.pdf' }))
    await user.upload(screen.getByLabelText('Attach files'), new File(['x'], 'right.pdf'))
    await user.click(screen.getByRole('button', { name: 'Save changes' }))

    expect(await screen.findByText('First try')).toBeInTheDocument()
    expect(screen.getByText(/right\.pdf/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Save changes' })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Change work: Homework 1' })).toHaveFocus()
    const form = server.calls.find((c) => c.method === 'PUT')?.body as FormData
    expect([form.get('textAnswer'), form.get('version'), form.getAll('removeFiles')]).toEqual(['First try', '3', ['7']])
    expect(form.getAll('files').map((f) => (f as File).name)).toEqual(['right.pdf'])
  })

  it('offers no change once the server says so or the due date passes, and Cancel keeps the work as it was', async () => {
    const submission = { submissionId: 5, status: 'SUBMITTED', submittedAt: '2019-09-12T10:00:00', late: false, score: null,
      feedback: null, fileUrl: null, textAnswer: 'My answer', files: [], version: 0 }
    studentBackend({
      'GET /api/student/assessments/1': () => ok([
        assessment(2, 'Closed', { dueDate: null, submission: { ...submission, canChange: false } }),
        assessment(3, 'Due', { dueDate: '2020-01-01T00:00:00', submission: { ...submission, canChange: true } }),
        assessment(4, 'Open', { dueDate: null, submission: { ...submission, canChange: true } })]),
    })
    renderApp('/courses/1')
    const user = userEvent.setup()

    await user.click(await screen.findByRole('button', { name: /^Change work/ })) // only one of the three
    const card = screen.getByRole('article', { name: 'Open' })
    await user.type(within(card).getByLabelText('Answer'), ' and more')
    await user.click(within(card).getByRole('button', { name: 'Cancel' }))
    expect(within(card).getByText('My answer')).toBeInTheDocument()
    await user.click(within(card).getByRole('button', { name: /^Change work/ }))
    expect(within(card).getByLabelText('Answer')).toHaveValue('My answer')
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
        fileUrl: 'https://x.test/w1.pdf', materialType: 'LECTURE', courseSectionCode: 'A',
        files: [{ id: 3, name: 'exercises.zip', size: 2048 }] }]),
      'GET /api/student/grade/1': () => ok({ studentId: 1, courseSectionId: 1, finalGrade: 26.1, letterGrade: 'F', gradedPercent: 87, gradedLetter: 'B',
        breakdown: [{ title: 'Midterm', type: 'MIDTERM', score: 87, maxPoints: 100, weight: 30, contribution: 26.1, status: 'GRADED' },
                    { title: 'Final', type: 'FINAL', score: null, maxPoints: 100, weight: 70, contribution: 0, status: 'NOT_SUBMITTED' }] }),
    })
    renderApp('/courses/1')
    const user = userEvent.setup()

    await user.click(await screen.findByRole('tab', { name: 'Materials' }))
    expect(await screen.findByRole('link', { name: 'Week 1 slides' })).toHaveAttribute('href', 'https://x.test/w1.pdf')
    expect(screen.getByRole('button', { name: 'Download exercises.zip' })).toBeInTheDocument()

    await user.click(screen.getByRole('tab', { name: 'Grade' }))
    // Mid-term: the grade on graded work leads; the total so far (ungraded work as 0) has no alarming letter.
    expect(await screen.findByText('87% B')).toBeInTheDocument()
    expect(screen.getByText('on the 30% of the course graded so far')).toBeInTheDocument()
    expect(screen.getByText('26.1 / 100')).toBeInTheDocument()
    expect(screen.queryByText(/ F$/)).not.toBeInTheDocument()
    expect(screen.getByRole('cell', { name: '87 / 100' })).toBeInTheDocument()
  })

  it('shows the course grade once everything is graded, and a dash before anything is', async () => {
    let lines = [{ title: 'Final', type: 'FINAL', score: 91, maxPoints: 100, weight: 100, contribution: 91, status: 'GRADED' }]
    studentBackend({
      'GET /api/student/assessments/1': () => ok([]),
      'GET /api/student/grade/1': () => ok({ studentId: 1, courseSectionId: 1, finalGrade: lines[0].contribution,
        letterGrade: lines[0].score === null ? 'F' : 'A', breakdown: lines }),
    })
    const { unmount } = renderApp('/courses/1?tab=grade')
    expect(await screen.findByText('91 A')).toBeInTheDocument()
    unmount()

    lines = [{ ...lines[0], score: null as unknown as number, contribution: 0, status: 'SUBMITTED_NOT_GRADED' }]
    renderApp('/courses/1?tab=grade')
    expect(await screen.findByText('Nothing graded yet')).toBeInTheDocument()
    expect(screen.queryByText('0 F')).not.toBeInTheDocument()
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
    renderApp('/enroll?joinable=0')
    const user = userEvent.setup()

    expect(await screen.findByText('1–1 of 2')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Next →' }))

    expect(await screen.findByRole('article', { name: 'MA201 Section A' })).toBeInTheDocument()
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
        section(5, 'PH102', { semester: 'Spring 2027', semesterId: 2,
          classes: [{ dayOfWeek: 'MONDAY', startTime: '09:00:00', endTime: '10:30:00', building: 'B', roomNumber: '2' }] }),
      ]),
    })
    renderApp('/enroll?joinable=0')

    expect(within(await screen.findByRole('article', { name: 'CS101 Section A' })).getByText(/Enrolled/)).toBeInTheDocument()
    expect(within(screen.getByRole('article', { name: 'MA201 Section A' })).getByText('Full')).toBeInTheDocument()
    const ph = screen.getByRole('article', { name: 'PH101 Section A' })
    expect(within(ph).getByText(/Time clash with CS101 \(Monday 09:00–10:30\)/)).toBeInTheDocument()
    // The server refuses a clash, so there is nothing to click.
    expect(within(ph).queryByRole('button', { name: /^Enroll(:|$)/ })).not.toBeInTheDocument()
    expect(within(ph).getByText('Time clash')).toBeInTheDocument()
    expect(within(ph).getByText('25 of 30 seats left', { exact: false })).toBeInTheDocument()
    expect(within(screen.getByRole('article', { name: 'HI101 Section A' })).getByText(/Ask an admin to reinstate you/)).toBeInTheDocument()
    // Same time as CS101, but next semester: no clash.
    const next = screen.getByRole('article', { name: 'PH102 Section A' })
    expect(within(next).queryByText(/Time clash/)).not.toBeInTheDocument()
    expect(within(next).getByRole('button', { name: /^Enroll(:|$)/ })).toBeInTheDocument()
  })

  it('enrolls and refreshes the list', async () => {
    let sections: OpenSection[] = [section(5, 'CS201', { dropUntil: '2099-09-15' })]
    const server = studentBackend({
      'GET /api/student/sections/open': () => paged(sections),
      'POST /api/student/enroll': () => {
        sections = [section(5, 'CS201', { myEnrollmentStatus: 'ACTIVE', seatsLeft: 24, enrolled: 6 })]
        return ok({ enrollmentId: 2 })
      },
    })
    renderApp('/enroll?joinable=0')
    const user = userEvent.setup()

    await user.click(await screen.findByRole('button', { name: /^Enroll(:|$)/ }))
    // Asked first, with the last day to drop it.
    expect(screen.getByText('Enroll in CS201 Section A? You can drop it yourself until Sep 15, 2099.')).toBeInTheDocument()
    expect(server.calls.some((c) => c.method === 'POST')).toBe(false)
    await user.click(screen.getByRole('button', { name: /^Enroll(:|$)/ }))

    expect(await screen.findByText(/Enrolled/)).toBeInTheDocument()
    expect(server.calls.find((c) => c.method === 'POST')?.body).toEqual({ courseSectionId: 5 })
  })

  it('joins the waitlist of a full section, shows the place in line, and leaves it', async () => {
    let sections: OpenSection[] = [section(5, 'CS201', { seatsLeft: 0, capacity: 20, enrolled: 20, waitlistLength: 2, myWaitlistPosition: null })]
    const server = studentBackend({
      'GET /api/student/sections/open': () => paged(sections),
      'POST /api/student/waitlist': () => {
        sections = [{ ...sections[0], waitlistLength: 3, myWaitlistPosition: 3 }]
        return ok({ courseSectionId: 5, position: 3, waiting: 3 })
      },
      'DELETE /api/student/waitlist/5': () => {
        sections = [{ ...sections[0], waitlistLength: 2, myWaitlistPosition: null }]
        return { status: 204 }
      },
    })
    renderApp('/enroll?joinable=0')
    const user = userEvent.setup()

    const card = await screen.findByRole('article', { name: 'CS201 Section A' })
    expect(within(card).getByText('Full')).toBeInTheDocument()
    expect(within(card).getByText('2 waiting', { exact: false })).toBeInTheDocument()
    await user.click(within(card).getByRole('button', { name: /^Join waitlist(:|$)/ }))
    expect(within(card).getByText(/you are enrolled automatically and get an email/)).toBeInTheDocument()
    // The question gets a line of its own, without the Full label squeezed beside it.
    expect(within(card).queryByText('Full')).not.toBeInTheDocument()
    await user.click(within(card).getByRole('button', { name: /^Join waitlist(:|$)/ }))

    expect(await within(card).findByText('Waitlist: #3 of 3')).toBeInTheDocument()
    expect(server.calls.find((c) => c.method === 'POST')?.body).toEqual({ courseSectionId: 5 })

    await user.click(within(card).getByRole('button', { name: /^Leave waitlist(:|$)/ }))
    await user.click(within(card).getByRole('button', { name: /^Leave waitlist(:|$)/ }))
    expect(await within(card).findByRole('button', { name: /^Join waitlist(:|$)/ })).toBeInTheDocument()
    expect(server.calls.some((c) => c.method === 'DELETE' && c.path === '/api/student/waitlist/5')).toBe(true)
  })

  it('says which section of the course the student is already in, instead of an Enroll button', async () => {
    studentBackend({
      'GET /api/student/sections/open': () => paged([section(2, 'CS101', { sectionCode: 'B', inOtherSection: 'A' })]),
    })
    renderApp('/enroll?joinable=0')
    const card = await screen.findByRole('article', { name: 'CS101 Section B' })
    expect(within(card).getByText('In Section A')).toBeInTheDocument()
    expect(within(card).getByText('You are already in CS101 Section A this semester. Only one section of a course at a time.')).toBeInTheDocument()
    expect(within(card).queryByRole('button')).not.toBeInTheDocument()
  })

  it('offers no waitlist for a full section that clashes', async () => {
    studentBackend({
      'GET /api/student/sections/open': () => paged([
        section(1, 'CS101', { myEnrollmentStatus: 'ACTIVE' }),
        section(3, 'PH101', { seatsLeft: 0, capacity: 20, enrolled: 20,
          classes: [{ dayOfWeek: 'MONDAY', startTime: '10:00:00', endTime: '11:00:00', building: 'B', roomNumber: '2' }] }),
      ]),
    })
    renderApp('/enroll?joinable=0')
    const ph = await screen.findByRole('article', { name: 'PH101 Section A' })
    expect(within(ph).getByText('Time clash')).toBeInTheDocument()
    expect(within(ph).queryByRole('button', { name: /^Join waitlist(:|$)/ })).not.toBeInTheDocument()
  })

  it('says before enrolling when the drop deadline has already passed', async () => {
    studentBackend({ 'GET /api/student/sections/open': () => paged([section(5, 'CS201', { dropUntil: '2020-09-15' })]) })
    renderApp('/enroll?joinable=0')
    const user = userEvent.setup()

    await user.click(await screen.findByRole('button', { name: /^Enroll(:|$)/ }))
    expect(screen.getByText(/Enroll in CS201 Section A\? The last day to drop courses this semester has passed/)).toBeInTheDocument()
  })

  it('drops a course until the deadline, after asking', async () => {
    let mine = [{ ...cs101, dropUntil: '2026-09-15', canDrop: true }]
    const server = studentBackend({
      'GET /api/student/enrollments': () => ok(mine),
      'GET /api/student/assessments/1': () => ok([]),
      'POST /api/student/drop': () => { mine = [{ ...mine[0], status: 'DROPPED', canDrop: false }]; return { status: 204 } },
    })
    renderApp('/courses/1')
    const user = userEvent.setup()

    expect(await screen.findByText('You can drop it until Sep 15, 2026.')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Drop course' }))
    expect(screen.getByText(/Drop this course\? You leave the section now/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Drop course' }))

    expect(await screen.findByText('Dropped')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Drop course' })).not.toBeInTheDocument()
    expect(server.calls.find((c) => c.method === 'POST')?.body).toEqual({ courseSectionId: 1 })
  })

  it('offers no drop after the deadline', async () => {
    studentBackend({
      'GET /api/student/enrollments': () => ok([{ ...cs101, dropUntil: '2026-09-15', canDrop: false }]),
      'GET /api/student/assessments/1': () => ok([]),
    })
    renderApp('/courses/1')

    expect(await screen.findByRole('heading', { name: 'CS101: Intro to Programming' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Drop course' })).not.toBeInTheDocument()
  })

  it('filters by semester and by what the student can join, and says when they joined', async () => {
    let open = [section(5, 'CS201')]
    const server = studentBackend({
      'GET /api/student/sections/open/semesters': () => ok([{ id: 2, name: 'Spring 2027' }, { id: 1, name: 'Fall 2026' }]),
      'GET /api/student/sections/open': () => paged([section(1, 'CS101'), section(5, 'CS201')]),
      'GET /api/student/sections/open?semesterId=2': () => paged([section(5, 'CS201')]),
      'GET /api/student/sections/open?semesterId=2&joinable=true': () => paged(open),
      'POST /api/student/enroll': () => { open = []; return ok({ enrollmentId: 2 }) },
    })
    renderApp('/enroll?joinable=0')
    const user = userEvent.setup()

    await user.selectOptions(await screen.findByLabelText('Semester'), 'Spring 2027')
    await vi.waitFor(() => expect(screen.queryByRole('article', { name: 'CS101 Section A' })).not.toBeInTheDocument())
    await user.click(screen.getByLabelText('Only sections I can join'))
    await vi.waitFor(() => expect(server.calls.at(-1)?.path).toBe('/api/student/sections/open?semesterId=2&joinable=true'))
    await user.click(await screen.findByRole('button', { name: /^Enroll(:|$)/ }))
    await user.click(screen.getByRole('button', { name: /^Enroll(:|$)/ }))

    // The section leaves the list, so the page confirms it.
    const done = await screen.findByText(/Enrolled in CS201 Section A\./)
    expect(done).toHaveFocus()
    expect(await screen.findByText('There is no section here you can join right now.')).toBeInTheDocument()
  })

  it('opens on the sections the student can join, with all of them one click away', async () => {
    const server = studentBackend({
      'GET /api/student/sections/open?joinable=true': () => paged([]),
      'GET /api/student/sections/open': () => paged([section(5, 'CS201', { seatsLeft: 0 })]),
    })
    renderApp('/enroll')
    const user = userEvent.setup()

    expect(await screen.findByText('There is no section here you can join right now.')).toBeInTheDocument()
    expect(screen.getByLabelText('Only sections I can join')).toBeChecked()
    expect(server.calls.some((c) => c.path === '/api/student/sections/open')).toBe(false)
    await user.click(screen.getByRole('button', { name: 'Show all sections' }))

    expect(await screen.findByRole('article', { name: 'CS201 Section A' })).toBeInTheDocument()
    expect(screen.getByLabelText('Only sections I can join')).not.toBeChecked()
  })

  it('filters by search text', async () => {
    // The server searches: there may be far too many sections to load them all.
    const server = studentBackend({
      'GET /api/student/sections/open': () => paged([section(1, 'CS101'), section(2, 'MA201')]),
      'GET /api/student/sections/open?q=ma2': () => paged([section(2, 'MA201')]),
    })
    renderApp('/enroll?joinable=0')
    const user = userEvent.setup()

    await user.click(await screen.findByLabelText('Search'))
    await user.paste('ma2')

    expect(await screen.findByRole('article', { name: 'MA201 Section A' })).toBeInTheDocument()
    expect(screen.queryByRole('article', { name: 'CS101 Section A' })).not.toBeInTheDocument()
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
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it('warns when absences are over the limit', async () => {
    studentBackend({
      'GET /api/student/attendance': () => ok([{ courseSectionId: 1, courseCode: 'CS101', courseName: 'Intro', sectionCode: 'A',
        present: 5, late: 0, excused: 0, absent: 3, total: 8, attendanceRate: 62.5, overAbsenceLimit: true, warnPercent: 25, records: [] }]),
    })
    renderApp('/attendance')

    expect(await screen.findByRole('alert')).toHaveTextContent('You were absent from 3 of 8 marked classes, which is at or over the limit of 25%.')
  })

  it('shows GPA, credits and courses', async () => {
    studentBackend({
      'GET /api/student/transcript': () => ok({ studentId: 1, cumulativeGpa: 3.25, totalCreditsCompleted: 12,
        courses: [{ courseCode: 'CS101', courseName: 'Intro', credits: 3, sectionCode: 'A', semester: 'Fall 2026', finalGrade: 91.5, letterGrade: 'A', counted: true },
          { courseCode: 'PHYS1', courseName: 'Physics', credits: 4, sectionCode: 'B', semester: 'Fall 2025', finalGrade: 40, letterGrade: 'F', counted: false }] }),
    })
    renderApp('/transcript')

    expect(await screen.findByText('3.25')).toBeInTheDocument()
    expect(screen.getByText('12')).toBeInTheDocument()
    expect(screen.getByRole('cell', { name: '91.5' })).toBeInTheDocument()
    expect(screen.getByRole('cell', { name: 'Fall 2026' })).toBeInTheDocument()
    expect(screen.getAllByText(/^Not counted/)).toHaveLength(1)
    expect(screen.getByRole('cell', { name: /^PHYS1/ })).toHaveTextContent('Not counted: the better grade for this course counts')
  })

  it('shows a dash, not a GPA of 0, before anything is graded', async () => {
    studentBackend({
      'GET /api/student/transcript': () => ok({ studentId: 1, cumulativeGpa: 0, totalCreditsCompleted: 0, courses: [] }),
    })
    renderApp('/transcript')

    expect(await screen.findByText('once a course has a final grade')).toBeInTheDocument()
    expect(screen.getByText('–')).toBeInTheDocument()
    expect(screen.getByText('No graded courses yet.')).toBeInTheDocument()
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
      'GET /api/student/attendance': () => ok([{ courseSectionId: 1, courseCode: 'CS101', courseName: 'Intro', sectionCode: 'A',
        present: 3, late: 1, excused: 0, absent: 1, total: 5, attendanceRate: 80, records: [] }]),
      'GET /api/student/transcript': () => ok({ studentId: 1, cumulativeGpa: 0, totalCreditsCompleted: 0, courses: [] }),
      'GET /api/student/assessments/1': () => ok([
        assessment(1, 'Essay'),
        assessment(2, 'Quiz', { submission: { submissionId: 1, status: 'GRADED', submittedAt: '2026-09-11T12:00:00',
          late: false, score: 18, feedback: null, fileUrl: null, textAnswer: 'x', files: [], version: 0, canChange: false }, maxPoints: 20 }),
      ]),
    })
    renderApp('/')

    expect(await screen.findByRole('link', { name: 'CS101: Essay' })).toBeInTheDocument()
    expect(screen.getByText('18 / 20')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Work to hand in 1' })).toHaveAttribute('href', '/courses')
    expect(screen.getByRole('link', { name: 'Attendance 80%' })).toHaveAttribute('href', '/attendance')
    // Nothing graded for good yet: a dash, not a GPA of 0.
    expect(screen.getByRole('link', { name: 'Cumulative GPA –' })).toBeInTheDocument()
    // Not on any waitlist: no waitlist card.
    expect(screen.queryByRole('heading', { name: 'Waitlists' })).not.toBeInTheDocument()
  })

  it('shows the waitlists the student is in and their place in line', async () => {
    studentBackend({
      'GET /api/student/assessments/1': () => ok([]),
      'GET /api/student/waitlist': () => ok([{ courseSectionId: 9, courseCode: 'CS201', courseName: 'Databases', sectionCode: 'A',
        semester: 'Fall 2026', position: 2, waiting: 5 }]),
    })
    renderApp('/')

    expect(await screen.findByRole('heading', { name: 'Waitlists' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'CS201 Section A' })).toHaveAttribute('href', '/enroll?joinable=0')
    expect(screen.getByText(/#2 of 5 in line/)).toBeInTheDocument()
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
  const base = { conversationId: 4, fileUrl: null, sentAt: '2026-09-10T10:00:00', isRead: true, editedAt: null as string | null, deleted: false,
    removedByAdmin: false, editableUntil: null as string | null, reportedByMe: false, task: null as unknown }
  const convo = () => paged([{ conversationId: 4, otherUserId: 2, otherUserName: 'Nigar Huseynova', otherUserRole: 'TEACHER',
    lastMessage: 'x', lastMessageAt: '2026-09-10T10:00:00', unreadCount: 0, createdAt: null }])
  const homework = { assessmentId: 7, title: 'Homework 1', type: 'HOMEWORK', courseSectionId: 1, courseCode: 'CS101',
    sectionCode: 'A', dueDate: '2026-10-01T23:59:00', studentId: 3, studentName: 'Ali Valiyev', submissionStatus: 'SUBMITTED',
    submittedAt: '2026-09-30T20:00:00', openPath: '/courses/1?assessment=7' }

  it('edits my own message while it can still be changed, and shows it was edited', async () => {
    let m = { ...base, messageId: 1, senderId: 3, senderName: 'Ali Valiyev', messageText: 'Helo', editableUntil: '2099-01-01T00:00:00' }
    const server = studentBackend({
      'GET /api/messages/conversations': convo,
      'GET /api/messages/conversations/4': () => ok({ items: [m], hasOlder: false }),
      'PUT /api/messages/1': (b) => { m = { ...m, messageText: (b as { text: string }).text, editedAt: '2026-09-10T10:01:00' }; return ok(m) },
    })
    renderApp('/messages/4')
    const user = userEvent.setup()

    await screen.findByText('Helo')
    await user.click(screen.getByRole('button', { name: /^Edit(:|$)/ }))
    await user.clear(screen.getByLabelText('Edit message'))
    await user.type(screen.getByLabelText('Edit message'), 'Hello')
    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(await screen.findByText('Hello')).toBeInTheDocument()
    expect(screen.getByText(/· edited/)).toBeInTheDocument()
    expect(server.calls.find((c) => c.method === 'PUT')?.body).toEqual({ text: 'Hello' })
  })

  it('offers no Edit or Delete once a message is too old, and shows deleted and removed messages as such', async () => {
    studentBackend({
      'GET /api/messages/conversations': convo,
      'GET /api/messages/conversations/4': () => ok({ items: [
        { ...base, messageId: 1, senderId: 3, senderName: 'Ali Valiyev', messageText: 'Old one' },
        { ...base, messageId: 2, senderId: 2, senderName: 'Nigar Huseynova', messageText: null, deleted: true },
        { ...base, messageId: 3, senderId: 2, senderName: 'Nigar Huseynova', messageText: null, deleted: true, removedByAdmin: true },
      ], hasOlder: false }),
    })
    renderApp('/messages/4')

    await screen.findByText('Old one')
    expect(screen.queryByRole('button', { name: /^Edit(:|$)/ })).not.toBeInTheDocument()
    expect(screen.getByText('Message deleted')).toBeInTheDocument()
    expect(screen.getByText('Message removed by an administrator')).toBeInTheDocument()
  })

  it('reports a message from someone else to the admins', async () => {
    let m = { ...base, messageId: 5, senderId: 2, senderName: 'Nigar Huseynova', messageText: 'Something rude' }
    const server = studentBackend({
      'GET /api/messages/conversations': convo,
      'GET /api/messages/conversations/4': () => ok({ items: [m], hasOlder: false }),
      'POST /api/messages/5/report': () => { m = { ...m, reportedByMe: true }; return ok(m) },
    })
    vi.spyOn(window, 'prompt').mockReturnValue('It is rude')
    renderApp('/messages/4')
    const user = userEvent.setup()

    await screen.findByText('Something rude')
    await user.click(screen.getByRole('button', { name: /^Report(:|$)/ }))

    expect(await screen.findByText(/· reported/)).toBeInTheDocument()
    expect(server.calls.find((c) => c.path === '/api/messages/5/report')?.body).toEqual({ text: 'It is rude' })
  })

  it('links a task to a message, and the task card opens it', async () => {
    const messages: unknown[] = []
    const server = studentBackend({
      'GET /api/messages/conversations': convo,
      'GET /api/messages/conversations/4': () => ok({ items: messages, hasOlder: false }),
      'GET /api/messages/conversations/4/tasks': () => ok([homework]),
      'POST /api/messages/conversations/4': (b) => {
        const m = { ...base, messageId: 9, senderId: 3, senderName: 'Ali Valiyev', messageText: (b as { messageText: string }).messageText,
          task: homework }
        messages.push(m)
        return ok(m)
      },
    })
    renderApp('/messages/4')
    const user = userEvent.setup()

    await user.click(await screen.findByRole('button', { name: 'Link a task' }))
    await user.click(within(screen.getByRole('list', { name: 'Tasks you can link' })).getByRole('button', { name: /Homework 1/ }))
    expect(screen.getByText(/Linked task:/)).toHaveTextContent('Homework 1')
    await user.type(screen.getByLabelText('Message'), 'Could you check it?{Enter}')

    const card = await screen.findByLabelText('Linked task Homework 1')
    expect(within(card).getByText(/Ali Valiyev: Submitted · handed in/)).toBeInTheDocument()
    expect(server.calls.find((c) => c.method === 'POST')?.body).toEqual({ messageText: 'Could you check it?', assessmentId: 7 })
    expect(screen.queryByText(/Linked task:/)).not.toBeInTheDocument()
    expect(within(card).getByRole('button', { name: 'Open task' })).toBeInTheDocument()
  })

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

describe('announcements', () => {
  it('are listed on the dashboard and open on the course page', async () => {
    const news = { announcementId: 9, courseSectionId: 1, courseCode: 'CS101', sectionCode: 'A', title: 'No class', text: 'On Friday',
      teacherName: 'Nigar Huseynova', createdAt: '2026-10-01T10:00:00', editedAt: '2026-10-01T11:00:00', version: 1 }
    studentBackend({
      'GET /api/student/assessments/1': () => ok([]),
      'GET /api/student/announcements': () => ok([news]),
      'GET /api/student/announcements/1': () => ok([news]),
    })
    renderApp('/')
    await userEvent.setup().click(await screen.findByRole('link', { name: 'CS101: No class' }))
    const article = await screen.findByRole('article', { name: 'No class' })
    expect(within(article).getByText('On Friday')).toBeInTheDocument()
    expect(within(article).getByText(/Nigar Huseynova · .* · edited/)).toBeInTheDocument()
    expect(screen.getByRole('tab', { name: 'Announcements' })).toHaveAttribute('aria-selected', 'true')
  })
})
