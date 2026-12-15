import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it } from 'vitest'
import { adminBackend } from '../test/admin'
import { ok } from '../test/fakeServer'
import { renderApp } from '../test/renderApp'

afterEach(() => {
  localStorage.removeItem('lms.theme')
  localStorage.removeItem('lms.sidebar')
  delete document.documentElement.dataset.theme
})

const dashboard = () => adminBackend({
  'GET /api/admin/exams': () => ok([]),
  'GET /api/admin/semesters': () => ok([]),
})

describe('side menu icons', () => {
  it('switches between light and dark and remembers the pick', async () => {
    dashboard()
    renderApp('/')
    const user = userEvent.setup()

    await user.click(await screen.findByRole('button', { name: 'Switch to dark theme' }))
    expect(document.documentElement.dataset.theme).toBe('dark')
    expect(localStorage.getItem('lms.theme')).toBe('dark')

    await user.click(screen.getByRole('button', { name: 'Switch to light theme' }))
    expect(document.documentElement.dataset.theme).toBe('light')
    expect(localStorage.getItem('lms.theme')).toBe('light')
  })

  it('hides and shows the menu and remembers it', async () => {
    dashboard()
    renderApp('/')
    const user = userEvent.setup()

    await user.click(await screen.findByRole('button', { name: 'Hide the menu' }))
    expect(screen.getByRole('navigation', { name: 'Main' }).closest('aside')).toHaveClass('collapsed')
    expect(localStorage.getItem('lms.sidebar')).toBe('folded')

    await user.click(screen.getByRole('button', { name: 'Show the menu' }))
    expect(screen.getByRole('navigation', { name: 'Main' }).closest('aside')).not.toHaveClass('collapsed')
    expect(localStorage.getItem('lms.sidebar')).toBeNull()
  })
})
