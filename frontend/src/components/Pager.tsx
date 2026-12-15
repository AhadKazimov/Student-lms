import { locale, t } from '../i18n'

/** "51–100 of 1,240", with Previous / Next when there is more than one page. */
export function Pager({ page, size, total, shown, onPage, labels = [t('pager.previous'), t('pager.next')] }: {
  /** From 0. */
  page: number
  size: number
  total: number
  /** How many items this page shows. */
  shown: number
  onPage: (page: number) => void
  labels?: [string, string]
}) {
  if (total === 0) return null
  const last = Math.max(0, Math.ceil(total / size) - 1)
  const first = page * size + 1
  return (
    <nav className="row-between pager" aria-label={t('pager.pages')}>
      <span className="muted small">
        {shown === 0 ? t('pager.nothing', { total: total.toLocaleString(locale()) })
          : t('pager.range', { first: first.toLocaleString(locale()), last: (first + shown - 1).toLocaleString(locale()), total: total.toLocaleString(locale()) })}
      </span>
      {(page > 0 || total > size) && <div className="row">
        <button type="button" className="link" disabled={page === 0} onClick={() => onPage(page - 1)}>{labels[0]}</button>
        <button type="button" className="link" disabled={page >= last} onClick={() => onPage(page + 1)}>{labels[1]}</button>
      </div>}
    </nav>
  )
}
