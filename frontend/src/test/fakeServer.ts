import { vi } from 'vitest'

export type Reply = { status: number; body?: unknown; text?: boolean }
type Handler = (body: unknown, headers: Record<string, string>) => Reply

/**
 * Replaces fetch with a tiny fake backend: "METHOD /path" -> handler (the path may include a query string).
 * Unknown routes answer 404. Handlers can change shared state to act like a real server.
 */
export function fakeServer(routes: Record<string, Handler>) {
  const calls: { method: string; path: string; headers: Record<string, string>; body: unknown }[] = []
  const fetchMock = vi.fn(async (input: RequestInfo | URL, init: RequestInit = {}) => {
    const method = init.method ?? 'GET'
    const path = String(input)
    const headers = (init.headers ?? {}) as Record<string, string>
    // An upload stays FormData (handlers can read the file); everything else is JSON.
    const body = init.body instanceof FormData ? init.body : init.body ? JSON.parse(String(init.body)) : undefined
    calls.push({ method, path, headers, body })
    const handler = routes[`${method} ${path}`]
    const res = handler ? handler(body, headers) : { status: 404, body: { error: `No fake route for ${method} ${path}` } }
    if (res.text) {
      // As the real server does: asked for JSON, it labels a plain-text reply as JSON.
      return new Response(String(res.body), { status: res.status, headers: { 'Content-Type': 'application/json;charset=UTF-8' } })
    }
    return new Response(res.body === undefined ? null : JSON.stringify(res.body), {
      status: res.status,
      headers: { 'Content-Type': 'application/json' },
    })
  })
  vi.stubGlobal('fetch', fetchMock)
  return { calls }
}

export const ok = (body: unknown): Reply => ({ status: 200, body })
export const fail = (status: number, error: string): Reply => ({ status, body: { error } })
/** Someone else saved the record after it was read. */
export const stale = (): Reply => ({
  status: 409, body: { error: 'Someone else changed this since you opened it. Reload to see their change.', code: 'STALE_VERSION' },
})
/** A plain-text reply, like the admin create endpoints and attendance marking send. */
export const text = (body: string): Reply => ({ status: 200, body, text: true })

/** A paged reply ({ items, page, size, total }), as the list endpoints send. */
export const paged = (items: unknown[], page = 0, size = 50, total = items.length): Reply =>
  ({ status: 200, body: { items, page, size, total } })
