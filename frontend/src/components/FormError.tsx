import { useState } from 'react'
import { isStale, isWarning } from '../api/client'
import { t } from '../i18n'

/**
 * A save's error under its form. When someone else saved the record first (a stale version), it offers Reload:
 * `onReload` takes their version (the page's data is already refreshed) and what was typed stays in the form.
 * A warning (see isWarning) offers to go ahead anyway when there is an `onAnyway`.
 */
export function FormError({ error, onReload, onAnyway, anywayLabel, className = '' }: {
  error: string | Error | null | undefined
  onReload?: () => void
  onAnyway?: () => void
  anywayLabel?: string
  className?: string
}) {
  const [reloadedFor, setReloadedFor] = useState<unknown>(null)
  if (!error) return null
  const message = typeof error === 'string' ? error : error.message
  if (isStale(error) && onReload) {
    if (reloadedFor === error) {
      return (
        <p className={`notice ${className}`.trim()} role="status">
          {t('form.staleLoaded')}
        </p>
      )
    }
    return (
      <p className={`error ${className}`.trim()} role="alert">
        {message}{' '}
        <button type="button" className="link" onClick={() => { onReload(); setReloadedFor(error) }}>{t('form.reload')}</button>
      </p>
    )
  }
  if (isWarning(error) && onAnyway) {
    return (
      <p className={`notice ${className}`.trim()} role="alert">
        {message}.{' '}
        <button type="button" className="link" onClick={onAnyway}>{anywayLabel ?? t('form.saveAnyway')}</button>
      </p>
    )
  }
  return <p className={`error ${className}`.trim()} role="alert">{message}</p>
}
