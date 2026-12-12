import { useSearchParams } from 'react-router'
import { useEmailCounts, useOutbox } from '../../api/emailApi'
import { Pager } from '../../components/Pager'
import { QueryState } from '../../components/QueryState'
import { dateTime, label } from '../../lib/format'
import { usePage, withoutPage } from '../../lib/usePage'

const STATUSES = [
  { value: '', label: 'All' },
  { value: 'WAITING', label: 'Waiting' },
  { value: 'FAILED', label: 'Failed' },
  { value: 'SENT', label: 'Sent' },
]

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
      <h1>Email</h1>
      {counts.data && (
        <div className="card">
          {counts.data.emailEnabled ? (
            <p>
              Email is on. Waiting: <strong>{counts.data.waiting}</strong> · Failed: <strong>{counts.data.failed}</strong>
              {' '}· Sent in the last day: <strong>{counts.data.sentLastDay}</strong>
            </p>
          ) : (
            <p>
              <strong>Email is off.</strong> No mail server is set up, so nothing is queued or sent. The README
              (&ldquo;Email notifications&rdquo;) says how to turn it on.
            </p>
          )}
          <p className="muted small">
            A failed email is tried again after 1, 5 and 30 minutes, then every hour, and given up a day after it
            was queued. Login-code emails are not kept readable once sent or given up.
          </p>
        </div>
      )}
      <div className="filters">
        <label>
          Status
          <select value={status} onChange={(e) => setStatus(e.target.value)}>
            {STATUSES.map((s) => <option key={s.value} value={s.value}>{s.label}</option>)}
          </select>
        </label>
      </div>
      <QueryState query={outbox} empty={(d) => d.total === 0} emptyText="No emails.">
        {({ items, total, size }) => (
          <>
            <table>
              <thead><tr><th>Queued</th><th>To</th><th>Kind</th><th>Subject</th><th>Status</th><th>Tries</th><th>Last problem</th></tr></thead>
              <tbody>
                {items.map((e) => (
                  <tr key={e.id}>
                    <td>{dateTime(e.createdAt)}</td>
                    <td>{e.toAddress}</td>
                    <td>{label(e.kind)}</td>
                    <td>{e.subject}</td>
                    <td>
                      {e.status === 'SENT' ? `Sent ${dateTime(e.sentAt)}`
                        : e.status === 'FAILED' ? <strong>Gave up {dateTime(e.failedAt)}</strong>
                        : e.attempts > 0 ? `Next try ${dateTime(e.sendAfter)}` : 'Waiting'}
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
