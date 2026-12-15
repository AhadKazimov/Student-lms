import { useState, type ReactNode } from 'react'
import { t } from '../i18n'

/** A button that asks "Are you sure?" inline before running the action. */
export function ConfirmButton({ label, question, confirmLabel = t('common.yes'), onConfirm, disabled, danger, busy }: {
  label: ReactNode
  question: ReactNode
  confirmLabel?: string
  onConfirm: () => void
  disabled?: boolean
  danger?: boolean
  busy?: boolean
}) {
  const [asking, setAsking] = useState(false)
  if (!asking) {
    return (
      <button type="button" className={danger ? 'link danger' : 'link'} disabled={disabled || busy}
              onClick={() => setAsking(true)}>
        {label}
      </button>
    )
  }
  return (
    <span className="confirm" role="group">
      <span className="small">{question}</span>
      <button type="button" className={danger ? 'small-btn danger-btn' : 'small-btn'}
              onClick={() => { setAsking(false); onConfirm() }}>{confirmLabel}</button>
      <button type="button" className="link" onClick={() => setAsking(false)}>{t('common.cancel')}</button>
    </span>
  )
}
