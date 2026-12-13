import { useState, type FormEvent } from 'react'
import {
  useAddBlockedWord, useBlockedWords, useDismissReports, useRemoveBlockedWord, useRemoveMessage, useReports,
  type ReportRow,
} from '../../api/messageAdminApi'
import { Pager } from '../../components/Pager'
import { QueryState } from '../../components/QueryState'
import { dateTime, label } from '../../lib/format'
import { usePage } from '../../lib/usePage'

/**
 * Messages people reported, to remove (with a reason, kept in the audit log) or dismiss; and the list of words
 * and phrases that messages may not contain. Admins only see a message's text here, once someone reported it.
 */
export function MessageReportsPage() {
  const [page, setPage] = usePage()
  const reports = useReports(page)
  return (
    <section>
      <h1>Message reports</h1>
      <p className="muted">
        People can report a message they received. Removing one replaces its text with &ldquo;Message removed by an
        administrator&rdquo; for both people; your reason goes into the audit log, the text does not.
      </p>
      <QueryState query={reports} empty={(d) => d.total === 0} emptyText="No open reports.">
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
    if (window.confirm('Remove this message for good? Both people will see that an administrator removed it.')) {
      remove.mutate({ messageId: r.messageId, reason: reason.trim() })
    }
  }

  return (
    <article className="card" aria-label={`Report about a message from ${r.senderName}`}>
      <p className="small">
        <strong>{r.senderName}</strong> <span className="muted">({label(r.senderRole)}) · sent {dateTime(r.sentAt)}</span>
      </p>
      {r.messageText != null ? <blockquote className="pre">{r.messageText}</blockquote>
        : <p className="muted"><em>The sender has already deleted this message.</em></p>}
      {r.fileUrl && <p className="small">Attached link: {r.fileUrl}</p>}
      {r.linkedTask && <p className="small">Linked task: {r.linkedTask}</p>}
      <p className="small">
        Reported by <strong>{r.reportedByName}</strong> on {dateTime(r.reportedAt)}
        {r.reason ? <>: &ldquo;{r.reason}&rdquo;</> : ' (no reason given)'}
      </p>
      <form className="row" onSubmit={onRemove}>
        <label className="grow">
          Reason for removing
          <input value={reason} maxLength={300} onChange={(e) => { remove.reset(); setReason(e.target.value) }} />
        </label>
        <button type="submit" disabled={!reason.trim() || remove.isPending}>Remove message</button>
        <button type="button" className="secondary" disabled={dismiss.isPending} onClick={() => dismiss.mutate(r.messageId)}>
          Dismiss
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
      <h2>Blocked words</h2>
      <p className="muted small">
        A message containing one of these is refused, and its sender is asked to rephrase it. Whole words only, so
        &ldquo;ass&rdquo; does not block &ldquo;class&rdquo;. A * at the end also blocks words that start with it
        (&ldquo;idiot*&rdquo; blocks &ldquo;idiots&rdquo;). Letter case, accents, look-alike digits (&ldquo;sh1t&rdquo;),
        stretched letters and spaced-out letters are seen through. Add the words to block in Azerbaijani, Russian or
        any other language here.
      </p>
      <form className="row" onSubmit={onAdd}>
        <label className="grow">
          Word or phrase
          <input value={word} maxLength={100} onChange={(e) => { add.reset(); setWord(e.target.value) }} />
        </label>
        <button type="submit" disabled={!word.trim() || add.isPending}>Add</button>
      </form>
      {add.isError && <p className="error" role="alert">{add.error.message}</p>}
      {remove.isError && <p className="error" role="alert">{remove.error.message}</p>}
      <QueryState query={words} empty={(d) => d.length === 0} emptyText="The list is empty: nothing is blocked.">
        {(list) => (
          <ul className="word-list">
            {list.map((w) => (
              <li key={w.id}>
                {w.word}
                <button type="button" className="link tiny" aria-label={`Remove ${w.word}`} disabled={remove.isPending}
                        onClick={() => remove.mutate(w.id)}>✕</button>
              </li>
            ))}
          </ul>
        )}
      </QueryState>
    </div>
  )
}
