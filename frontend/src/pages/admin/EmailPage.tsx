import { useSearchParams } from 'react-router'
import { useEmailCounts, useOutbox } from '../../api/emailApi'
import { Pager } from '../../components/Pager'
import { QueryState } from '../../components/QueryState'
import { dateTime, label } from '../../lib/format'
import { usePage, withoutPage } from '../../lib/usePage'
import { t } from '../../i18n'
import { Rich } from '../../i18n/rich'

const STATUSES = [
  { value: '', label: 'common.all' },
  { value: 'WAITING', label: 'email.waiting' },
  { value: 'FAILED', label: 'email.failed' },
  { value: 'SENT', label: 'email.sent' },
] as const

/** The email outbox: what is waiting, was sent, or was given up. Never the emails' text. */
export function EmailPage() {
  const [params, setParams] = useSearchParams()
  const [page, setPage] = usePage()
  const status = params.get('status') ?? ''
  const counts = useEmailCounts()
  const outbox = useOutbox(status, page)

  const setStatus = (value: string) => {
    const next = withoutPage(params)
    if (value) next.set('status', value)
    else next.delete('status')
    setParams(next)
  }

  return (
    <section>
      <h1>{t('menu.email')}</h1>
      {counts.data && (
        <div className="card">
          {counts.data.emailEnabled ? (
            <p>
              <Rich k="email.on" values={{ waiting: <strong>{counts.data.waiting}</strong>, failed: <strong>{counts.data.failed}</strong>,
                                          sent: <strong>{counts.data.sentLastDay}</strong> }} />
            </p>
          ) : (
            <p>
              <strong>{t('email.off')}</strong> {t('email.offWhy')}
            </p>
          )}
          <p className="muted small">
            {t('email.retries')}
          </p>
        </div>
      )}
      <div className="filters">
        <label>
          {t('col.status')}
          <select value={status} onChange={(e) => setStatus(e.target.value)}>
            {STATUSES.map((s) => <option key={s.value} value={s.value}>{t(s.label)}</option>)}
          </select>
        </label>
      </div>
      <QueryState query={outbox} empty={(d) => d.total === 0} emptyText={t('email.none')}>
        {({ items, total, size }) => (
          <>
            <table aria-label={t('menu.email')}>
              <thead><tr><th>{t('email.queued')}</th><th>{t('email.to')}</th><th>{t('email.kind')}</th><th>{t('email.subject')}</th><th>{t('col.status')}</th><th>{t('email.tries')}</th><th>{t('email.lastProblem')}</th></tr></thead>
              <tbody>
                {items.map((e) => (
                  <tr key={e.id}>
                    <td>{dateTime(e.createdAt)}</td>
                    <td>{e.toAddress}</td>
                    <td>{label(e.kind)}</td>
                    <td>{e.subject}</td>
                    <td>
                      {e.status === 'SENT' ? t('email.sentAt', { when: dateTime(e.sentAt) })
                        : e.status === 'FAILED' ? <strong>{t('email.gaveUp', { when: dateTime(e.failedAt) })}</strong>
                        : e.attempts > 0 ? t('email.nextTry', { when: dateTime(e.sendAfter) }) : t('email.waiting')}
                    </td>
                    <td>{e.attempts}</td>
                    <td className="small">{e.lastError ?? '–'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
            <Pager page={page} size={size} total={total} shown={items.length} onPage={setPage} />
          </>
        )}
      </QueryState>
    </section>
  )
}
