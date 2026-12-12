import { useState } from 'react'
import { isStale } from '../api/client'

/**
 * A save's error under its form. When someone else saved the record first (a stale version), it offers Reload:
 * `onReload` takes their version (the page's data is already refreshed) and what was typed stays in the form.
 */
export function FormError({ error, onReload, className = '' }: {
  error: string | Error | null | undefined
  onReload?: () => void
  className?: string
}) {
  const [reloadedFor, setReloadedFor] = useState<unknown>(null)
  if (!error) return null
  const message = typeof error === 'string' ? error : error.message
  if (isStale(error) && onReload) {
    if (reloadedFor === error) {
      return (
        <p className={`notice ${className}`.trim()} role="status">
          Their change is loaded and yours is still in the form. Save again to replace theirs, or Cancel to keep it.
        </p>
      )
    }
    return (
      <p className={`error ${className}`.trim()} role="alert">
        {message}{' '}
        <button type="button" className="link" onClick={() => { onReload(); setReloadedFor(error) }}>Reload</button>
      </p>
    )
  }
  return <p className={`error ${className}`.trim()} role="alert">{message}</p>
}
