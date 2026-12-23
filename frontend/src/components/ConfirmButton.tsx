import { useEffect, useId, useLayoutEffect, useRef, useState, type ReactNode } from 'react'
import { keepPlace } from '../lib/keepPlace'
import { named } from '../lib/named'
import { t } from '../i18n'

/**
 * A button that asks "Are you sure?" inline before running the action. The keyboard focus goes to the question when it
 * opens (not to its button, so pressing Enter twice confirms nothing) and back to the button when it closes.
 */
export function ConfirmButton({ label, about, question, confirmLabel = t('common.yes'), onConfirm, disabled, danger, busy, solid, onAskingChange }: {
  label: string
  /** What it acts on, for screen readers, where the same button repeats in a list. */
  about?: string
  question: ReactNode
  confirmLabel?: string
  onConfirm: () => void
  disabled?: boolean
  danger?: boolean
  busy?: boolean
  /** A solid button instead of a link, for a step that matters (it cannot be taken back by its user). */
  solid?: boolean
  /** Told when the question opens and closes, so the surroundings can make room for it. */
  onAskingChange?: (asking: boolean) => void
}) {
  const [asking, setAskingState] = useState(false)
  const questionId = useId()
  const button = useRef<HTMLButtonElement>(null)
  const group = useRef<HTMLSpanElement>(null)
  const wasAsking = useRef(false)
  const setAsking = (v: boolean) => { setAskingState(v); onAskingChange?.(v) }

  useEffect(() => {
    if (asking) group.current?.focus()
    else if (wasAsking.current) button.current?.focus()
    wasAsking.current = asking
  }, [asking])
  // The action may take this button away (a deleted row, a section just joined).
  useLayoutEffect(() => {
    const here = () => group.current ?? button.current
    return () => keepPlace(here())
  }, [])

  if (!asking) {
    // While busy it only looks disabled: a disabled button would lose the focus it just got back.
    return (
      <button ref={button} type="button" className={solid ? 'small-btn' : danger ? 'link danger' : 'link'} disabled={disabled}
              aria-disabled={busy || undefined} aria-label={about && named(label, about)}
              onClick={() => { if (!busy) setAsking(true) }}>
        {label}
      </button>
    )
  }
  return (
    <span ref={group} className="confirm" role="group" tabIndex={-1} aria-labelledby={questionId}
          onKeyDown={(e) => {
            if (e.key === 'Escape') {
              e.stopPropagation()
              setAsking(false)
            }
          }}>
      <span id={questionId} className="small">{question}</span>
      <button type="button" className={danger ? 'small-btn danger-btn' : 'small-btn'}
              onClick={() => { setAsking(false); onConfirm() }}>{confirmLabel}</button>
      <button type="button" className="link" onClick={() => setAsking(false)}>{t('common.cancel')}</button>
    </span>
  )
}
