import { vi } from 'vitest'

type Handler = (body: unknown, headers: Record<string, string>) => { status: number; body?: unknown }

/** Replaces fetch with a tiny fake backend: "METHOD /path" -> handler. Unknown routes answer 404. */
export function fakeServer(routes: Record<string, Handler>) {
  const calls: { method: string; path: string; headers: Record<string, string>; body: unknown }[] = []
  const fetchMock = vi.fn(async (input: RequestInfo | URL, init: RequestInit = {}) => {
    const method = init.method ?? 'GET'
    const path = String(input)
    const headers = (init.headers ?? {}) as Record<string, string>
    const body = init.body ? JSON.parse(String(init.body)) : undefined
    calls.push({ method, path, headers, body })
    const handler = routes[`${method} ${path}`]
    const res = handler ? handler(body, headers) : { status: 404, body: { error: 'Not found' } }
    return new Response(res.body === undefined ? null : JSON.stringify(res.body), {
      status: res.status,
      headers: { 'Content-Type': 'application/json' },
    })
  })
  vi.stubGlobal('fetch', fetchMock)
  return { calls }
}
