import { useCallback, useState } from 'react'
import { useAuth } from '../auth/useAuth'

/**
 * Unsent text is kept in this browser tab, so leaving a page (or a reload, or a login that ran out) does not lose it.
 * Each person has their own drafts, and logging out deletes them: the next person at a shared computer finds none.
 */
const PREFIX = 'lms.draft.'

function read<T>(key: string): T | null {
  try {
    const raw = sessionStorage.getItem(key)
    return raw === null ? null : JSON.parse(raw) as T
  } catch {
    return null
  }
}

function write(key: string, value: unknown) {
  try {
    if (value === null) sessionStorage.removeItem(key)
    else sessionStorage.setItem(key, JSON.stringify(value))
  } catch {
    // Storage refused or full: the text is still on the page, only not kept.
  }
}

/** Deletes every draft in this tab. */
export function clearDrafts() {
  try {
    Object.keys(sessionStorage).filter((k) => k.startsWith(PREFIX)).forEach((k) => sessionStorage.removeItem(k))
  } catch {
    // Nothing could be stored either.
  }
}

/**
 * The draft called `name`, read once when the component appears (null: none), and a function that keeps a new one
 * (null deletes it). The component holds the text itself; this only remembers it.
 */
export function useDraft<T>(name: string): [T | null, (value: T | null) => void] {
  const { user } = useAuth()
  const key = `${PREFIX}${user?.id ?? 0}.${name}`
  const [found] = useState(() => read<T>(key))
  const keep = useCallback((value: T | null) => write(key, value), [key])
  return [found, keep]
}
