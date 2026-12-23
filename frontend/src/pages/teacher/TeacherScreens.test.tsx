import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { AssessmentSummary, ExamPaper, SubmissionRow } from '../../api/teacherTypes'
import { fail, ok, stale, text } from '../../test/fakeServer'
import { renderApp } from '../../test/renderApp'
import { assessments, cs101Section, meeting, row, summary, teacherBackend } from '../../test/teacher'

beforeEach(() => {
  // Only the date is faked (timers stay real): Wednesday 16 September 2026, noon.
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date(2026, 8, 16, 12, 0))
})
afterEach(() => {
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

describe('dashboard and sections', () => {
  it("shows work waiting to be graded and today's classes (none on a Wednesday)", async () => {
    teacherBackend({
      'GET /api/teacher/sections/1/assessments': () => ok(assessments([summary(1, 'Midterm', { submitted: 2, graded: 1 })])),
    })
    renderApp('/')

    expect(await screen.findByRole('link', { name: 'CS101: Midterm' })).toHaveAttribute('href', '/grading/1')
    expect(screen.getByText('1 to grade')).toBeInTheDocument()
    expect(screen.getByText(/^No classes today\. Next: Monday Sep/)).toBeInTheDocument()
  })

  it('offers to take attendance for a class today', async () => {
    vi.setSystemTime(new Date(2026, 8, 14, 8, 0)) // a Monday
    teacherBackend({ 'GET /api/teacher/sections/1/assessments': () => ok(assessments([])) })
    renderApp('/')

    expect(await screen.findByRole('link', { name: 'Take attendance' }))
      .toHaveAttribute('href', '/sections/1?tab=attendance&schedule=1&date=2026-09-14')
  })

  it('lists sections with students and class times', async () => {
    teacherBackend({})
    renderApp('/sections')

    expect(await screen.findByText('Intro to Programming')).toBeInTheDocument()
    expect(screen.getByText(/2 of 30 students/)).toBeInTheDocument()
    expect(screen.getByText('Monday 09:00–10:30, room 101')).toBeInTheDocument()
  })

  it('refuses a section the teacher does not teach', async () => {
    teacherBackend({})
    renderApp('/sections/9')

    expect(await screen.findByRole('alert')).toHaveTextContent('You do not teach this course section.')
  })
})

describe('students tab', () => {
  const students = [
    { studentId: 1, enrollmentId: 1, firstName: 'Ali', lastName: 'Valiyev', email: 'ali@uni.edu', universityNumber: '2026-0001',
      status: 'ACTIVE', finalGrade: null, letterGrade: null },
    { studentId: 3, enrollmentId: 3, firstName: 'Gone', lastName: 'Student', email: 'g@uni.edu', universityNumber: null,
      status: 'DROPPED', finalGrade: null, letterGrade: null },
  ]

  it('calculates final grades after confirming, then shows them', async () => {
    let graded = false
    const server = teacherBackend({
      'GET /api/teacher/sections/1/students': () => ok(graded ? [{ ...students[0], finalGrade: 87, letterGrade: 'B+' }, students[1]] : students),
      'POST /api/teacher/sections/1/calculate-grades': () => { graded = true; return ok([{ studentId: 1, studentName: 'Ali Valiyev', finalGrade: 87, letterGrade: 'B+' }]) },
    })
    renderApp('/sections/1')
    const user = userEvent.setup()

    expect(await screen.findByText('1 active student')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Calculate final grades' }))
    expect(server.calls.some((c) => c.method === 'POST')).toBe(false)
    await user.click(screen.getByRole('button', { name: 'Calculate' }))

    expect(await screen.findByText('Final grades saved for 1 student.')).toBeInTheDocument()
    expect(await screen.findByText('87 B+')).toBeInTheDocument()
  })

  it('shows each student absences and marks those over the limit', async () => {
    teacherBackend({
      'GET /api/teacher/sections/1/students': () => ok([
        { ...students[0], absent: 3, marked: 8, overAbsenceLimit: true, gradeSoFar: 81.7, gradeSoFarLetter: 'B' },
        { ...students[1], absent: 0, marked: 0, overAbsenceLimit: false },
      ]),
    })
    renderApp('/sections/1')

    const ali = (await screen.findByText('Ali Valiyev')).closest('tr') as HTMLElement
    expect(within(ali).getByText('3 of 8')).toBeInTheDocument()
    expect(within(ali).getByText('Over limit')).toBeInTheDocument()
    expect(within(ali).getByText('81.7% B')).toBeInTheDocument()
    const gone = screen.getByText('Gone Student').closest('tr') as HTMLElement
    expect(within(gone).queryByText('Over limit')).not.toBeInTheDocument()
  })

  it('explains why grades cannot be calculated', async () => {
    teacherBackend({
      'GET /api/teacher/sections/1/students': () => ok(students),
      'POST /api/teacher/sections/1/calculate-grades': () => fail(409, 'Assessment weights for this section sum to 70%, not 100%.'),
    })
    renderApp('/sections/1')
    const user = userEvent.setup()

    await user.click(await screen.findByRole('button', { name: 'Calculate final grades' }))
    await user.click(screen.getByRole('button', { name: 'Calculate' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('sum to 70%')
  })

  it('submits final grades after confirming, then shows the section as locked', async () => {
    let submitted: string | null = null
    teacherBackend({
      'GET /api/teacher/sections': () => ok([{ ...cs101Section, gradesSubmittedAt: submitted }]),
      'GET /api/teacher/sections/1/students': () => ok(students),
      'POST /api/teacher/sections/1/submit-grades': () => {
        submitted = '2027-01-20T12:00:00'
        return ok({ courseSectionId: 1, submittedAt: submitted, grades: [{ studentId: 1, studentName: 'Ali Valiyev', finalGrade: 87, letterGrade: 'B+' }] })
      },
    })
    renderApp('/sections/1')
    const user = userEvent.setup()

    await user.click(await screen.findByRole('button', { name: 'Submit final grades' }))
    await user.click(screen.getByRole('button', { name: 'Submit' }))

    expect(await screen.findByRole('note')).toHaveTextContent('Final grades were submitted on')
    expect(screen.queryByRole('button', { name: 'Submit final grades' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Calculate final grades' })).not.toBeInTheDocument()
  })

  it('lists the ungraded work when submitting is refused', async () => {
    teacherBackend({
      'GET /api/teacher/sections/1/students': () => ok(students),
      'POST /api/teacher/sections/1/submit-grades': () => fail(409, '1 piece of handed-in work is not graded yet: HW1 (Ali Valiyev)'),
    })
    renderApp('/sections/1')
    const user = userEvent.setup()

    await user.click(await screen.findByRole('button', { name: 'Submit final grades' }))
    await user.click(screen.getByRole('button', { name: 'Submit' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('HW1 (Ali Valiyev)')
    expect(screen.queryByRole('note')).not.toBeInTheDocument()
  })
})

describe('assessments tab', () => {
  it('creates an assessment within the weight left', async () => {
    let list: AssessmentSummary[] = [summary(1, 'Midterm', { weight: 70, submitted: 1 })]
    const server = teacherBackend({
      'GET /api/teacher/sections/1/assessments': () => ok(assessments(list)),
      'POST /api/teacher/assessments': (b) => { list = [...list, summary(2, 'Quiz 1', { weight: 30 })]; return ok(b) },
    })
    renderApp('/sections/1?tab=assessments')
    const user = userEvent.setup()

    expect(await screen.findByText(/Weights add up to 70% · 30% left/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'New assessment' }))
    const form = screen.getByRole('form', { name: 'New assessment' })
    await user.type(within(form).getByLabelText('Title'), 'Quiz 1')
    await user.selectOptions(within(form).getByLabelText('Type'), 'QUIZ')
    await user.clear(within(form).getByLabelText('Max points'))
    await user.type(within(form).getByLabelText('Max points'), '20')
    await user.type(within(form).getByLabelText(/Weight/), '35')
    expect(within(form).getByText('Only 30% of the weight is left.')).toBeInTheDocument()
    expect(within(form).getByRole('button', { name: 'Create assessment' })).toBeDisabled()
    await user.clear(within(form).getByLabelText(/Weight/))
    await user.type(within(form).getByLabelText(/Weight/), '30')
    await user.click(within(form).getByRole('button', { name: 'Create assessment' }))

    expect(await screen.findByRole('article', { name: 'Quiz 1' })).toBeInTheDocument()
    expect(screen.queryByRole('form', { name: 'New assessment' })).not.toBeInTheDocument()
    expect(server.calls.find((c) => c.method === 'POST')?.body).toEqual({
      courseSectionId: 1, title: 'Quiz 1', description: null, type: 'QUIZ', maxPoints: 20, weight: 30, dueDate: null,
    })
  })

  it('edits with the current values filled in', async () => {
    const server = teacherBackend({
      'GET /api/teacher/sections/1/assessments': () => ok(assessments([summary(1, 'Midterm', { weight: 30, dueDate: '2026-10-15T23:59:00' })])),
      'PUT /api/teacher/assessments/1': (b) => ok(b),
    })
    renderApp('/sections/1?tab=assessments')
    const user = userEvent.setup()

    await user.click(within(await screen.findByRole('article', { name: 'Midterm' })).getByRole('button', { name: /^Edit(:|$)/ }))
    const form = screen.getByRole('form', { name: 'Edit assessment' })
    expect(within(form).getByLabelText('Title')).toHaveValue('Midterm')
    expect(within(form).getByText('up to 100')).toBeInTheDocument()
    await user.clear(within(form).getByLabelText('Title'))
    await user.type(within(form).getByLabelText('Title'), 'Midterm exam')
    await user.click(within(form).getByRole('button', { name: 'Save changes' }))

    await vi.waitFor(() => expect(server.calls.find((c) => c.method === 'PUT')?.body)
      .toMatchObject({ title: 'Midterm exam', weight: 30, dueDate: '2026-10-15T23:59' }))
  })

  it('deletes only after confirming, and only without submitted work', async () => {
    let list = [summary(1, 'Midterm', { submitted: 1 }), summary(2, 'Draft quiz', { weight: 10 })]
    teacherBackend({
      'GET /api/teacher/sections/1/assessments': () => ok(assessments(list)),
      'DELETE /api/teacher/assessments/2': () => { list = list.slice(0, 1); return ok({ message: 'Assessment deleted' }) },
    })
    renderApp('/sections/1?tab=assessments')
    const user = userEvent.setup()

    const midterm = await screen.findByRole('article', { name: 'Midterm' })
    expect(within(midterm).queryByRole('button', { name: /^Delete(:|$)/ })).not.toBeInTheDocument()
    expect(within(midterm).getByText(/it has work or grades/)).toBeInTheDocument()

    await user.click(within(screen.getByRole('article', { name: 'Draft quiz' })).getByRole('button', { name: /^Delete(:|$)/ }))
    await user.click(screen.getByRole('button', { name: /^Delete(:|$)/ }))

    await vi.waitFor(() => expect(screen.queryByRole('article', { name: 'Draft quiz' })).not.toBeInTheDocument())
  })
})

describe('announcements tab', () => {
  const old = { announcementId: 9, courseSectionId: 1, courseCode: 'CS101', sectionCode: 'A', title: 'Room change', text: 'Room 204\nfrom Monday',
    teacherName: 'Nigar Huseynova', createdAt: '2026-10-01T10:00:00', editedAt: null, version: 2 }

  it('keeps an unsent one when the page is left, posts it, and edits another', async () => {
    const server = teacherBackend({
      'GET /api/teacher/sections/1/announcements': () => ok([old]),
      'POST /api/teacher/announcements': () => ok(old),
      'PUT /api/teacher/announcements/9': () => ok(old),
    })
    const page = renderApp('/sections/1?tab=announcements')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('button', { name: 'New announcement' }))
    await user.type(screen.getByLabelText('Title'), 'No class')
    expect(screen.getByRole('button', { name: 'Post' })).toBeDisabled()
    await user.type(screen.getByLabelText('Text'), 'On Friday')
    page.unmount()

    renderApp('/sections/1?tab=announcements')
    const form = await screen.findByRole('form', { name: 'New announcement' })
    expect(within(form).getByLabelText('Text')).toHaveValue('On Friday')
    await user.click(within(form).getByRole('button', { name: 'Post' }))
    await vi.waitFor(() => expect(screen.queryByRole('form')).not.toBeInTheDocument())
    expect(server.calls.find((c) => c.method === 'POST')?.body).toEqual({ courseSectionId: 1, title: 'No class', text: 'On Friday' })

    await user.click(screen.getByRole('button', { name: 'New announcement' }))
    expect(screen.getByLabelText('Title')).toHaveValue('')
    await user.click(screen.getByRole('button', { name: 'Cancel' }))

    await user.click(screen.getByRole('button', { name: /^Edit(:|$)/ }))
    expect(screen.getByText('Students are not emailed again about a change.')).toBeInTheDocument()
    await user.type(screen.getByLabelText('Title'), '!')
    await user.click(screen.getByRole('button', { name: 'Save changes' }))
    await vi.waitFor(() => expect(server.calls.find((c) => c.method === 'PUT')?.body)
      .toEqual({ title: 'Room change!', text: 'Room 204\nfrom Monday', version: 2 }))
  })
})

describe('materials tab', () => {
  it('posts files, and removes one while adding another', async () => {
    const slides = { materialId: 4, title: 'Week 1', description: null, fileUrl: null, materialType: null, courseSectionCode: 'A', version: 3,
      files: [{ id: 21, name: 'old.pdf', size: 2048 }, { id: 22, name: 'keep.pdf', size: 2048 }] }
    const server = teacherBackend({
      'GET /api/teacher/sections/1/materials': () => ok([slides]),
      'POST /api/teacher/materials': () => ok({}),
      'PUT /api/teacher/materials/4': () => ok({}),
    })
    renderApp('/sections/1?tab=materials')
    const user = userEvent.setup()

    await user.click(await screen.findByRole('button', { name: 'Post material' }))
    await user.type(screen.getByLabelText('Title'), 'Week 2')
    await user.upload(screen.getByLabelText('Attach files'), new File(['x'], 'w2.pptx'))
    await user.click(screen.getByRole('button', { name: 'Post' }))
    await vi.waitFor(() => expect(server.calls.some((c) => c.method === 'POST')).toBe(true))
    const posted = server.calls.find((c) => c.method === 'POST')!.body as FormData
    expect([posted.get('courseSectionId'), posted.get('title'), posted.has('fileUrl')]).toEqual(['1', 'Week 2', false])
    expect((posted.get('files') as File).name).toBe('w2.pptx')

    await user.click(await screen.findByRole('button', { name: /^Edit(:|$)/ }))
    const form = screen.getByRole('form', { name: 'Edit material' })
    await user.click(within(form).getByRole('button', { name: 'Remove old.pdf' }))
    // One is still attached, so four more fit.
    await user.upload(within(form).getByLabelText('Attach files'), [1, 2, 3, 4, 5].map((n) => new File(['x'], `n${n}.pdf`)))
    expect(within(form).getByText('You can attach at most 5 files.')).toBeInTheDocument()
    await user.click(within(form).getByRole('button', { name: 'Save changes' }))
    await vi.waitFor(() => expect(server.calls.some((c) => c.method === 'PUT')).toBe(true))
    const put = server.calls.find((c) => c.method === 'PUT')!.body as FormData
    expect(put.getAll('removeFiles')).toEqual(['21'])
    expect(put.get('version')).toBe('3')
    expect(put.getAll('files')).toHaveLength(4)
  })

  it('posts a link and checks it', async () => {
    const server = teacherBackend({
      'GET /api/teacher/sections/1/materials': () => ok([]),
      'POST /api/teacher/materials': (b) => ok(b),
    })
    renderApp('/sections/1?tab=materials')
    const user = userEvent.setup()

    await user.click(await screen.findByRole('button', { name: 'Post material' }))
    const form = screen.getByRole('form', { name: 'New material' })
    await user.type(within(form).getByLabelText('Title'), 'Week 2 slides')
    await user.type(within(form).getByLabelText('Link'), 'slides.pdf')
    expect(within(form).getByRole('button', { name: 'Post' })).toBeDisabled()
    await user.clear(within(form).getByLabelText('Link'))
    await user.type(within(form).getByLabelText('Link'), 'https://x.test/w2.pdf')
    await user.click(within(form).getByRole('button', { name: 'Post' }))

    await vi.waitFor(() => expect(server.calls.find((c) => c.method === 'POST')?.body).toEqual({
      courseSectionId: 1, title: 'Week 2 slides', description: null, fileUrl: 'https://x.test/w2.pdf', materialType: null,
    }))
  })
})

describe('attendance tab', () => {
  it('offers only past class dates, newest first', async () => {
    teacherBackend({ 'GET /api/teacher/attendance?scheduleId=1&date=2026-09-14': () => ok(meeting('2026-09-14')) })
    renderApp('/sections/1?tab=attendance')

    const date = await screen.findByLabelText('Date')
    expect([...(date as HTMLSelectElement).options].map((o) => o.value)).toEqual(['2026-09-14', '2026-09-07'])
  })

  it('marks everyone present, changes one, and saves only the changes', async () => {
    const server = teacherBackend({
      'GET /api/teacher/attendance?scheduleId=1&date=2026-09-07': () => ok(meeting('2026-09-07', { 1: 'PRESENT' })),
      'POST /api/teacher/attendance': () => text('Attendance marked: PRESENT for student 1'),
    })
    renderApp('/sections/1?tab=attendance&schedule=1&date=2026-09-07')
    const user = userEvent.setup()

    expect(await screen.findByRole('button', { name: 'Nothing to save' })).toBeDisabled()
    expect(screen.getByText('1 not marked yet')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Mark unmarked as present' }))
    await user.click(within(screen.getByRole('radiogroup', { name: 'Status of Leyla Mammadova' })).getByRole('radio', { name: 'Late' }))
    await user.type(screen.getByLabelText('Note for Leyla Mammadova'), 'bus')
    await user.click(screen.getByRole('button', { name: 'Save 1 change' }))

    expect(await screen.findByText('Saved.')).toBeInTheDocument()
    const posts = server.calls.filter((c) => c.method === 'POST')
    expect(posts.map((c) => c.body)).toEqual([{ scheduleId: 1, studentId: 2, date: '2026-09-07', status: 'LATE', note: 'bus' }])
  })

  it("shows a mark a colleague saved meanwhile instead of undoing it", async () => {
    let marks: Record<number, string | null> = { 1: 'PRESENT', 2: 'PRESENT' }
    const server = teacherBackend({
      'GET /api/teacher/attendance?scheduleId=1&date=2026-09-07': () => ok(meeting('2026-09-07', marks)),
      'POST /api/teacher/attendance': () => {
        marks = { 1: 'LATE', 2: 'ABSENT' } // Leyla's was corrected by someone else
        return text('Attendance changed')
      },
    })
    renderApp('/sections/1?tab=attendance&schedule=1&date=2026-09-07')
    const user = userEvent.setup()

    await user.click(within(await screen.findByRole('radiogroup', { name: /Ali Valiyev/ })).getByRole('radio', { name: 'Late' }))
    await user.type(screen.getByLabelText('Note for Leyla Mammadova'), ' ') // a stray space is not a change
    await user.click(screen.getByRole('button', { name: 'Save 1 change' }))

    expect(await screen.findByRole('button', { name: 'Nothing to save' })).toBeDisabled()
    expect(within(screen.getByRole('radiogroup', { name: /Leyla/ })).getByRole('radio', { name: 'Absent' })).toBeChecked()
    expect(server.calls.filter((c) => c.method === 'POST')).toHaveLength(1)
  })

  it('reports students whose mark could not be saved', async () => {
    teacherBackend({
      'GET /api/teacher/attendance?scheduleId=1&date=2026-09-07': () => ok(meeting('2026-09-07')),
      'POST /api/teacher/attendance': () => fail(409, 'Only active students can be marked; this enrollment is DROPPED'),
    })
    renderApp('/sections/1?tab=attendance&schedule=1&date=2026-09-07')
    const user = userEvent.setup()

    await user.click(await screen.findByRole('button', { name: 'Mark unmarked as present' }))
    await user.click(screen.getByRole('button', { name: 'Save 2 changes' }))

    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('2 could not be saved')
    expect(alert).toHaveTextContent('Ali Valiyev: Only active students can be marked')
  })
})

describe('grading', () => {
  const data = (rows: SubmissionRow[]) => ({
    courseSectionId: 1, courseCode: 'CS101', sectionCode: 'A',
    assessment: summary(1, 'Midterm', { maxPoints: 50, submitted: 2, graded: 1 }), rows,
  })

  it('downloads the files a student handed in, and says why when it cannot', async () => {
    const original = { createObjectURL: URL.createObjectURL, revokeObjectURL: URL.revokeObjectURL }
    Object.assign(URL, { createObjectURL: () => 'blob:x', revokeObjectURL: vi.fn() })
    const names: string[] = []
    const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) { names.push(this.download) })
    try {
      const server = teacherBackend({
        'GET /api/teacher/assessments/1/submissions': () => ok(data([row(2, 'Leyla Mammadova', { submissionId: 11, status: 'SUBMITTED',
          submittedAt: '2026-09-12T10:00:00', files: [{ id: 7, name: 'essay.pdf', size: 2411724 }, { id: 8, name: 'gone.zip', size: 10 }] })])),
        'GET /api/files/7': () => ok('content'),
        'GET /api/files/8': () => fail(403, 'You cannot open this file'),
      })
      renderApp('/grading/1')
      const user = userEvent.setup()
      expect(await screen.findByText('2.3 MB')).toBeInTheDocument()
      await user.click(screen.getByRole('button', { name: 'Download essay.pdf' }))
      await vi.waitFor(() => expect(names).toEqual(['essay.pdf']))
      expect(server.calls.find((c) => c.path === '/api/files/7')?.headers.Authorization).toMatch(/^Bearer /)
      await user.click(screen.getByRole('button', { name: 'Download gone.zip' }))
      expect(await screen.findByText('You cannot open this file')).toBeInTheDocument()
    } finally {
      click.mockRestore()
      Object.assign(URL, original)
    }
  })

  it('shows work waiting first and saves a grade within max points', async () => {
    let rows = [
      row(1, 'Ali Valiyev', { submissionId: 10, status: 'GRADED', score: 40, submittedAt: '2026-09-10T10:00:00' }),
      row(2, 'Leyla Mammadova', { submissionId: 11, status: 'SUBMITTED', late: true, textAnswer: 'my essay', submittedAt: '2026-09-12T10:00:00', version: 2 }),
      row(3, 'Nobody Here'),
    ]
    const server = teacherBackend({
      'GET /api/teacher/assessments/1/submissions': () => ok(data(rows)),
      'POST /api/teacher/grade': () => {
        rows = rows.map((r) => r.studentId === 2 ? { ...r, status: 'GRADED', score: 45, version: 3 } : r)
        return ok({ version: 3 })
      },
    })
    renderApp('/grading/1')
    const user = userEvent.setup()

    const leyla = await screen.findByRole('article', { name: 'Leyla Mammadova' })
    expect(screen.queryByRole('article', { name: 'Ali Valiyev' })).not.toBeInTheDocument()
    expect(within(leyla).getByText('Submitted, late')).toBeInTheDocument()
    expect(within(leyla).getByText('my essay')).toBeInTheDocument()

    await user.type(within(leyla).getByLabelText(/Score/), '55')
    expect(within(leyla).getByText('The score cannot be above 50.')).toBeInTheDocument()
    expect(within(leyla).getByRole('button', { name: /^Save grade(:|$)/ })).toBeDisabled()
    await user.clear(within(leyla).getByLabelText(/Score/))
    await user.type(within(leyla).getByLabelText(/Score/), '45')
    await user.type(within(leyla).getByLabelText(/Feedback/), 'Well argued')
    await user.click(within(leyla).getByRole('button', { name: /^Save grade(:|$)/ }))

    await vi.waitFor(() => expect(server.calls.find((c) => c.method === 'POST')?.body)
      .toEqual({ submissionId: 11, score: 45, feedback: 'Well argued', version: 2 }))
    expect(await screen.findByText('Nothing is waiting to be graded.')).toBeInTheDocument()

    await user.click(screen.getByLabelText(/Show graded work/))
    expect(screen.getByRole('article', { name: 'Ali Valiyev' })).toBeInTheDocument()
    expect(within(screen.getByRole('article', { name: 'Nobody Here' })).getByText('Nothing submitted')).toBeInTheDocument()
  })

  it('shows how the class did once someone is graded', async () => {
    let score: number | null = null
    teacherBackend({
      'GET /api/teacher/assessments/1/submissions': () => ok(data([
        row(1, 'Ali Valiyev', score === null ? {} : { submissionId: 10, status: 'GRADED', score, submittedAt: '2026-09-10T10:00:00' }),
        row(2, 'Leyla Mammadova', score === null ? {} : { submissionId: 11, status: 'GRADED', score: 30, submittedAt: '2026-09-10T10:00:00' }),
        row(3, 'Nobody Here')])),
    })
    const { unmount } = renderApp('/grading/1')
    await screen.findByText('Upload scores from a spreadsheet')
    expect(screen.queryByText(/Class results/)).not.toBeInTheDocument()
    unmount()

    score = 45
    renderApp('/grading/1')
    await userEvent.setup().click(await screen.findByText('Class results: average 37.5 / 50'))
    expect(screen.getByText('2 of 3 students graded.')).toBeInTheDocument()
    expect(screen.getByRole('row', { name: '90–100% 1' })).toBeInTheDocument()
    expect(screen.getByRole('row', { name: '70–79% 0' })).toBeInTheDocument()
  })

  it('opened from a task in a message, shows and marks that student even when already graded', async () => {
    teacherBackend({
      'GET /api/teacher/assessments/1/submissions': () => ok(data([
        row(1, 'Ali Valiyev', { submissionId: 10, status: 'GRADED', score: 40, submittedAt: '2026-09-10T10:00:00' }),
        row(2, 'Leyla Mammadova', { submissionId: 11, status: 'GRADED', score: 30, submittedAt: '2026-09-10T10:00:00' }),
      ])),
    })
    renderApp('/grading/1?student=1')

    const ali = await screen.findByRole('article', { name: 'Ali Valiyev' })
    expect(ali).toHaveClass('highlight')
    expect(screen.queryByRole('article', { name: 'Leyla Mammadova' })).not.toBeInTheDocument()
  })

  it('changes a grade again from the version its own save returned', async () => {
    const server = teacherBackend({
      'GET /api/teacher/assessments/1/submissions': () =>
        ok(data([row(1, 'Ali Valiyev', { submissionId: 10, status: 'SUBMITTED', submittedAt: '2026-09-10T10:00:00', version: 5 })])),
      'POST /api/teacher/grade': (b) => ok({ version: (b as { version: number }).version + 1 }),
    })
    renderApp('/grading/1')
    const user = userEvent.setup()

    const ali = await screen.findByRole('article', { name: 'Ali Valiyev' })
    await user.type(within(ali).getByLabelText(/Score/), '30')
    await user.click(within(ali).getByRole('button', { name: /^Save grade(:|$)/ }))
    expect(await within(ali).findByText('Grade saved.')).toBeInTheDocument()
    await user.clear(within(ali).getByLabelText(/Score/))
    await user.type(within(ali).getByLabelText(/Score/), '35')
    await user.click(within(ali).getByRole('button', { name: /grade/ }))

    await vi.waitFor(() => expect(server.calls.filter((c) => c.method === 'POST').map((c) => (c.body as { version: number }).version))
      .toEqual([5, 6]))
  })
})

describe('teacher timetable', () => {
  it('shows one semester at a time, the current one first', async () => {
    teacherBackend({
      'GET /api/teacher/sections': () => ok([cs101Section,
        { ...cs101Section, courseSectionId: 2, courseCode: 'CS201', semesterId: 2, semester: 'Spring 2027', semesterStart: '2027-02-01', semesterEnd: '2027-06-15',
          classes: [{ ...cs101Section.classes[0], scheduleId: 2, dayOfWeek: 'TUESDAY' }] },
        { ...cs101Section, courseSectionId: 3, courseCode: 'CS999', status: 'CANCELLED' }]),
    })
    renderApp('/timetable')
    const monday = await screen.findByLabelText('Monday')
    expect(within(monday).getByRole('link', { name: /09:00–10:30.*CS101/ })).toHaveAttribute('href', '/sections/1')
    expect(screen.queryByText('CS201')).not.toBeInTheDocument()
    expect(screen.queryByText('CS999')).not.toBeInTheDocument()

    await userEvent.setup().selectOptions(screen.getByLabelText('Semester'), 'Spring 2027')
    expect(within(screen.getByLabelText('Tuesday')).getByText('CS201')).toBeInTheDocument()
    expect(screen.queryByText('CS101')).not.toBeInTheDocument()
  })
})

describe('scores from a spreadsheet', () => {
  const sheetRow = (n: number, extra: object) => ({ row: n, universityNumber: `2026-000${n}`, studentName: `Student ${n}`, outcome: 'NEW', message: null,
    studentId: n, submissionId: null, version: null, oldScore: null, score: null, feedback: null, ...extra })
  const page = () => ok({ courseSectionId: 1, courseCode: 'CS101', sectionCode: 'A', assessment: summary(1, 'Midterm', { maxPoints: 50, submitted: 2, graded: 1 }),
    rows: [row(2, 'Leyla Mammadova', { submissionId: 11, status: 'SUBMITTED', submittedAt: '2026-09-12T10:00:00', version: 2 })] })

  it('stops at problems, then previews and saves what changes', async () => {
    let rows = [sheetRow(2, { score: 40, submissionId: 11, version: 2 }), sheetRow(3, { outcome: 'PROBLEM', message: 'The score is not a number: x' })]
    const server = teacherBackend({
      'GET /api/teacher/assessments/1/submissions': page,
      'POST /api/teacher/assessments/1/scores/check': () => ok({ rows }),
      'POST /api/teacher/assessments/1/scores': () => ok({ saved: 2 }),
    })
    renderApp('/grading/1')
    const user = userEvent.setup()
    const file = new File(['x'], 'scores.csv', { type: 'text/csv' })
    await user.click(await screen.findByText('Upload scores from a spreadsheet'))
    await user.upload(screen.getByLabelText('CSV file with scores'), file)
    expect(await screen.findByText('The score is not a number: x')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /^Save \d/ })).not.toBeInTheDocument()

    rows = [sheetRow(2, { score: 40, submissionId: 11, version: 2 }),
      sheetRow(3, { outcome: 'CHANGED', oldScore: 30, score: 35, submissionId: 12, version: 5, feedback: 'Better' }),
      sheetRow(4, { outcome: 'NOT_IN_SECTION', score: 9 }), sheetRow(6, { score: 12 }), sheetRow(5, { outcome: 'SAME', score: 9 })]
    await user.upload(screen.getByLabelText('CSV file with scores'), file)
    expect(await screen.findByText('Skipped: no longer in the section')).toBeInTheDocument()
    expect(screen.getByRole('row', { name: /Student 3 30 → ?35 Better/ })).toBeInTheDocument()
    expect(screen.getByText(/New grades: 2\. Changed grades: 1\./)).toBeInTheDocument()

    expect(screen.getByText(/^Students who handed nothing in here and will be graded: 1\./)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Save 3 scores' }))
    await user.click(screen.getByRole('button', { name: 'Save' }))
    expect(await screen.findByText('2 scores saved.')).toBeInTheDocument()
    expect(server.calls.find((c) => c.path === '/api/teacher/assessments/1/scores')?.body).toEqual({ scores: [
      { studentId: 2, submissionId: 11, score: 40, feedback: null, version: 2 }, { studentId: 3, submissionId: 12, score: 35, feedback: 'Better', version: 5 },
      { studentId: 6, submissionId: null, score: 12, feedback: null, version: null }] })
    expect(screen.queryByText('Skipped: no longer in the section')).not.toBeInTheDocument()
  })

  it('checks the file again when someone graded in between', async () => {
    let checks = 0
    teacherBackend({
      'GET /api/teacher/assessments/1/submissions': page,
      'POST /api/teacher/assessments/1/scores/check': () => {
        checks++
        return ok({ rows: [checks === 1 ? sheetRow(2, { score: 40, submissionId: 11, version: 2 })
          : sheetRow(2, { outcome: 'CHANGED', oldScore: 30, score: 40, submissionId: 11, version: 3 })] })
      },
      'POST /api/teacher/assessments/1/scores': stale,
    })
    renderApp('/grading/1')
    const user = userEvent.setup()
    await user.click(await screen.findByText('Upload scores from a spreadsheet'))
    await user.upload(screen.getByLabelText('CSV file with scores'), new File(['x'], 'scores.csv', { type: 'text/csv' }))
    await user.click(await screen.findByRole('button', { name: 'Save 1 score' }))
    await user.click(screen.getByRole('button', { name: 'Save' }))
    await user.click(await screen.findByRole('button', { name: 'Reload' }))
    expect(await screen.findByText(/Changed grades: 1\./)).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })
})

describe('grading without handed-in work', () => {
  it('lists the whole class for an exam on paper, and can take a grade back', async () => {
    let graded = false
    const server = teacherBackend({
      'GET /api/teacher/assessments/1/submissions': () => ok({
        courseSectionId: 1, courseCode: 'CS101', sectionCode: 'A', assessment: summary(1, 'Final', { maxPoints: 50, gradedWithoutWork: graded ? 1 : 0 }),
        rows: [row(1, 'Aysel Aliyeva', graded ? { submissionId: 31, status: 'GRADED', score: 42, version: 0 } : {}), row(2, 'Babak Bayramov'),
          row(3, 'Gone Student', { enrollmentStatus: 'DROPPED', submissionId: 5, status: 'GRADED', score: 1, version: 0 })],
      }),
      'POST /api/teacher/grade': () => { graded = true; return ok({ submissionId: 31, version: 0 }) },
      'DELETE /api/teacher/grade/31?version=0': () => { graded = false; return ok(null) },
    })
    renderApp('/grading/1')
    const user = userEvent.setup()
    const aysel = await screen.findByRole('article', { name: 'Aysel Aliyeva' })
    expect(within(aysel).queryByRole('button', { name: /^Remove grade(:|$)/ })).not.toBeInTheDocument()
    await user.type(within(aysel).getByLabelText(/Score/), '42{Enter}')
    expect(await screen.findByText('Saved: Aysel Aliyeva, 42 / 50')).toBeInTheDocument()
    expect(server.calls.find((c) => c.method === 'POST')?.body).toEqual({ assessmentId: 1, studentId: 1, score: 42, feedback: null })
    await vi.waitFor(() => expect(within(screen.getByRole('article', { name: 'Babak Bayramov' })).getByLabelText(/Score/)).toHaveFocus())
    expect(await screen.findByText(/0 submitted, 1 graded/)).toBeInTheDocument()

    await user.click(await within(aysel).findByRole('button', { name: /^Remove grade(:|$)/ }))
    await user.click(within(aysel).getByRole('button', { name: /^Remove grade(:|$)/ }))
    expect(await screen.findByText('Grade removed: Aysel Aliyeva')).toBeInTheDocument()
    expect(within(aysel).getByLabelText(/Score/)).toHaveValue(null)
    expect(await within(aysel).findByText('Nothing submitted')).toBeInTheDocument()
  })
})

describe('grading with the keyboard', () => {
  it('saves with Enter or Ctrl+Enter and moves to the next paper', async () => {
    const waiting = (id: number, name: string) =>
      row(id, name, { submissionId: 10 + id, status: 'SUBMITTED', submittedAt: '2026-09-10T10:00:00', version: 0 })
    const graded = new Set<number>()
    const server = teacherBackend({
      'GET /api/teacher/assessments/1/submissions': () => ok({
        courseSectionId: 1, courseCode: 'CS101', sectionCode: 'A',
        assessment: summary(1, 'Midterm', { maxPoints: 50, submitted: 3, graded: graded.size }),
        rows: [waiting(1, 'Aysel Aliyeva'), waiting(2, 'Babak Bayramov'), waiting(3, 'Cavid Cafarov')]
          .map((r) => graded.has(r.submissionId!) ? { ...r, status: 'GRADED', score: 40 } : r),
      }),
      'POST /api/teacher/grade': (b) => { graded.add((b as { submissionId: number }).submissionId); return ok({ version: 1 }) },
    })
    renderApp('/grading/1')
    const user = userEvent.setup()

    await user.type(within(await screen.findByRole('article', { name: 'Aysel Aliyeva' })).getByLabelText(/Score/), '40{Enter}')
    expect(await screen.findByText('Saved: Aysel Aliyeva, 40 / 50')).toBeInTheDocument()
    // The cursor is in the next paper's score: typing goes straight there.
    await vi.waitFor(() => expect(within(screen.getByRole('article', { name: 'Babak Bayramov' })).getByLabelText(/Score/)).toHaveFocus())
    await user.keyboard('35')
    await user.type(within(screen.getByRole('article', { name: 'Babak Bayramov' })).getByLabelText(/Feedback/), 'Good{Control>}{Enter}{/Control}')

    expect(await screen.findByText('Saved: Babak Bayramov, 35 / 50')).toBeInTheDocument()
    await vi.waitFor(() => expect(within(screen.getByRole('article', { name: 'Cavid Cafarov' })).getByLabelText(/Score/)).toHaveFocus())
    expect(server.calls.filter((c) => c.method === 'POST').map((c) => c.body)).toEqual([
      { submissionId: 11, score: 40, feedback: null, version: 0 },
      { submissionId: 12, score: 35, feedback: 'Good', version: 0 },
    ])
  })
})

describe('exam papers and ratings', () => {
  it('sends a paper as a file, without a link', async () => {
    const server = teacherBackend({
      'GET /api/teacher/exams': () => ok([{ examId: 1, courseSectionId: 1, courseCode: 'CS101', teacherId: 1, examType: 'MIDTERM',
        fileUrl: null, files: [{ id: 5, name: 'midterm.docx', size: 4096 }], status: 'PENDING', adminComment: null }]),
      'POST /api/teacher/exams': () => ok({}),
    })
    renderApp('/exams')
    const user = userEvent.setup()
    expect(await screen.findByRole('button', { name: 'Download midterm.docx' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Open' })).not.toBeInTheDocument()

    await user.selectOptions(screen.getByLabelText('Section'), '1')
    expect(screen.getByRole('button', { name: 'Send for review' })).toBeDisabled()
    await user.upload(screen.getByLabelText('Attach files'), new File(['x'], 'final.pdf'))
    await user.click(screen.getByRole('button', { name: 'Send for review' }))
    expect(await screen.findByText('Sent for review.')).toBeInTheDocument()
    const form = server.calls.find((c) => c.method === 'POST')!.body as FormData
    expect([form.get('examType'), form.has('fileUrl'), (form.get('files') as File).name]).toEqual(['MIDTERM', false, 'final.pdf'])
    expect(screen.queryByText('final.pdf')).not.toBeInTheDocument()
  })

  it('sends a paper and lists papers with the admin comment', async () => {
    let papers: ExamPaper[] = [{ examId: 1, courseSectionId: 1, courseCode: 'CS101', teacherId: 1, examType: 'MIDTERM',
      fileUrl: 'https://x.test/m.pdf', files: [], status: 'REJECTED', adminComment: 'Question 3 is unclear' }]
    const server = teacherBackend({
      'GET /api/teacher/exams': () => ok(papers),
      'POST /api/teacher/exams': () => {
        papers = [...papers, { ...papers[0], examId: 2, examType: 'FINAL', status: 'PENDING', adminComment: null }]
        return ok(papers[1])
      },
    })
    renderApp('/exams')
    const user = userEvent.setup()

    expect(await screen.findByText('Question 3 is unclear')).toBeInTheDocument()
    await user.selectOptions(screen.getByLabelText('Section'), '1')
    await user.selectOptions(screen.getByLabelText('Type'), 'FINAL')
    await user.type(screen.getByLabelText('Link to the paper (optional)'), 'https://x.test/final.pdf')
    await user.click(screen.getByRole('button', { name: 'Send for review' }))

    expect(await screen.findByText('Sent for review.')).toBeInTheDocument()
    expect(await screen.findByText('Pending')).toBeInTheDocument()
    expect(server.calls.find((c) => c.method === 'POST')?.body)
      .toEqual({ courseSectionId: 1, examType: 'FINAL', fileUrl: 'https://x.test/final.pdf' })
  })

  it('shows the average and the comments', async () => {
    teacherBackend({
      'GET /api/teacher/feedback': () => ok({ average: 4.5, count: 2, ratings: [
        { rating: 5, comment: 'Great', courseCode: 'CS101', sectionCode: 'A', createdAt: '2026-09-15T10:00:00' },
        { rating: 4, comment: null, courseCode: 'CS101', sectionCode: 'A', createdAt: null },
      ] }),
    })
    renderApp('/ratings')

    expect(await screen.findByText('4.5 / 5')).toBeInTheDocument()
    expect(screen.getByText('Great')).toBeInTheDocument()
    expect(screen.getByLabelText('4 of 5')).toBeInTheDocument()
    expect(screen.getByText('No comment')).toBeInTheDocument()
  })
})
