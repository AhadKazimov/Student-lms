import { useDeferredValue, useId, useState } from 'react'
import { useOptions, type Option, type OptionKind } from '../api/adminApi'
import { t } from '../i18n'

/**
 * Choose one person, course or section by typing part of its name: shows up to 10 matches from the server,
 * so it works however long the list is. Once chosen, shows the choice with a button to change it.
 */
export function SearchPicker({ kind, label, value, selectedLabel, onChange, semesterId, placeholder, required }: {
  /** 'student' finds people too, but gives the student id instead of the user id. */
  kind: OptionKind
  label: string
  /** The chosen id, or null. */
  value: number | null
  /** How to show the chosen one (when it was not picked here, e.g. it came from the address). */
  selectedLabel?: string
  onChange: (option: Option | null) => void
  semesterId?: number | null
  placeholder?: string
  required?: boolean
}) {
  const [text, setText] = useState('')
  const [picked, setPicked] = useState<Option | null>(null)
  const q = useDeferredValue(text.trim())
  const options = useOptions(kind, q, semesterId)
  const inputId = useId()

  if (value != null) {
    const shown = picked?.id === value ? picked.label : selectedLabel ?? `#${value}`
    return (
      <div className="picker">
        <span className="picker-label">{label}</span>
        <span className="picker-chosen">
          <strong>{shown}</strong>{' '}
          <button type="button" className="link" aria-label={t('picker.changeLabel', { label: label.toLowerCase() })}
                  onClick={() => { setText(''); setPicked(null); onChange(null) }}>{t('picker.change')}</button>
        </span>
      </div>
    )
  }

  const list = q ? options.data ?? [] : []
  return (
    <div className="picker">
      <label htmlFor={inputId} className="picker-label">{label}</label>
      <input id={inputId} type="search" value={text} required={required} autoComplete="off"
             placeholder={placeholder ?? t('picker.typeToSearch')} onChange={(e) => setText(e.target.value)} />
      {q && (
        <ul className="picker-results" aria-label={t('picker.matches', { label })}>
          {options.isPending ? <li className="muted small">{t('picker.searching')}</li>
            : options.isError ? <li className="error small" role="alert">{options.error.message}</li>
            : list.length === 0 ? <li className="muted small">{t('picker.noMatches')}</li>
            : list.map((o) => (
              <li key={o.id}>
                <button type="button" className="link" onClick={() => { setPicked(o); onChange(o) }}>
                  {o.label}{o.detail && <span className="muted small"> · {o.detail}</span>}
                </button>
              </li>
            ))}
        </ul>
      )}
    </div>
  )
}
