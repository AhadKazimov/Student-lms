import { useState, type FormEvent } from 'react'
import {
  useAddBlockedWord, useBlockedWords, useDismissReports, useRemoveBlockedWord, useRemoveMessage, useReports,
  type ReportRow,
} from '../../api/messageAdminApi'
import { Pager } from '../../components/Pager'
import { QueryState } from '../../components/QueryState'
import { dateTime, label } from '../../lib/format'
import { usePage } from '../../lib/usePage'
import { named } from '../../lib/named'
import { t } from '../../i18n'
import { Rich } from '../../i18n/rich'

/**
 * Messages people reported, to remove (with a reason, kept in the audit log) or dismiss; and the list of words
 * and phrases that messages may not contain. Admins only see a message's text here, once someone reported it.
 */
export function MessageReportsPage() {
  const [page, setPage] = usePage()
  const reports = useReports(page)
  return (
    <section>
      <h1>{t('menu.messageReports')}</h1>
      <p className="muted">{t('reports.intro')}</p>
      <QueryState query={reports} empty={(d) => d.total === 0} emptyText={t('reports.none')}>
        {({ items, total, size }) => (
          <>
            <div className="stack">{items.map((r) => <Report key={r.reportId} r={r} />)}</div>
            <Pager page={page} size={size} total={total} shown={items.length} onPage={setPage} />
          </>
        )}
      </QueryState>
      <BlockedWords />
    </section>
  )
}

function Report({ r }: { r: ReportRow }) {
  const [reason, setReason] = useState('')
  const remove = useRemoveMessage()
  const dismiss = useDismissReports()
  const error = remove.error ?? dismiss.error

  function onRemove(e: FormEvent) {
    e.preventDefault()
    if (window.confirm(t('reports.confirmRemove'))) {
      remove.mutate({ messageId: r.messageId, reason: reason.trim() })
    }
  }

  return (
    <article className="card" aria-label={t('reports.about', { name: r.senderName })}>
      <p className="small">
        <strong>{r.senderName}</strong> <span className="muted">({label(r.senderRole)}) · {t('reports.sent', { when: dateTime(r.sentAt) })}</span>
      </p>
      {r.messageText != null && <blockquote className="pre">{r.messageText}</blockquote>}
      {r.senderDeleted && <p className="muted"><em>{t('reports.senderDeleted')}</em></p>}
      {r.fileUrl && <p className="small">{t('msg.attachedLink')}: {r.fileUrl}</p>}
      {r.linkedTask && <p className="small">{t('msg.linkedTask', { title: r.linkedTask })}</p>}
      <p className="small">
        <Rich k="reports.reportedBy" values={{ name: <strong>{r.reportedByName}</strong>, when: dateTime(r.reportedAt) }} />
        {r.reason ? <>: &ldquo;{r.reason}&rdquo;</> : ` ${t('reports.noReason')}`}
      </p>
      <form className="row" onSubmit={onRemove}>
        <label className="grow">
          {t('reports.reason')}
          <input value={reason} maxLength={300} onChange={(e) => { remove.reset(); setReason(e.target.value) }} />
        </label>
        <button type="submit" disabled={!reason.trim() || remove.isPending} aria-label={named(t('reports.remove'), r.senderName)}>{t('reports.remove')}</button>
        <button type="button" className="secondary" disabled={dismiss.isPending} aria-label={named(t('reports.dismiss'), r.senderName)}
                onClick={() => dismiss.mutate(r.messageId)}>
          {t('reports.dismiss')}
        </button>
      </form>
      {error && <p className="error" role="alert">{error.message}</p>}
    </article>
  )
}

function BlockedWords() {
  const words = useBlockedWords()
  const add = useAddBlockedWord()
  const remove = useRemoveBlockedWord()
  const [word, setWord] = useState('')

  function onAdd(e: FormEvent) {
    e.preventDefault()
    add.mutate(word, { onSuccess: () => setWord('') })
  }

  return (
    <div className="card">
      <h2>{t('words.title')}</h2>
      <p className="muted small">{t('words.intro')}</p>
      <form className="row" onSubmit={onAdd}>
        <label className="grow">
          {t('words.word')}
          <input value={word} maxLength={100} onChange={(e) => { add.reset(); setWord(e.target.value) }} />
        </label>
        <button type="submit" disabled={!word.trim() || add.isPending}>{t('common.add')}</button>
      </form>
      {add.isError && <p className="error" role="alert">{add.error.message}</p>}
      {remove.isError && <p className="error" role="alert">{remove.error.message}</p>}
      <QueryState query={words} empty={(d) => d.length === 0} emptyText={t('words.empty')}>
        {(list) => (
          <ul className="word-list">
            {list.map((w) => (
              <li key={w.id}>
                {w.word}
                <button type="button" className="link tiny" aria-label={t('common.removeName', { name: w.word })} disabled={remove.isPending}
                        onClick={() => remove.mutate(w.id)}>✕</button>
              </li>
            ))}
          </ul>
        )}
      </QueryState>
    </div>
  )
}
