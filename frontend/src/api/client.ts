// The one place the app talks to the backend: adds the token, turns error replies into ApiError,
// and reports an expired or rejected session so the app can return to the login page.

import { language, t } from '../i18n'

const TOKEN_KEY = 'lms.token'

/** The token lives in sessionStorage: it is cleared when the browser tab closes. */
export const tokenStore = {
  get: (): string | null => sessionStorage.getItem(TOKEN_KEY),
  set: (token: string) => sessionStorage.setItem(TOKEN_KEY, token),
  clear: () => sessionStorage.removeItem(TOKEN_KEY),
}

/** Fired when a request that carried a token gets 401 (expired token or deactivated account). */
export const SESSION_EXPIRED_EVENT = 'lms:session-expired'

export class ApiError extends Error {
  readonly status: number
  /** A machine-readable reason when the backend gives one, e.g. STALE_VERSION. */
  readonly code: string | null

  constructor(status: number, message: string, code: string | null = null) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
  }
}

/** Someone else saved the record after this screen read it: reload before saving again. */
export const isStale = (e: unknown): boolean => e instanceof ApiError && e.code === 'STALE_VERSION'

/**
 * A warning, which staff can override by saving again: the change would give enrolled students two classes at once,
 * or a student more credits than the limit or a course they already passed.
 */
export const isWarning = (e: unknown): boolean => e instanceof ApiError && (e.code === 'STUDENT_CLASHES' || e.code === 'ENROLLMENT_LIMIT')

/** The backend answers errors as {"error": "...", "code"?: "..."}; fall back to a generic message otherwise. */
async function errorOf(res: Response): Promise<{ message: string; code: string | null }> {
  try {
    const body = await res.json()
    if (body && typeof body.error === 'string' && body.error.trim() !== '') {
      return { message: body.error, code: typeof body.code === 'string' ? body.code : null }
    }
  } catch {
    // not JSON
  }
  if (res.status >= 500) return { message: t('error.server'), code: null }
  return { message: t('error.failed', { status: res.status }), code: null }
}

export interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'DELETE'
  body?: unknown
  signal?: AbortSignal
}

/** Sends the request with the login; anything but a success becomes an ApiError. */
async function send(path: string, options: RequestOptions): Promise<Response> {
  const token = tokenStore.get()
  // The server answers its messages in the chosen language.
  const headers: Record<string, string> = { Accept: 'application/json', 'Accept-Language': language() }
  // A file upload (FormData) sets its own multipart Content-Type; everything else is sent as JSON.
  const form = options.body instanceof FormData
  if (options.body !== undefined && !form) headers['Content-Type'] = 'application/json'
  if (token) headers.Authorization = `Bearer ${token}`

  let res: Response
  try {
    res = await fetch(path, {
      method: options.method ?? 'GET',
      headers,
      body: options.body === undefined ? undefined : form ? (options.body as FormData) : JSON.stringify(options.body),
      signal: options.signal,
    })
  } catch (e) {
    if (e instanceof DOMException && e.name === 'AbortError') throw e
    throw new ApiError(0, t('error.unreachable'))
  }

  if (!res.ok) {
    if (res.status === 401 && token) {
      tokenStore.clear()
      window.dispatchEvent(new Event(SESSION_EXPIRED_EVENT))
    }
    const { message, code } = await errorOf(res)
    throw new ApiError(res.status, message, code)
  }
  return res
}

/** The fields and files as a form; empty fields are left out, and a list is sent as one field per value. */
export function formOf(fields: Record<string, string | number | number[] | null | undefined>, files: File[]): FormData {
  const form = new FormData()
  for (const [name, value] of Object.entries(fields)) {
    for (const v of Array.isArray(value) ? value : [value]) {
      if (v !== null && v !== undefined && v !== '') form.append(name, String(v))
    }
  }
  files.forEach((f) => form.append('files', f))
  return form
}

/** A file's content, for saving on the computer. */
export const fetchFile = async (path: string): Promise<Blob> => (await send(path, {})).blob()

export async function api<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const res = await send(path, options)
  if (res.status === 204) return undefined as T
  const text = await res.text()
  if (!text) return undefined as T
  // Some endpoints answer with plain text ("Course created with ID: 5"). Asked for JSON, the server may still label
  // that text as JSON, so text that does not parse is taken as it is: the request itself succeeded.
  const isJson = (res.headers.get('Content-Type') ?? '').includes('json')
  if (!isJson) return text as T
  try {
    return JSON.parse(text) as T
  } catch {
    return text as T
  }
}
