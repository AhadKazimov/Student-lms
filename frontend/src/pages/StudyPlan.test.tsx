import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import type { PlanCourse, PlanProgress, StudyPlan } from '../api/types'
import { adminBackend, section as adminSection } from '../test/admin'
import { ok, paged, type Reply } from '../test/fakeServer'
import { renderApp } from '../test/renderApp'
import { ali, section, studentBackend } from '../test/student'

const course = (id: number, code: string, status: PlanProgress | null, letterGrade: string | null = null): PlanCourse =>
  ({ courseId: id, courseCode: code, courseName: `${code} course`, credits: 3, status, letterGrade, semester: letterGrade ? 'Fall 2025' : null })

const plan: StudyPlan = {
  programId: 9, programCode: 'CS', programName: 'Computer Science', totalCredits: 128, earnedCredits: 31, takingCredits: 15,
  terms: [
    { year: 1, season: 'FALL', credits: 6, current: false, items: [
      { id: 1, listId: null, listName: null, credits: 3, course: course(1, 'MATH 101', 'PASSED', 'C'), status: 'PASSED' },
      { id: 2, listId: null, listName: null, credits: 3, course: course(2, 'MATH 105', 'FAILED', 'F'), status: 'FAILED' },
    ] },
    { year: 2, season: 'FALL', credits: 3, current: true, items: [
      { id: 3, listId: 5, listName: 'Humanity', credits: 3, course: null, status: 'TODO' },
    ] },
  ],
  lists: [{ id: 5, name: 'Humanity', courses: [course(3, 'PHIL 110', 'TODO')] }],
  others: [course(4, 'ART 1', 'PASSED', 'A')],
  yearOfStudy: 2,
}
const bare: StudyPlan = { ...plan, others: [], yearOfStudy: null, earnedCredits: 0, takingCredits: 0,
  terms: plan.terms.map((x) => ({ ...x, current: false, items: x.items.map((i) => ({ ...i, status: null })) })) }

const conflict = (error: string, code: string): Reply => ({ status: 409, body: { error, code } })

describe('my study plan', () => {
  it('shows each term, where the student stands and the credits', async () => {
    studentBackend({ 'GET /api/student/study-plan': () => ok(plan) })
    renderApp('/study-plan')

    expect(await screen.findByText(/31 of 128 credits earned/)).toBeInTheDocument()
    expect(screen.getByText('Computer Science').closest('p')).toHaveTextContent('Computer Science · year 2')
    const first = screen.getByRole('article', { name: 'Year 1 · Fall' })
    expect(within(first).getByText('Passed · C')).toBeInTheDocument()
    expect(within(first).getByText('Failed: take again · F')).toBeInTheDocument()
    const now = screen.getByRole('article', { name: 'Year 2 · Fall' })
    expect(within(now).getByText(/Choose from: Humanity/)).toBeInTheDocument()
    expect(within(now).getByText(/^Now/)).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Courses outside the plan' })).toBeInTheDocument()
  })

  it('says when the program has no plan', async () => {
    studentBackend({ 'GET /api/student/study-plan': () => ok({ ...plan, terms: [], lists: [], others: [] }) })
    renderApp('/study-plan')
    expect(await screen.findByText('There is no study plan for Computer Science yet.')).toBeInTheDocument()
  })
})

describe('enroll with a study plan', () => {
  it('groups the courses, shows the credits, and offers no button where the server would refuse', async () => {
    studentBackend({
      'GET /api/student/sections/open': () => ok({ page: 0, size: 50, total: 6, items: [
        section(1, 'CMS 215', { suggestion: 'PLANNED' }),
        section(2, 'MATH 105', { suggestion: 'REPEAT', lastGrade: 'F', canRepeat: true }),
        section(3, 'ENGL 102', { suggestion: 'OTHER', lastGrade: 'B', canRepeat: false }),
        section(4, 'HIST 110', { suggestion: 'OTHER', overCreditLimit: true }),
        section(5, 'MATH 310', { suggestion: 'OTHER', prerequisites: [{ courseCode: 'MATH 105', courseName: 'Calculus 2', met: false }, { courseCode: 'MATH 101', courseName: 'Calculus 1', met: true }] }),
        section(6, 'CMS 205', { suggestion: 'OTHER', prerequisites: [{ courseCode: 'CMS 140', courseName: 'Programming', met: true }] }),
      ] }),
    })
    renderApp('/enroll?joinable=0')

    expect(await screen.findByRole('heading', { name: 'Fall 2026 · In your study plan now' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Fall 2026 · To take again' })).toBeInTheDocument()
    expect(screen.getAllByRole('heading', { name: 'Fall 2026 · Other courses' })).toHaveLength(1)
    expect(screen.getByText(/: year 2 · 3 of 19 credits/)).toBeInTheDocument()

    const button = (name: string) => within(screen.getByRole('article', { name: `${name} Section A` })).queryByRole('button')
    expect(button('CMS 215')).toBeInTheDocument()
    expect(button('MATH 105')).toBeInTheDocument()
    expect(screen.getByText(/Your grade in MATH 105 so far is F/)).toBeInTheDocument()
    expect(button('ENGL 102')).not.toBeInTheDocument()
    expect(screen.getByText('Passed · B')).toBeInTheDocument()
    expect(button('HIST 110')).not.toBeInTheDocument()
    expect(screen.getByText(/over the credit limit of Fall 2026/)).toBeInTheDocument()
    expect(button('MATH 310')).not.toBeInTheDocument()
    expect(screen.getByText('Pass first: MATH 105 Calculus 2.')).toBeInTheDocument()
    expect(button('CMS 205')).toBeInTheDocument()
    expect(screen.getByText('Requires CMS 140')).toBeInTheDocument()
  })
})

describe('staff', () => {
  it('add a course and a choice to a plan, and take a line out', async () => {
    const server = adminBackend({
      'GET /api/admin/study-plans': () => ok([{ id: 9, code: 'CS', name: 'Computer Science', credits: 128 }]),
      'GET /api/admin/study-plans/9': () => ok(bare),
      'GET /api/admin/courses?q=PHIL&size=10': () => ok({ page: 0, size: 10, total: 1, items: [{ id: 3, courseCode: 'PHIL 110', courseName: 'Philosophy' }] }),
      'POST /api/admin/study-plans/9/items': () => ({ status: 204 }),
      'DELETE /api/admin/study-plan-items/2': () => ({ status: 204 }),
    })
    renderApp('/admin/study-plans?program=9')
    const user = userEvent.setup()

    const form = await screen.findByRole('form', { name: 'Add to the plan' })
    await user.selectOptions(within(form).getByLabelText('Study year'), '2')
    await user.selectOptions(within(form).getByLabelText('Term'), 'SPRING')
    await user.type(within(form).getByLabelText('Course'), 'PHIL')
    await user.click(await within(form).findByRole('button', { name: /PHIL 110/ }))
    await user.click(within(form).getByRole('button', { name: 'Add' }))
    await user.selectOptions(within(form).getByLabelText('What'), '5')
    await user.click(within(form).getByRole('button', { name: 'Add' }))
    const sent = server.calls.filter((c) => c.method === 'POST').map((c) => c.body)
    expect(sent).toEqual([{ year: 2, season: 'SPRING', courseId: 3 }, { year: 2, season: 'SPRING', listId: 5, credits: 3 }])

    const line = screen.getByText('MATH 105').closest('li')!
    await user.click(within(line).getByRole('button', { name: /Remove/ }))
    await user.click(within(line).getByRole('button', { name: /^Remove/ }))
    expect(server.calls.some((c) => c.method === 'DELETE' && c.path === '/api/admin/study-plan-items/2')).toBe(true)
  })

  it('see who failed a prerequisite, and drop them or let them stay', async () => {
    const row = (id: number, name: string, letterGrade: string | null) => ({ enrollmentId: id, studentId: id, studentName: name, email: `${id}@uni.edu`,
      courseSectionId: 7, courseCode: 'CMS 215', courseName: 'Data Structures', sectionCode: 'K', semester: 'Spring 2027',
      missing: [{ courseCode: 'CMS 205', courseName: 'Programming', letterGrade }] })
    let rows = [row(1, 'Ali Valiyev', 'F'), row(2, 'Leyla Aliyeva', null)]
    const without = (id: number) => { rows = rows.filter((r) => r.enrollmentId !== id); return { status: 204 } }
    adminBackend({
      'GET /api/admin/exams': () => ok([]),
      'GET /api/admin/dashboard?semesterId=1': () => ok({ activeStudents: 1, activeTeachers: 1, sections: 1, withoutTeacher: [], withoutTeacherCount: 0,
        nearlyFull: [], nearlyFullCount: 0, failedPrerequisiteCount: rows.length }),
      'GET /api/admin/enrollments/failed-prerequisites': () => ok({ page: 0, size: 50, total: rows.length, items: rows }),
      'POST /api/admin/enrollments/1/waive-prerequisites': () => without(1),
      'POST /api/admin/enrollments/2/drop': () => without(2),
    })
    renderApp('/')
    const user = userEvent.setup()

    expect(await screen.findByText(/2 enrollments lack a course/)).toBeInTheDocument()
    await user.click(screen.getByRole('link', { name: 'Review them' }))
    const line = async (name: string) => within((await screen.findByText(name)).closest('tr')!)
    const ali = await line('Ali Valiyev')
    expect(ali.getByText('Grade F')).toBeInTheDocument()
    expect((await line('Leyla Aliyeva')).getByText('Not finished')).toBeInTheDocument()

    await user.click(ali.getByRole('button', { name: /^Let them stay/ }))
    await user.click(within(ali.getByRole('group')).getByRole('button', { name: 'Let them stay' }))
    await waitFor(() => expect(screen.queryByText('Ali Valiyev')).not.toBeInTheDocument())
    const leyla = await line('Leyla Aliyeva')
    await user.click(leyla.getByRole('button', { name: /^Drop/ }))
    await user.click(within(leyla.getByRole('group')).getByRole('button', { name: 'Drop' }))
    expect(await screen.findByText(/^Nobody\./)).toBeInTheDocument()
  })

  it('see who finished their study plan, and mark them as graduated', async () => {
    const row = (id: number, name: string, unfinished: number) => ({ studentId: id, studentName: name, email: `${id}@uni.edu`,
      specializationName: 'Computer Science', admissionYear: 2022, credits: 128, unfinished })
    let rows = [row(1, 'Ali Valiyev', 0), row(2, 'Leyla Aliyeva', 1)]
    const server = adminBackend({
      'GET /api/admin/exams': () => ok([]),
      'GET /api/admin/dashboard?semesterId=1': () => ok({ activeStudents: 1, activeTeachers: 1, sections: 1, withoutTeacher: [], withoutTeacherCount: 0,
        nearlyFull: [], nearlyFullCount: 0, readyToGraduateCount: rows.length }),
      'GET /api/admin/students/ready-to-graduate': () => ok({ page: 0, size: 50, total: rows.length, items: rows }),
      'POST /api/admin/students/1/status': () => { rows = rows.slice(1); return ok({}) },
    })
    renderApp('/')
    const user = userEvent.setup()

    expect(await screen.findByText(/2 students have passed everything/)).toBeInTheDocument()
    await user.click(screen.getByRole('link', { name: 'See the list' }))
    const ali = within((await screen.findByText('Ali Valiyev')).closest('tr')!)
    const leyla = within(screen.getByText('Leyla Aliyeva').closest('tr')!)
    expect(leyla.getByText('Courses not finished yet: 1')).toBeInTheDocument()
    expect(leyla.queryByRole('button')).not.toBeInTheDocument()

    await user.click(ali.getByRole('button', { name: /^Mark as graduated/ }))
    await user.click(within(ali.getByRole('group')).getByRole('button', { name: 'Mark as graduated' }))
    await waitFor(() => expect(screen.queryByText('Ali Valiyev')).not.toBeInTheDocument())
    expect(server.calls.filter((c) => c.method === 'POST').map((c) => c.body)).toEqual([{ status: 'GRADUATED' }])
  })

  it('set the prerequisites of a course', async () => {
    const calculus = { id: 9, courseCode: 'MATH 310', courseName: 'Equations', description: null, credits: 3, departmentId: 1, departmentCode: 'MATH', version: 0 }
    let needs = [{ courseId: 5, courseCode: 'MATH 105', courseName: 'Calculus 2' }]
    const server = adminBackend({
      'GET /api/admin/courses': () => ok({ page: 0, size: 50, total: 1, items: [{ ...calculus, prerequisites: needs.map((n) => n.courseCode) }] }),
      'GET /api/admin/departments': () => ok([{ id: 1, code: 'MATH', name: 'Mathematics' }]),
      'GET /api/admin/courses/9/prerequisites': () => ok(needs),
      'GET /api/admin/courses?q=MATH&size=10': () => ok({ page: 0, size: 10, total: 1, items: [calculus] }),
      'POST /api/admin/courses/9/prerequisites': () => ({ status: 400, body: { error: 'A course cannot be its own prerequisite' } }),
      'DELETE /api/admin/courses/9/prerequisites/5': () => { needs = []; return { status: 204 } },
    })
    renderApp('/admin/courses')
    const user = userEvent.setup()

    expect(await screen.findByText('Requires MATH 105')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: /^Edit/ }))
    const box = await screen.findByRole('region', { name: 'Prerequisites of MATH 310' })
    await user.type(within(box).getByLabelText('Add a prerequisite'), 'MATH')
    await user.click(await within(box).findByRole('button', { name: /MATH 310/ }))
    expect(await within(box).findByRole('alert')).toHaveTextContent('its own prerequisite')
    expect(server.calls.find((c) => c.method === 'POST')?.body).toEqual({ courseId: 9 })
    await user.click(within(box).getByRole('button', { name: /^Remove/ }))
    expect(await within(box).findByText('No prerequisites.')).toBeInTheDocument()
    expect(screen.queryByText('Requires MATH 105')).not.toBeInTheDocument()
  })

  it('are warned about the credit limit and can enroll a student anyway', async () => {
    const server = adminBackend({
      'GET /api/admin/students/1': () => ok({ studentId: 1, firstName: 'Ali', lastName: 'Valiyev', email: 'ali@uni.edu', status: 'ACTIVE' }),
      'GET /api/admin/students/1/transcript': () => ok({ studentId: 1, cumulativeGpa: 0, totalCreditsCompleted: 0, courses: [] }),
      'GET /api/admin/students/1/enrollments': () => ok([]),
      'GET /api/admin/students/1/study-plan': () => ok(plan),
      'GET /api/admin/course-sections?q=CS&size=10': () => ok({ page: 0, size: 10, total: 1, items: [adminSection(7)] }),
      'POST /api/admin/course-sections/7/enrollments': (body) => (body as { anyway?: boolean }).anyway ? ok({ enrollmentId: 5 })
        : conflict('This would make 21 credits in Fall 2026; the limit is 19', 'ENROLLMENT_LIMIT'),
    })
    renderApp('/admin/students/1')
    const user = userEvent.setup()

    expect(await screen.findByText(/31 of 128 credits earned/)).toBeInTheDocument()
    await user.type(screen.getByRole('searchbox'), 'CS')
    await user.click(await screen.findByRole('button', { name: /CS101 Section A/ }))
    await user.click(screen.getByRole('button', { name: 'Enroll' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('21 credits in Fall 2026; the limit is 19')
    await user.click(screen.getByRole('button', { name: 'Enroll anyway' }))

    expect(await screen.findByRole('status')).toHaveTextContent('CS101 Section A')
    expect(server.calls.filter((c) => c.method === 'POST').map((c) => c.body)).toEqual([{ studentId: 1 }, { studentId: 1, anyway: true }])
  })

  it('are warned when they reinstate a student over the limit, and can go ahead', async () => {
    let status = 'DROPPED'
    const server = adminBackend({
      'GET /api/admin/course-sections/7': () => ok(adminSection(7)),
      'GET /api/admin/course-sections/7/enrollments': () => paged([{ id: 5, studentId: 1, userId: 3, studentName: 'Ali Valiyev', email: 'ali@uni.edu', status, enrollmentDate: '2026-09-01', finalGrade: null, letterGrade: null }]),
      'GET /api/admin/course-sections/7/exam-retakes': () => ok([]),
      'GET /api/admin/course-sections/7/waitlist': () => ok([]),
      'GET /api/admin/class-schedules?courseSectionId=7': () => ok([]),
      'POST /api/admin/enrollments/5/reinstate': () => conflict('This would make 21 credits in Fall 2026; the limit is 19', 'ENROLLMENT_LIMIT'),
      'POST /api/admin/enrollments/5/reinstate?anyway=true': () => { status = 'ACTIVE'; return ok({ message: 'done' }) },
    })
    renderApp('/admin/sections/7')
    const user = userEvent.setup()

    await user.click(await screen.findByRole('button', { name: /^Reinstate/ }))
    await user.click(within(screen.getByRole('group', { name: /Ali Valiyev/ })).getByRole('button', { name: 'Reinstate' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('21 credits in Fall 2026; the limit is 19')
    await user.click(screen.getByRole('button', { name: 'Reinstate anyway' }))

    expect(await screen.findByRole('button', { name: /^Drop/ })).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(server.calls.filter((c) => c.method === 'POST')).toHaveLength(2)
  })
})

it('tells a student on leave that they cannot enroll', async () => {
  const server = studentBackend({ 'GET /api/account/me': () => ok({ ...ali, studentStatus: 'ON_LEAVE' }) })
  renderApp('/enroll?joinable=0')
  expect(await screen.findByText(/You can't enroll in courses now. Your status: On leave/)).toBeInTheDocument()
  expect(server.calls.some((c) => c.path.startsWith('/api/student/sections/open?'))).toBe(false)
})
