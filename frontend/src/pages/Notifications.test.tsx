import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it } from 'vitest'
import { ok, paged } from '../test/fakeServer'
import { renderApp } from '../test/renderApp'
import { studentBackend } from '../test/student'

/** Two notifications, the newest unread; marking changes them as the server would. */
function backend(count = 2) {
  let rows = [
    { id: 8, kind: 'NEW_ASSESSMENT', title: 'New assessment: Quiz 1 (CS101)', text: 'Due 20 Dec 2026, 23:59.', path: '/attendance', createdAt: '2026-12-02T10:00:00', read: false },
    { id: 7, kind: 'ABSENT', title: 'Marked absent: CS101 on 2026-12-01', text: 'You were marked absent.', path: '/attendance', createdAt: '2026-12-01T10:00:00', read: true },
  ].slice(0, count)
  const readAll = () => { rows = rows.map((r) => ({ ...r, read: true })); return { status: 204 } }
  return studentBackend({
    'GET /api/notifications/unread': () => ok({ count: rows.filter((r) => !r.read).length }),
    'GET /api/notifications': () => paged(rows),
    'POST /api/notifications/8/read': readAll,
    'POST /api/notifications/read': readAll,
    'GET /api/student/attendance': () => ok([]),
  })
}

describe('notifications', () => {
  it('the bell counts the new ones, and opening one marks it read', async () => {
    const { calls } = backend()
    const user = userEvent.setup()
    renderApp('/')

    await user.click(await screen.findByRole('link', { name: 'Notifications, 1 new' }))
    const items = within(await screen.findByRole('list', { name: 'Notifications' })).getAllByRole('listitem')
    expect(within(items[0]).getByText('New')).toBeInTheDocument()
    expect(within(items[1]).queryByText('New')).not.toBeInTheDocument()

    await user.click(within(items[0]).getByRole('link', { name: 'New assessment: Quiz 1 (CS101)' }))
    expect(await screen.findByRole('heading', { level: 1, name: 'Attendance' })).toBeInTheDocument()
    expect(await screen.findByRole('link', { name: 'Notifications' })).toBeInTheDocument()
    expect(calls.some((c) => c.path === '/api/notifications/8/read')).toBe(true)
  })

  it('marks all as read, up to the newest one shown', async () => {
    const { calls } = backend()
    const user = userEvent.setup()
    renderApp('/notifications')

    await user.click(await screen.findByRole('button', { name: 'Mark all as read' }))
    await waitFor(() => expect(screen.queryByRole('button', { name: 'Mark all as read' })).not.toBeInTheDocument())
    expect(calls.find((c) => c.path === '/api/notifications/read')?.body).toEqual({ upTo: 8 })
  })

  it('says when there are none', async () => {
    backend(0)
    renderApp('/notifications')
    expect(await screen.findByText(/^No notifications yet/)).toBeInTheDocument()
  })
})
