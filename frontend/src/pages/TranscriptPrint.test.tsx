import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { adminBackend } from '../test/admin'
import { ok } from '../test/fakeServer'
import { renderApp } from '../test/renderApp'
import { studentBackend } from '../test/student'

const course = (courseCode: string, semester: string, letterGrade: string, counted = true) =>
  ({ courseCode, courseName: 'Course', credits: 3, sectionCode: 'K', semester, finalGrade: 70, letterGrade, counted })
const transcript = {
  studentId: 1, studentName: 'Ali Valiyev', universityNumber: '2026-0001', specializationName: 'Computer Science',
  departmentName: 'Engineering', admissionYear: 2022, status: 'GRADUATED', graduationYear: 2026, universityName: 'Test University',
  cumulativeGpa: 2.5, totalCreditsCompleted: 9,
  courses: [course('MATH 101', 'Fall 2022', 'F', false), course('CMS 115', 'Fall 2022', 'A'), course('MATH 101', 'Spring 2023', 'C'), course('ART 1', 'Spring 2023', 'F')],
}

describe('the printable transcript', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('is a student\'s own, unofficial copy', async () => {
    const print = vi.fn()
    vi.stubGlobal('print', print)
    studentBackend({ 'GET /api/student/transcript': () => ok(transcript) })
    renderApp('/transcript')
    const user = userEvent.setup()
    await user.click(await screen.findByRole('link', { name: 'Print or save as PDF' }))

    expect(await screen.findByRole('heading', { name: 'Academic transcript: Ali Valiyev' })).toBeInTheDocument()
    const paper = within(screen.getByRole('article'))
    expect(paper.getByText('Test University')).toBeInTheDocument()
    expect(paper.getByText('Graduated · 2026')).toBeInTheDocument()
    // One heading per semester; neither failed courses nor uncounted attempts earn credits.
    expect(paper.getAllByRole('rowheader').map((h) => h.textContent)).toEqual(['Fall 2022', 'Spring 2023'])
    expect(paper.getByText('Credits earned:', { exact: false })).toHaveTextContent('Credits earned: 6 · Cumulative GPA: 2.5 / 4')
    expect(paper.getByText(/not an official document/)).toBeInTheDocument()
    expect(paper.queryByText('Stamp')).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Print' }))
    expect(print).toHaveBeenCalledOnce()
  })

  it('has lines for a signature and stamp when staff print it', async () => {
    adminBackend({ 'GET /api/admin/students/1/transcript': () => ok({ ...transcript, universityName: null }) })
    renderApp('/admin/students/1/transcript')
    expect(await screen.findByText('Stamp')).toBeInTheDocument()
    expect(screen.queryByText(/not an official document/)).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: '← Ali Valiyev' })).toHaveAttribute('href', '/admin/students/1')
  })
})

describe('the proof of study', () => {
  const student = (status: string) => ({ studentId: 1, firstName: 'Ali', lastName: 'Valiyev', email: 'ali@uni.edu', universityNumber: '2026-0001',
    specializationName: 'Computer Science', departmentName: 'Engineering', admissionYear: 2025, yearOfStudy: 2, currentGpa: null, status, universityName: 'Test University' })

  it('confirms that a current student studies here, to sign and stamp', async () => {
    adminBackend({ 'GET /api/admin/students/1': () => ok(student('ACTIVE')) })
    renderApp('/admin/students/1/proof-of-study')
    expect(await screen.findByRole('heading', { name: 'Proof of study: Ali Valiyev' })).toBeInTheDocument()
    const paper = within(screen.getByRole('article'))
    expect(paper.getByText('Test University')).toBeInTheDocument()
    expect(paper.getByText('year 2')).toBeInTheDocument()
    expect(paper.getByText('Stamp')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Print' })).toBeInTheDocument()
  })

  it('is not for someone whose account is no longer a student account', async () => {
    adminBackend({ 'GET /api/admin/students/1': () => ok({ ...student('ACTIVE'), studentAccount: false }) })
    renderApp('/admin/students/1/proof-of-study')
    expect(await screen.findByText(/no longer belongs to a student/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Print' })).not.toBeInTheDocument()
  })

  it('is not for someone who has graduated or left', async () => {
    adminBackend({ 'GET /api/admin/students/1': () => ok(student('GRADUATED')) })
    renderApp('/admin/students/1/proof-of-study')
    expect(await screen.findByText(/Only current students.*Graduated/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Print' })).not.toBeInTheDocument()
  })
})
