import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { adminBackend } from '../test/admin'
import { fail, ok, stale } from '../test/fakeServer'
import { renderApp } from '../test/renderApp'
import { studentBackend } from '../test/student'

const info = { enabled: true, left: 20, rules: 'Pass with 60 points.', rulesUpdatedAt: '2026-12-01T10:00:00' }

describe('assistant', () => {
  it('answers a suggested question and sends the conversation along with the next one', async () => {
    let left = 20
    const { calls } = studentBackend({
      'GET /api/student/assistant': () => ok(info),
      'POST /api/student/assistant': () => ok({ answer: `Answer ${21 - left}`, left: --left }),
    })
    const user = userEvent.setup()
    const page = renderApp('/assistant')

    await user.click(await screen.findByRole('button', { name: 'When can I take a second exam?' }))
    const talk = screen.getByRole('log', { name: 'Conversation' })
    expect(await within(talk).findByText('Answer 1')).toBeInTheDocument()
    expect(screen.getByText('19 questions left today')).toBeInTheDocument()

    await user.type(screen.getByRole('textbox', { name: 'Your question' }), 'And in CS101?{Enter}')
    expect(await within(talk).findByText('Answer 2')).toBeInTheDocument()
    expect(calls.filter((c) => c.method === 'POST')[1].body).toEqual({
      question: 'And in CS101?', earlier: [{ question: 'When can I take a second exam?', answer: 'Answer 1' }],
    })

    // Still there after leaving the page, until the student starts over.
    page.unmount()
    renderApp('/assistant')
    expect(await screen.findByText('Answer 1')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Start over' }))
    expect(screen.queryByText('Answer 1')).not.toBeInTheDocument()
  })

  it('gives the question back when there is no answer', async () => {
    studentBackend({
      'GET /api/student/assistant': () => ok(info),
      'POST /api/student/assistant': () => fail(503, 'The assistant is busy right now.'),
    })
    const user = userEvent.setup()
    renderApp('/assistant')
    await user.type(await screen.findByRole('textbox', { name: 'Your question' }), 'Can I pass?{Enter}')
    expect(await screen.findByRole('alert')).toHaveTextContent('busy')
    expect(screen.getByRole('textbox', { name: 'Your question' })).toHaveValue('Can I pass?')
  })

  it('shows only the rules when it is off', async () => {
    studentBackend({ 'GET /api/student/assistant': () => ok({ ...info, enabled: false }) })
    renderApp('/assistant')
    expect(await screen.findByText('Pass with 60 points.')).toBeVisible()
    expect(screen.queryByRole('textbox')).not.toBeInTheDocument()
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
