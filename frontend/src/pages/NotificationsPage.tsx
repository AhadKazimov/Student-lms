import { Link } from 'react-router'
import { useMarkRead, useNotifications, useUnreadNotifications } from '../api/notificationsApi'
import { Pager } from '../components/Pager'
import { QueryState } from '../components/QueryState'
import { t } from '../i18n'
import { dateTime } from '../lib/format'
import { usePage } from '../lib/usePage'

/** What happened in the user's courses, newest first. Opening one marks it read. */
export function NotificationsPage() {
  const [page, setPage] = usePage()
  const list = useNotifications(page)
  const unread = useUnreadNotifications().data?.count ?? 0
  const mark = useMarkRead()
  const newest = list.data?.items[0]
  return (
    <section>
      <div className="row-between">
        <h1>{t('notif.title')}</h1>
        {/* On the first page only: it marks everything up to the newest one shown. */}
        {unread > 0 && page === 0 && newest && (
          <button type="button" className="secondary" disabled={mark.isPending} onClick={() => mark.mutate({ upTo: newest.id })}>
            {t('notif.markAll')}
          </button>
        )}
      </div>
      {mark.isError && <p className="error" role="alert">{mark.error.message}</p>}
      <QueryState query={list} empty={(d) => d.total === 0} emptyText={t('notif.none')}>
        {({ items, total, size }) => (
          <>
            <ul className="list plain" aria-label={t('notif.title')}>
              {items.map((n) => (
                <li key={n.id} className={n.read ? 'card notif' : 'card notif unread'}>
                  <div className="row-between">
                    <Link to={n.path} onClick={() => { if (!n.read) mark.mutate({ id: n.id }) }}>{n.title}</Link>
                    {!n.read && <span className="badge">{t('notif.new')}</span>}
                  </div>
                  <p>{n.text}</p>
                  <time className="muted small" dateTime={n.createdAt}>{dateTime(n.createdAt)}</time>
                </li>
              ))}
            </ul>
            <Pager page={page} size={size} total={total} shown={items.length} onPage={setPage} />
          </>
        )}
      </QueryState>
    </section>
  )
}
