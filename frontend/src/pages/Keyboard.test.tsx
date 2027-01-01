import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import type { OpenSection } from '../api/types'
import { ok, paged } from '../test/fakeServer'
import { renderApp } from '../test/renderApp'
import { section, studentBackend } from '../test/student'
import { assessments, meeting, summary, teacherBackend } from '../test/teacher'

afterEach(() => vi.unstubAllGlobals())

describe('opening a page', () => {
  it('moves the focus to its heading, but not on the first page', async () => {
    studentBackend({})
    renderApp('/timetable')
    const user = userEvent.setup()
    await screen.findByRole('heading', { level: 1, name: 'Timetable' })
    expect(document.body).toHaveFocus()

    await user.click(screen.getByRole('link', { name: 'My courses' }))
    await waitFor(() => expect(screen.getByRole('heading', { level: 1, name: 'My courses' })).toHaveFocus())
  })

  it('waits for a heading that comes with the data', async () => {
    studentBackend({ 'GET /api/student/assessments/1': () => ok([]) })
    renderApp('/courses')
    const user = userEvent.setup()

    await user.click(await screen.findByRole('link', { name: /CS101/ }))
    await waitFor(() => expect(screen.getByRole('heading', { level: 1, name: /CS101/ })).toHaveFocus())
  })

  it('offers to skip the menu as the first stop', async () => {
    studentBackend({})
    renderApp('/timetable')
    const user = userEvent.setup()
    await screen.findByRole('heading', { level: 1 })

    await user.tab()
    expect(screen.getByRole('link', { name: 'Skip to the page' })).toHaveFocus()
    await user.keyboard('{Enter}')
    expect(screen.getByRole('main')).toHaveFocus()
  })
})

describe('confirm questions', () => {
  it('take the focus, confirm nothing on a second Enter, and give it back on Escape and Cancel', async () => {
    const server = studentBackend({ 'GET /api/student/sections/open': () => paged([section(5, 'CS201')]) })
    renderApp('/enroll?joinable=0')
    const user = userEvent.setup()
    const button = () => screen.getByRole('button', { name: 'Enroll: CS201 Section A' });
    (await screen.findByRole('button', { name: 'Enroll: CS201 Section A' })).focus()

    await user.keyboard('{Enter}')
    expect(screen.getByRole('group', { name: /^Enroll in CS201 Section A\?/ })).toHaveFocus()
    await user.keyboard('{Enter}')
    await user.keyboard('{Escape}')
    expect(button()).toHaveFocus()

    await user.keyboard('{Enter}')
    await user.tab()
    await user.tab()
    expect(screen.getByRole('button', { name: 'Cancel' })).toHaveFocus()
    await user.keyboard('{Enter}')
    expect(button()).toHaveFocus()
    expect(server.calls.some((c) => c.method === 'POST')).toBe(false)
  })

  it('leave the focus on the card when the button goes away', async () => {
    let sections: OpenSection[] = [section(5, 'CS201')]
    studentBackend({
      'GET /api/student/sections/open': () => paged(sections),
      'POST /api/student/enroll': () => {
        sections = [section(5, 'CS201', { myEnrollmentStatus: 'ACTIVE' })]
        return ok({ enrollmentId: 2 })
      },
    })
    renderApp('/enroll?joinable=0')
    const user = userEvent.setup();
    (await screen.findByRole('button', { name: 'Enroll: CS201 Section A' })).focus()

    await user.keyboard('{Enter}')
    await user.tab()
    await user.keyboard('{Enter}')
    await screen.findByRole('link', { name: 'Open course: CS201 Section A' })
    await waitFor(() => expect(screen.getByRole('article', { name: 'CS201 Section A' })).toHaveFocus())
  })

  it('leave the focus on the page when the whole card goes away', async () => {
    let list = [summary(2, 'Draft quiz')]
    teacherBackend({
      'GET /api/teacher/sections/1/assessments': () => ok(assessments(list)),
      'DELETE /api/teacher/assessments/2': () => { list = []; return ok({ message: 'Assessment deleted' }) },
    })
    renderApp('/sections/1?tab=assessments')
    const user = userEvent.setup();
    (await screen.findByRole('button', { name: 'Delete: Draft quiz' })).focus()

    await user.keyboard('{Enter}')
    await user.tab()
    await user.keyboard('{Enter}')
    await waitFor(() => expect(screen.queryByRole('article', { name: 'Draft quiz' })).not.toBeInTheDocument())
    await waitFor(() => expect(document.body).not.toHaveFocus())
    expect(screen.getByRole('main')).toContainElement(document.activeElement as HTMLElement)
  })
})

describe('arrow keys', () => {
  it('choose a status, and Tab passes a student in two steps', async () => {
    teacherBackend({ 'GET /api/teacher/attendance?scheduleId=1&date=2026-09-07': () => ok(meeting('2026-09-07', { 1: 'LATE' })) })
    renderApp('/sections/1?tab=attendance&schedule=1&date=2026-09-07')
    const user = userEvent.setup()
    const groups = await screen.findAllByRole('radiogroup')
    const first = within(groups[0])

    first.getByRole('radio', { name: 'Late' }).focus()
    await user.keyboard('{ArrowRight}')
    expect(first.getByRole('radio', { name: 'Excused' })).toBeChecked()
    expect(first.getByRole('radio', { name: 'Excused' })).toHaveFocus()
    await user.keyboard('{ArrowLeft}{ArrowLeft}{ArrowLeft}')
    expect(first.getByRole('radio', { name: 'Absent' })).toBeChecked()

    await user.tab()
    await user.tab()
    // Passing an unmarked student marks nothing.
    const second = within(groups[1])
    expect(second.getByRole('radio', { name: 'Present' })).toHaveFocus()
    expect(second.queryByRole('radio', { checked: true })).not.toBeInTheDocument()
  })

  it('switch tabs, which name their content', async () => {
    studentBackend({ 'GET /api/student/assessments/1': () => ok([]) })
    renderApp('/courses/1')
    const user = userEvent.setup();
    (await screen.findByRole('tab', { name: 'Assessments' })).focus()
    expect(screen.getByRole('tabpanel', { name: 'Assessments' })).toBeInTheDocument()

    await user.keyboard('{ArrowLeft}')
    expect(screen.getByRole('tab', { name: 'Teachers' })).toHaveFocus()
    expect(screen.getByRole('tabpanel', { name: 'Teachers' })).toBeInTheDocument()
  })
})
