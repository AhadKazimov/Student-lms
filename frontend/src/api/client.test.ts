import { afterEach, describe, expect, it, vi } from 'vitest'
import { fakeServer, text } from '../test/fakeServer'
import { api, ApiError, SESSION_EXPIRED_EVENT, tokenStore } from './client'

afterEach(() => vi.unstubAllGlobals())

describe('api client', () => {
  it('sends the stored token and JSON body', async () => {
    const server = fakeServer({ 'POST /api/x': () => ({ status: 200, body: { ok: true } }) })
    tokenStore.set('abc')

    const res = await api<{ ok: boolean }>('/api/x', { method: 'POST', body: { a: 1 } })

    expect(res).toEqual({ ok: true })
    expect(server.calls[0].headers.Authorization).toBe('Bearer abc')
    expect(server.calls[0].headers['Content-Type']).toBe('application/json')
    expect(server.calls[0].body).toEqual({ a: 1 })
  })

  it('returns a plain-text reply as text', async () => {
    fakeServer({ 'POST /api/admin/courses': () => text('Course created with ID: 5') })

    expect(await api<string>('/api/admin/courses', { method: 'POST', body: {} })).toBe('Course created with ID: 5')
  })

  it('sends no Authorization header without a token', async () => {
    const server = fakeServer({ 'GET /api/x': () => ({ status: 200, body: [] }) })

    await api('/api/x')

    expect(server.calls[0].headers.Authorization).toBeUndefined()
  })

  it("uses the backend's error message", async () => {
    fakeServer({ 'GET /api/x': () => ({ status: 409, body: { error: 'Section is full' } }) })

    const err = (await api('/api/x').catch((e: unknown) => e)) as ApiError

    expect(err).toBeInstanceOf(ApiError)
    expect(err.status).toBe(409)
    expect(err.message).toBe('Section is full')
  })

  it('gives a generic message for a server error without a body', async () => {
    fakeServer({ 'GET /api/x': () => ({ status: 500 }) })

    await expect(api('/api/x')).rejects.toThrow('The server had a problem. Please try again.')
  })

  it('reports an unreachable server', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')))

    await expect(api('/api/x')).rejects.toThrow('Cannot reach the server. Is the backend running?')
  })

  it('on 401 with a token: clears it and announces the expired session', async () => {
    fakeServer({ 'GET /api/x': () => ({ status: 401, body: { error: 'Authentication required' } }) })
    tokenStore.set('old')
    const listener = vi.fn()
    window.addEventListener(SESSION_EXPIRED_EVENT, listener)

    await expect(api('/api/x')).rejects.toThrow('Authentication required')

    expect(tokenStore.get()).toBeNull()
    expect(listener).toHaveBeenCalledOnce()
    window.removeEventListener(SESSION_EXPIRED_EVENT, listener)
  })

  it('on 401 without a token (e.g. login): no session event', async () => {
    fakeServer({ 'GET /api/x': () => ({ status: 401 }) })
    const listener = vi.fn()
    window.addEventListener(SESSION_EXPIRED_EVENT, listener)

    await expect(api('/api/x')).rejects.toBeInstanceOf(ApiError)

    expect(listener).not.toHaveBeenCalled()
    window.removeEventListener(SESSION_EXPIRED_EVENT, listener)
  })
})
