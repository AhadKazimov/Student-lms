import { screen, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { Me } from '../../api/types'
import { adminBackend, section, users } from '../../test/admin'
import { ok, paged } from '../../test/fakeServer'
import { renderApp } from '../../test/renderApp'

const registrarMe: Me = {
  id: 9, firstName: 'Rena', lastName: 'Registrar', email: 'rena@uni.edu', role: 'REGISTRAR',
  studentId: null, teacherId: null, mustChangePassword: false,
}
const registrarRow = { id: 9, firstName: 'Rena', lastName: 'Registrar', email: 'rena@uni.edu', role: 'REGISTRAR' as const,
  active: true, universityNumber: null, studentId: null, teacherId: null }

/** The admin fake backend, logged in as a registrar; admin-only calls fail as the server would answer them. */
function registrarBackend(routes: Parameters<typeof adminBackend>[0]) {
  return adminBackend({ 'GET /api/account/me': () => ok(registrarMe), ...routes })
}

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date(2026, 8, 16, 12, 0))
})
afterEach(() => {
  vi.useRealTimers()
})

describe('registrar', () => {
  it('gets the office menu and a dashboard without exam papers', async () => {
    const server = registrarBackend({
      'GET /api/admin/dashboard?semesterId=1': () => ok({
        activeStudents: 12, activeTeachers: 3, sections: 1, withoutTeacher: [], withoutTeacherCount: 0,
        nearlyFull: [], nearlyFullCount: 0,
      }),
    })
    renderApp('/')

    const menu = await screen.findByRole('navigation', { name: 'Main' })
    const items = within(menu).getAllByRole('link').map((a) => a.textContent)
    expect(items).toEqual(['Dashboard', 'Messages', 'Users', 'Import', 'Departments', 'Courses', 'Study plans', 'University rules', 'Sections', 'Timetable', 'Rooms'])
    expect(await screen.findByText('12')).toBeInTheDocument()
    expect(screen.queryByText('Exam papers to review')).not.toBeInTheDocument()
    expect(server.calls.some((c) => c.path.startsWith('/api/admin/exams'))).toBe(false)
  })

  it('manages students and teachers but not admins or registrars, and cannot change roles', async () => {
    registrarBackend({ 'GET /api/admin/users': () => paged([...users, registrarRow]) })
    renderApp('/admin/users')

    const table = await screen.findByRole('table')
    const row = (name: string) => within(table).getByText(name).closest('tr')!
    expect(within(row('Ali Valiyev')).getByRole('button', { name: /^Issue login code(:|$)/ })).toBeInTheDocument()
    expect(within(row('Nigar Huseynova')).getByRole('button', { name: /^Deactivate(:|$)/ })).toBeInTheDocument()
    expect(within(row('System Admin')).queryByRole('button')).not.toBeInTheDocument()
    expect(within(row('Rena Registrar')).queryByRole('button')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /^Change role…(:|$)/ })).not.toBeInTheDocument()
  })

  it('sees a submitted section without History or Reopen grades', async () => {
    registrarBackend({
      'GET /api/admin/course-sections/1': () => ok(section(1, { gradesSubmittedAt: '2027-01-20T10:00:00' })),
      'GET /api/admin/course-sections/1/enrollments': () => paged([]),
      'GET /api/admin/class-schedules?sectionId=1': () => ok([]),
    })
    renderApp('/admin/sections/1')

    expect(await screen.findByText(/Final grades submitted/)).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'History' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Reopen grades…' })).not.toBeInTheDocument()
  })

  it('cannot open admin-only pages', async () => {
    registrarBackend({
      'GET /api/admin/dashboard?semesterId=1': () => ok({
        activeStudents: 0, activeTeachers: 0, sections: 0, withoutTeacher: [], withoutTeacherCount: 0,
        nearlyFull: [], nearlyFullCount: 0,
      }),
    })
    renderApp('/admin/audit')
    expect(await screen.findByRole('heading', { name: 'Dashboard' })).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Audit log' })).not.toBeInTheDocument()
  })
})
