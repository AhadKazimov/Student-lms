import type { UseInfiniteQueryResult, UseQueryResult } from '@tanstack/react-query'
import type { ReactNode } from 'react'
import { t } from '../i18n'

/**
 * Shows loading and error states for a query, then renders children with the data.
 * `empty` decides whether the data counts as empty, and `emptyText` is shown then.
 */
export function QueryState<T>({ query, children, empty, emptyText }: {
  /** A plain query, or one that loads a page at a time. */
  query: UseQueryResult<T> | UseInfiniteQueryResult<T>
  children: (data: T) => ReactNode
  empty?: (data: T) => boolean
  emptyText?: string
}) {
  if (query.isPending) return <p className="muted" role="status">{t('common.loading')}</p>
  if (query.isError) {
    return (
      <div className="error-box" role="alert">
        <span>{query.error.message}</span>
        <button type="button" className="link" onClick={() => void query.refetch()}>{t('common.tryAgain')}</button>
      </div>
    )
  }
  if (empty?.(query.data)) return <p className="muted">{emptyText ?? t('common.nothingYet')}</p>
  return <>{children(query.data)}</>
}
