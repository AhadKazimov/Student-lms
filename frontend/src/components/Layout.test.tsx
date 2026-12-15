import { cleanup, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it } from 'vitest'
import { adminBackend, adminMe } from '../test/admin'
import { ok, type Reply } from '../test/fakeServer'
import { renderApp } from '../test/renderApp'
import { setLanguage } from '../i18n'

afterEach(() => {
  // Unmount first: a signed-in screen still showing would save its language back when it changes here.
  cleanup()
  localStorage.removeItem('lms.theme')
  localStorage.removeItem('lms.sidebar')
  delete document.documentElement.dataset.theme
  setLanguage('en')
  localStorage.removeItem('lms.lang')
})

const dashboard = (language?: string, routes: Record<string, (body: unknown) => Reply> = {}) =>
  adminBackend({
    'GET /api/admin/exams': () => ok([]),
    'GET /api/admin/semesters': () => ok([]),
    ...(language ? { 'GET /api/account/me': () => ok({ ...adminMe, language }) } : {}),
    ...routes,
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

describe('language picker', () => {
  it('redraws the screens in the chosen language and remembers it', async () => {
    dashboard()
    renderApp('/')
    const user = userEvent.setup()
    expect(await screen.findByRole('heading', { name: 'Dashboard' })).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Русский' }))
    expect(await screen.findByRole('heading', { name: 'Главная' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Пользователи' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Русский' })).toHaveAttribute('aria-pressed', 'true')
    expect(localStorage.getItem('lms.lang')).toBe('ru')

    await user.click(screen.getByRole('button', { name: 'Azərbaycanca' }))
    expect(await screen.findByRole('heading', { name: 'İdarə paneli' })).toBeInTheDocument()
  })

  it('saves the pick to the account, so emails come in it', async () => {
    const { calls } = dashboard('en', { 'PUT /api/account/language': (body) => ok(body) })
    renderApp('/')
    const user = userEvent.setup()
    await screen.findByRole('heading', { name: 'Dashboard' })
    expect(calls.some((c) => c.path === '/api/account/language')).toBe(false)

    await user.click(screen.getByRole('button', { name: 'Русский' }))
    await screen.findByRole('heading', { name: 'Главная' })
    await waitFor(() => expect(calls.find((c) => c.path === '/api/account/language')?.body).toEqual({ language: 'ru' }))
  })

  it('takes the language of the account in a browser where none was picked', async () => {
    dashboard('az')
    renderApp('/')
    expect(await screen.findByRole('heading', { name: 'İdarə paneli' })).toBeInTheDocument()
  })
})
