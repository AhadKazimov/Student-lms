import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { tokenStore } from './api/client'
import type { Me } from './api/types'
import { fakeServer } from './test/fakeServer'
import { renderApp } from './test/renderApp'

const ali: Me = {
  id: 3, firstName: 'Ali', lastName: 'Valiyev', email: 'ali@uni.edu',
  role: 'STUDENT', studentId: 1, teacherId: null, mustChangePassword: false,
}
const nigar: Me = { ...ali, id: 2, firstName: 'Nigar', lastName: 'Huseynova', role: 'TEACHER', studentId: null, teacherId: 1 }

function backend(user: Me = ali, extra: Parameters<typeof fakeServer>[0] = {}) {
  return fakeServer({
    ...extra,
    'POST /api/auth/login': (body) => {
      const { email, password } = body as { email: string; password: string }
      return email === user.email && password === 'secret123'
        ? { status: 200, body: { token: 'tok-1', email, role: user.role } }
        : { status: 400, body: { error: 'Invalid email or password' } }
    },
    'GET /api/account/me': (_b, headers) =>
      headers.Authorization === 'Bearer tok-1'
        ? { status: 200, body: user }
        : { status: 401, body: { error: 'Authentication required' } },
  })
}

afterEach(() => vi.unstubAllGlobals())

describe('login and access', () => {
  it('sends a logged-out visitor to the login page', async () => {
    backend()
    renderApp('/timetable')

    expect(await screen.findByRole('heading', { name: 'Student LMS' })).toBeInTheDocument()
    expect(screen.getByLabelText('Email')).toBeInTheDocument()
  })

  it('logs a student in and opens the page they asked for', async () => {
    const server = backend()
    renderApp('/timetable')
    const user = userEvent.setup()

    await user.type(await screen.findByLabelText('Email'), ' ali@uni.edu ')
    await user.type(screen.getByLabelText('Password'), 'secret123')
    await user.click(screen.getByRole('button', { name: 'Log in' }))

    expect(await screen.findByRole('heading', { name: 'Timetable' })).toBeInTheDocument()
    expect(screen.getByText('Ali Valiyev')).toBeInTheDocument()
    expect(tokenStore.get()).toBe('tok-1')
    expect(server.calls.find((c) => c.method === 'POST')?.body).toEqual({ email: 'ali@uni.edu', password: 'secret123' })
  })

  it("shows the backend's message for a wrong password", async () => {
    backend()
    renderApp('/login')
    const user = userEvent.setup()

    await user.type(await screen.findByLabelText('Email'), 'ali@uni.edu')
    await user.type(screen.getByLabelText('Password'), 'wrong-pass')
    await user.click(screen.getByRole('button', { name: 'Log in' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Invalid email or password')
    expect(tokenStore.get()).toBeNull()
  })

  it('keeps the Log in button off until both fields are filled', async () => {
    backend()
    renderApp('/login')

    expect(await screen.findByRole('button', { name: 'Log in' })).toBeDisabled()
  })

  it('restores the session from a stored token', async () => {
    backend()
    tokenStore.set('tok-1')
    renderApp('/')

    expect(await screen.findByRole('heading', { name: 'Welcome, Ali' })).toBeInTheDocument()
  })

  it('returns to login with a notice when the stored token is rejected', async () => {
    backend()
    tokenStore.set('expired-token')
    renderApp('/')

    expect(await screen.findByText('Your session ended. Please log in again.')).toBeInTheDocument()
    expect(tokenStore.get()).toBeNull()
  })

  it('logs out', async () => {
    backend()
    tokenStore.set('tok-1')
    renderApp('/')
    const user = userEvent.setup()

    await user.click(await screen.findByRole('button', { name: 'Log out' }))

    expect(await screen.findByLabelText('Email')).toBeInTheDocument()
    expect(tokenStore.get()).toBeNull()
  })

  it('starts the next login on its own home page, not where the last person logged out', async () => {
    backend()
    tokenStore.set('tok-1')
    renderApp('/transcript')
    const user = userEvent.setup()
    expect(await screen.findByRole('heading', { name: 'Transcript' })).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Log out' }))
    await user.type(await screen.findByLabelText('Email'), 'ali@uni.edu')
    await user.type(screen.getByLabelText('Password'), 'secret123')
    await user.click(screen.getByRole('button', { name: 'Log in' }))

    expect(await screen.findByRole('heading', { name: 'Welcome, Ali' })).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Transcript' })).not.toBeInTheDocument()
  })

  it('gives an admin the admin menu and keeps them off student pages', async () => {
    backend({ ...nigar, role: 'ADMIN', teacherId: null })
    tokenStore.set('tok-1')
    renderApp('/transcript')

    const nav = await screen.findByRole('navigation')
    expect(nav).toHaveTextContent('Users')
    expect(nav).toHaveTextContent('Semesters')
    expect(nav).not.toHaveTextContent('Transcript')
    expect(await screen.findByRole('heading', { name: 'Dashboard' })).toBeInTheDocument()
  })

  it('gives a teacher the teacher menu and keeps them off student pages', async () => {
    backend(nigar)
    tokenStore.set('tok-1')
    renderApp('/transcript')

    const nav = await screen.findByRole('navigation')
    expect(nav).toHaveTextContent('My sections')
    expect(nav).not.toHaveTextContent('Transcript')
    expect(await screen.findByRole('heading', { name: 'Welcome, Nigar' })).toBeInTheDocument()
  })

  it('keeps a student off teacher pages', async () => {
    backend()
    tokenStore.set('tok-1')
    renderApp('/sections')

    expect(await screen.findByRole('heading', { name: 'Welcome, Ali' })).toBeInTheDocument()
    expect(screen.getByRole('navigation')).toHaveTextContent('Transcript')
  })

  it('shows a retry when the server cannot be reached', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')))
    tokenStore.set('tok-1')
    renderApp('/')

    expect(await screen.findByRole('alert')).toHaveTextContent('Cannot reach the server')
    expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument()
    expect(tokenStore.get()).toBe('tok-1')
  })
})

describe('sign in with Microsoft', () => {
  const ssoOn = (passwordsForAdminsOnly = false) => ({
    'GET /api/auth/sso': () => ({ status: 200, body: { enabled: true, passwordsForAdminsOnly } }),
  })

  it('offers the button only when it is set up', async () => {
    backend()
    const { unmount } = renderApp('/login')
    expect(await screen.findByLabelText('Email')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Sign in with Microsoft' })).not.toBeInTheDocument()
    unmount()

    backend(ali, ssoOn(true))
    renderApp('/login')
    expect(await screen.findByRole('link', { name: 'Sign in with Microsoft' })).toHaveAttribute('href', '/oauth2/authorization/microsoft')
    expect(screen.getByText('Administrators can also log in with a password:')).toBeInTheDocument()
  })

  it('explains why Microsoft sign-in did not get in', async () => {
    backend(ali, ssoOn())
    renderApp('/login?sso=no_account')
    expect(await screen.findByRole('alert')).toHaveTextContent('No LMS account matches your Microsoft account.')
  })

  it('trades the code for a session once and opens the app', async () => {
    const server = backend(ali, {
      'POST /api/auth/sso/exchange': (body) => (body as { code: string }).code === 'one-time-xyz'
        ? { status: 200, body: { token: 'tok-1', email: ali.email, role: 'STUDENT', mustChangePassword: false } }
        : { status: 400, body: { error: 'This sign-in link has expired or was already used. Sign in again.' } },
    })
    renderApp('/login/sso?code=one-time-xyz')

    expect(await screen.findByText('Ali Valiyev')).toBeInTheDocument()
    expect(tokenStore.get()).toBe('tok-1')
    expect(server.calls.filter((c) => c.path === '/api/auth/sso/exchange')).toHaveLength(1)
  })

  it('says when the code no longer works', async () => {
    backend(ali, {
      'POST /api/auth/sso/exchange': () => ({ status: 400, body: { error: 'This sign-in link has expired or was already used. Sign in again.' } }),
    })
    renderApp('/login/sso?code=old')
    expect(await screen.findByRole('alert')).toHaveTextContent('expired or was already used')
    expect(screen.getByRole('link', { name: 'Back to the login page' })).toBeInTheDocument()
    expect(tokenStore.get()).toBeNull()
  })
})
