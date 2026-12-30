import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { adminBackend } from '../test/admin'
import { fail, ok, stale } from '../test/fakeServer'
import { renderApp } from '../test/renderApp'
import { studentBackend } from '../test/student'

const info = { enabled: true, left: 20, rules: 'Pass with 60 points.', rulesUpdatedAt: '2026-12-01T10:00:00' }

const reply = (answer: string, page: string | null = null, open = false, left = 19) => ok({ answer, page, open, left })

describe('assistant', () => {
  it('is a button on every student page, outside the menu, and keeps the conversation between pages', async () => {
    let n = 0
    const { calls } = studentBackend({
      'GET /api/student/assistant': () => ok(info),
      'GET /api/student/attendance': () => ok([]),
      'POST /api/student/assistant': () => { n += 1; return reply(`Answer ${n}`, n === 1 ? 'attendance' : null) },
    })
    const user = userEvent.setup()
    const page = renderApp('/')

    const button = await screen.findByRole('button', { name: 'Assistant' })
    expect(within(screen.getByRole('navigation', { name: 'Main' })).queryByRole('link', { name: 'Assistant' })).not.toBeInTheDocument()
    expect(calls.some((c) => c.path === '/api/student/assistant')).toBe(false)
    await user.click(button)
    const chat = within(await screen.findByRole('dialog', { name: 'Assistant' }))
    await user.click(await chat.findByRole('button', { name: 'When is an absence excused?' }))
    expect(await chat.findByText('Answer 1')).toBeInTheDocument()
    expect(chat.getByText('19 questions left today')).toBeInTheDocument()

    // The page it is about is offered, not opened.
    expect(screen.queryByRole('heading', { level: 1, name: 'Attendance' })).not.toBeInTheDocument()
    await user.click(chat.getByRole('link', { name: 'Attendance' }))
    expect(await screen.findByRole('heading', { level: 1, name: 'Attendance' })).toBeInTheDocument()
    expect(chat.getByText('Answer 1')).toBeVisible()

    await user.type(chat.getByRole('textbox', { name: 'Your question' }), 'And in CS101?{Enter}')
    expect(await chat.findByText('Answer 2')).toBeInTheDocument()
    expect(calls.filter((c) => c.method === 'POST')[1].body).toEqual({
      question: 'And in CS101?', earlier: [{ question: 'When is an absence excused?', answer: 'Answer 1' }],
    })

    // Still there after a reload, until the student starts over.
    page.unmount()
    renderApp('/')
    expect(await screen.findByText('Answer 1')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Start over' }))
    expect(screen.queryByText('Answer 1')).not.toBeInTheDocument()
  })

  it('opens the page the student asks for', async () => {
    studentBackend({
      'GET /api/student/assistant': () => ok(info),
      'GET /api/student/attendance': () => ok([]),
      'POST /api/student/assistant': () => reply('Here is your attendance.', 'attendance', true),
    })
    const user = userEvent.setup()
    renderApp('/')
    await user.click(await screen.findByRole('button', { name: 'Assistant' }))
    await user.type(await screen.findByRole('textbox', { name: 'Your question' }), 'Open my attendance{Enter}')
    expect(await screen.findByRole('heading', { level: 1, name: 'Attendance' })).toBeInTheDocument()
    expect(screen.getByText('Here is your attendance.')).toBeVisible()
  })

  it('ignores a page it does not know', async () => {
    studentBackend({
      'GET /api/student/assistant': () => ok(info),
      'POST /api/student/assistant': () => reply('Hm.', 'admin', true),
    })
    const user = userEvent.setup()
    renderApp('/')
    await user.click(await screen.findByRole('button', { name: 'Assistant' }))
    await user.type(await screen.findByRole('textbox', { name: 'Your question' }), 'Open admin{Enter}')
    expect(await screen.findByText('Hm.')).toBeInTheDocument()
    expect(screen.getByRole('heading', { level: 1, name: /Welcome/ })).toBeInTheDocument()
  })

  it('closes with Escape and gives the focus back to the button', async () => {
    studentBackend({ 'GET /api/student/assistant': () => ok(info) })
    const user = userEvent.setup()
    renderApp('/')
    const button = await screen.findByRole('button', { name: 'Assistant' })
    await user.click(button)
    await screen.findByRole('textbox', { name: 'Your question' })
    await user.keyboard('{Escape}')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(button).toHaveFocus()
  })

  it('gives the question back when there is no answer', async () => {
    studentBackend({
      'GET /api/student/assistant': () => ok(info),
      'POST /api/student/assistant': () => fail(503, 'The assistant is busy right now.'),
    })
    const user = userEvent.setup()
    renderApp('/')
    await user.click(await screen.findByRole('button', { name: 'Assistant' }))
    await user.type(await screen.findByRole('textbox', { name: 'Your question' }), 'Can I pass?{Enter}')
    expect(await screen.findByText('The assistant is busy right now.')).toBeInTheDocument()
    expect(screen.getByRole('textbox', { name: 'Your question' })).toHaveValue('Can I pass?')
  })

  it('leads to the rules when it is off', async () => {
    studentBackend({ 'GET /api/student/assistant': () => ok({ ...info, enabled: false }) })
    const user = userEvent.setup()
    renderApp('/')
    await user.click(await screen.findByRole('button', { name: 'Assistant' }))
    await user.click(await screen.findByRole('link', { name: 'University rules' }))
    expect(await screen.findByText('Pass with 60 points.')).toBeVisible()
    expect(screen.queryByRole('textbox')).not.toBeInTheDocument()
  })

  it('is only for students', async () => {
    adminBackend({ 'GET /api/admin/university-rules': () => ok({ text: '', updatedAt: null, version: 0 }) })
    renderApp('/admin/rules')
    await screen.findByRole('textbox', { name: 'Rules' })
    expect(screen.queryByRole('button', { name: 'Assistant' })).not.toBeInTheDocument()
  })
})

describe('university rules', () => {
  it('are edited by the office, noticing a change by someone else', async () => {
    let rules = { text: 'Old', updatedAt: null as string | null, version: 0 }
    const { calls } = adminBackend({
      'GET /api/admin/university-rules': () => ok(rules),
      'PUT /api/admin/university-rules': (body) => {
        const b = body as { text: string; version: number }
        if (b.version === 0) { rules = { ...rules, text: 'Theirs', version: 1 }; return stale() }
        rules = { ...rules, text: b.text, version: 2 }
        return ok(rules)
      },
    })
    const user = userEvent.setup()
    renderApp('/admin/rules')
    const box = await screen.findByRole('textbox', { name: 'Rules' })
    await user.type(box, ' and new')
    await user.click(screen.getByRole('button', { name: 'Save' }))
    await user.click(await screen.findByRole('button', { name: 'Reload' }))
    expect(box).toHaveValue('Old and new')
    await user.click(screen.getByRole('button', { name: 'Save' }))
    expect(await screen.findByText('Saved.')).toBeInTheDocument()
    await waitFor(() => expect(calls.filter((c) => c.method === 'PUT').at(-1)?.body).toEqual({ text: 'Old and new', version: 1 }))
  })
})
