import type { ReactNode } from 'react'
import { moveByArrow } from '../lib/arrowKeys'

/** Buttons of which one is chosen. Works like radio buttons: Tab goes to the chosen one, the arrow keys choose another. */
export function RadioButtons<T extends string | number>({ label, className, options, value, onChange }: {
  label: string
  className: string
  options: { value: T; text: ReactNode; label?: string; className: string }[]
  value: T | null
  onChange: (value: T) => void
}) {
  const chosen = options.findIndex((o) => o.value === value)
  return (
    <div className={className} role="radiogroup" aria-label={label}
         onKeyDown={(e) => {
           const next = moveByArrow(e)
           if (next !== null) onChange(options[next].value)
         }}>
      {options.map((o, i) => (
        <button key={o.value} type="button" role="radio" aria-checked={i === chosen} aria-label={o.label}
                tabIndex={i === Math.max(chosen, 0) ? 0 : -1} className={o.className} onClick={() => onChange(o.value)}>
          {o.text}
        </button>
      ))}
    </div>
  )
}
