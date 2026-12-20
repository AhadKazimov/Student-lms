import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { tokenStore } from '../api/client'
import { tokenExpiry } from '../lib/token'
import { ok } from '../test/fakeServer'
import { renderApp } from '../test/renderApp'
import { studentBackend } from '../test/student'

/** A token shaped like the server's, running out at the given time. */
const jwt = (expiresAt: number) =>
  `eyJhbGciOiJIUzI1NiJ9.${btoa(JSON.stringify({ sub: 'ali@uni.edu', exp: Math.floor(expiresAt / 1000) }))}.sig`

describe('login running out', () => {
  it('reads when a token runs out, and nothing from one it cannot read', () => {
    expect(tokenExpiry(jwt(1_800_000_000_000))).toBe(1_800_000_000_000)
    expect(tokenExpiry('tok-1')).toBeNull()
    expect(tokenExpiry(null)).toBeNull()
  })

  it('warns five minutes ahead and stays logged in with a new token', async () => {
    const renewed = jwt(Date.now() + 10 * 3600_000)
    const server = studentBackend({ 'POST /api/account/session': () => ok({ token: renewed }) })
    tokenStore.set(jwt(Date.now() + 4 * 60_000 - 1000))
    renderApp('/transcript')
    const user = userEvent.setup()

    expect(await screen.findByText(/You will be logged out in 4 minutes, at \d\d:\d\d/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Stay logged in' }))

    await vi.waitFor(() => expect(screen.queryByText(/You will be logged out/)).not.toBeInTheDocument())
    expect(tokenStore.get()).toBe(renewed)
    expect(server.calls.filter((c) => c.method === 'POST').map((c) => c.path)).toEqual(['/api/account/session'])
    // Still on the same page, logged in.
    expect(screen.getByRole('heading', { name: 'Transcript' })).toBeInTheDocument()
  })

  it('says nothing while there is plenty of time', async () => {
    studentBackend({})
    tokenStore.set(jwt(Date.now() + 3600_000))
    renderApp('/transcript')

    expect(await screen.findByRole('heading', { name: 'Transcript' })).toBeInTheDocument()
    expect(screen.queryByText(/You will be logged out/)).not.toBeInTheDocument()
  })

  it('goes to the login page once it has run out, instead of failing at the next save', async () => {
    studentBackend({})
    tokenStore.set(jwt(Date.now() - 1000))
    renderApp('/transcript')

    expect(await screen.findByText('Your session ended. Please log in again.')).toBeInTheDocument()
    expect(tokenStore.get()).toBeNull()
  })
})
