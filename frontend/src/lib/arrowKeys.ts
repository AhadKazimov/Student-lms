import type { KeyboardEvent } from 'react'

/**
 * Arrow keys in a row of choices (radio buttons, tabs): moves the focus to the next or previous one, around the ends,
 * and returns its position, or null for any other key. Tab then passes the whole row in one step.
 */
export function moveByArrow(e: KeyboardEvent<HTMLElement>): number | null {
  const step = e.key === 'ArrowRight' || e.key === 'ArrowDown' ? 1 : e.key === 'ArrowLeft' || e.key === 'ArrowUp' ? -1 : 0
  if (step === 0 || e.ctrlKey || e.altKey || e.metaKey) return null
  const all = [...e.currentTarget.querySelectorAll<HTMLElement>('button')]
  const at = all.indexOf(document.activeElement as HTMLElement)
  if (at < 0) return null
  e.preventDefault()
  const next = (at + step + all.length) % all.length
  all[next].focus()
  return next
}
