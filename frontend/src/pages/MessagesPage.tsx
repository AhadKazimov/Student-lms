import { MessageSquare } from 'lucide-react'
import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import {
  deleteMessage, editMessage, fetchConversations, fetchLinkableTasks, fetchMessages, reportMessage, searchUsers, sendMessage,
  startConversation,
} from '../api/endpoints'
import { keys } from '../api/queries'
import type { Message, TaskLink } from '../api/types'
import { QueryState } from '../components/QueryState'
import { useAuth } from '../auth/useAuth'
import { useDraft } from '../lib/useDraft'
import { dateTime, label, parseLocal } from '../lib/format'
import { named } from '../lib/named'
import { t } from '../i18n'

/** How often open screens check for new messages (no live connection; see the frontend plan). */
const POLL_MS = 5000

/** The server's stand-ins for a last message without text, in the user's language. */
function preview(last: string) {
  if (last === 'Message deleted') return t('msg.deleted')
  if (last === 'Message removed by an administrator') return t('msg.removedByAdmin')
  if (last === '[file]') return t('msg.attachedLink')
  return last.startsWith('[task] ') ? t('msg.linkedTask', { title: last.slice(7) }) : last
}

export function MessagesPage() {
  const id = Number(useParams().conversationId)
  const open = Number.isInteger(id) ? id : null
  // A page at a time, most recent activity first; "Show more" loads the next page.
  const conversations = useInfiniteQuery({
    queryKey: keys.conversations,
    queryFn: ({ pageParam }) => fetchConversations(pageParam),
    initialPageParam: 0,
    getNextPageParam: (last) => ((last.page + 1) * last.size < last.total ? last.page + 1 : undefined),
    refetchInterval: POLL_MS * 3,
  })

  return (
    <section>
      <h1>{t('menu.messages')}</h1>
      <p className="muted small">{t('msg.rules')}</p>
      <div className={`messages${open ? ' has-open' : ''}`}>
        <aside className="card conv-list">
          <NewConversation />
          <QueryState query={conversations} empty={(d) => d.pages[0].total === 0} emptyText={t('msg.noConversations')}>
            {(d) => (
              <>
              <ul>
                {d.pages.flatMap((p) => p.items).map((c) => (
                  <li key={c.conversationId}>
                    <Link to={`/messages/${c.conversationId}`} className={c.conversationId === open ? 'conv active' : 'conv'}>
                      <span className="row-between">
                        <strong>{c.otherUserName}</strong>
                        {c.unreadCount > 0 && <span className="badge" aria-label={t('msg.unread', { n: c.unreadCount })}>{c.unreadCount}</span>}
                      </span>
                      <span className="muted small">{label(c.otherUserRole)}{c.lastMessageAt && <> · {dateTime(c.lastMessageAt)}</>}</span>
                      {c.lastMessage && <span className="small ellipsis">{preview(c.lastMessage)}</span>}
                    </Link>
                  </li>
                ))}
              </ul>
              {conversations.hasNextPage && (
                <button type="button" className="link" disabled={conversations.isFetchingNextPage}
                        onClick={() => void conversations.fetchNextPage()}>
                  {conversations.isFetchingNextPage ? t('common.loading') : t('msg.showMore')}
                </button>
              )}
              </>
            )}
          </QueryState>
        </aside>
        <div className="card thread">
          {open ? <Thread key={open} conversationId={open} /> : <div className="empty"><MessageSquare size={26} aria-hidden="true" /><p>{t('msg.choose')}</p></div>}
        </div>
      </div>
    </section>
  )
}

function NewConversation() {
  const [query, setQuery] = useState('')
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const term = query.trim()
  const results = useQuery({ queryKey: ['user-search', term], queryFn: () => searchUsers(term), enabled: term.length >= 2 })
  const start = useMutation({
    mutationFn: startConversation,
    onSuccess: (c) => {
      setQuery('')
      void queryClient.invalidateQueries({ queryKey: keys.conversations })
      navigate(`/messages/${c.conversationId}`)
    },
  })

  return (
    <div className="new-conv">
      <label>
        {t('msg.newTo')}
        <input type="search" placeholder={t('msg.searchPlaceholder')} value={query} onChange={(e) => setQuery(e.target.value)} />
      </label>
      {term.length >= 2 && (
        <QueryState query={results} empty={(d) => d.length === 0} emptyText={t('msg.nobody')}>
          {(users) => (
            <ul className="list small">
              {users.map((u) => (
                <li key={u.userId}>
                  <button type="button" className="link" onClick={() => start.mutate(u.userId)}>
                    {u.fullName}
                  </button>
                  <span className="muted"> {label(u.role)}</span>
                </li>
              ))}
            </ul>
          )}
        </QueryState>
      )}
      {start.isError && <p className="error" role="alert">{start.error.message}</p>}
    </div>
  )
}

function Thread({ conversationId }: { conversationId: number }) {
  const { user } = useAuth()
  const queryClient = useQueryClient()
  // The newest messages, checked regularly; "Show older" adds earlier ones in front, a batch at a time.
  const messages = useQuery({
    queryKey: keys.messages(conversationId),
    queryFn: () => fetchMessages(conversationId),
    refetchInterval: POLL_MS,
  })
  const [older, setOlder] = useState<Message[]>([])
  const [olderHasMore, setOlderHasMore] = useState(true)
  const loadOlder = useMutation({
    mutationFn: (before: number) => fetchMessages(conversationId, before),
    onSuccess: (slice) => { setOlder((prev) => [...slice.items, ...prev]); setOlderHasMore(slice.hasOlder) },
  })
  const [draft, keepDraft] = useDraft<string>(`message.${conversationId}`)
  const [text, setText] = useState(draft ?? '')
  const [task, setTask] = useState<TaskLink | null>(null)
  const refresh = () => {
    void queryClient.invalidateQueries({ queryKey: keys.messages(conversationId) })
    void queryClient.invalidateQueries({ queryKey: keys.conversations })
  }
  const send = useMutation({
    mutationFn: () => sendMessage(conversationId, text.trim(), task?.assessmentId),
    onSuccess: () => {
      setText('')
      keepDraft(null)
      setTask(null)
      refresh()
    },
  })
  // A changed message replaces its old copy, also among the older ones already loaded.
  const changed = (m: Message) => {
    setOlder((prev) => prev.map((x) => (x.messageId === m.messageId ? m : x)))
    refresh()
  }
  const canSend = (text.trim() !== '' || task !== null) && !send.isPending
  const end = useRef<HTMLDivElement>(null)
  // Scroll down when a new message arrives, not when older ones are added above.
  const newest = messages.data?.items.at(-1)?.messageId
  useEffect(() => { end.current?.scrollIntoView?.({ block: 'end' }) }, [newest])
  // Opening a thread, or a new message while it is open, marks its messages read: refresh the unread counts.
  useEffect(() => {
    if (messages.isSuccess) void queryClient.invalidateQueries({ queryKey: keys.conversations })
  }, [messages.isSuccess, newest, conversationId, queryClient])

  function onSubmit(e: FormEvent) {
    e.preventDefault()
    if (canSend) send.mutate()
  }

  return (
    <>
      <p className="back-link"><Link to="/messages">← {t('msg.allConversations')}</Link></p>
      <div className="bubbles" aria-live="polite">
        <QueryState query={messages} empty={(d) => d.items.length === 0} emptyText={t('msg.noMessages')}>
          {(slice) => {
            const known = new Set(older.map((m) => m.messageId))
            const list = [...older, ...slice.items.filter((m) => !known.has(m.messageId))]
            const hasOlder = older.length > 0 ? olderHasMore : slice.hasOlder
            return (
              <>
              {hasOlder && (
                <p className="center">
                  <button type="button" className="link" disabled={loadOlder.isPending}
                          onClick={() => loadOlder.mutate(list[0].messageId)}>
                    {loadOlder.isPending ? t('common.loading') : t('msg.showOlder')}
                  </button>
                </p>
              )}
              {loadOlder.isError && <p className="error" role="alert">{loadOlder.error.message}</p>}
              {list.map((m) => <Bubble key={m.messageId} m={m} mine={m.senderId === user?.id} onChanged={changed} />)}
              </>
            )
          }}
        </QueryState>
        <div ref={end} />
      </div>
      {task && (
        <p className="task-chip small">
          Linked task: <strong>{task.title}</strong> · {task.courseCode}-{task.sectionCode}
          <button type="button" className="link" aria-label={t('msg.removeTask')} onClick={() => setTask(null)}>✕</button>
        </p>
      )}
      <form className="composer" onSubmit={onSubmit}>
        <TaskPicker conversationId={conversationId} onPick={setTask} />
        <textarea rows={2} aria-label={t('msg.message')} placeholder={t('msg.write')} value={text}
                  onChange={(e) => { send.reset(); setText(e.target.value); keepDraft(e.target.value || null) }}
                  onKeyDown={(e) => {
                    if (e.key === 'Enter' && !e.shiftKey) { e.preventDefault(); if (canSend) send.mutate() }
                  }} />
        <button type="submit" disabled={!canSend}>{t('msg.send')}</button>
      </form>
      {send.isError && <p className="error" role="alert">{send.error.message}</p>}
    </>
  )
}

/** One message: its text or what happened to it, a linked task, and what you can do with it. */
function Bubble({ m, mine, onChanged }: { m: Message; mine: boolean; onChanged: (m: Message) => void }) {
  const [editing, setEditing] = useState(false)
  const [draft, setDraft] = useState(m.messageText ?? '')
  const now = useMinute()
  const canChange = mine && m.editableUntil != null && parseLocal(m.editableUntil) > now
  const edit = useMutation({
    mutationFn: () => editMessage(m.messageId, draft.trim()),
    onSuccess: (saved) => { setEditing(false); onChanged(saved) },
  })
  const remove = useMutation({ mutationFn: () => deleteMessage(m.messageId), onSuccess: onChanged })
  const report = useMutation({ mutationFn: (reason: string) => reportMessage(m.messageId, reason), onSuccess: onChanged })
  const error = edit.error ?? remove.error ?? report.error

  function onReport() {
    const reason = window.prompt(t('msg.reportPrompt'))
    if (reason !== null) report.mutate(reason)
  }

  return (
    <div className={mine ? 'bubble mine' : 'bubble'}>
      {!mine && <span className="small"><strong>{m.senderName}</strong></span>}
      {m.deleted ? (
        <span className="muted small"><em>{m.removedByAdmin ? t('msg.removedByAdmin') : t('msg.deleted')}</em></span>
      ) : editing ? (
        <form className="stack" onSubmit={(e) => { e.preventDefault(); edit.mutate() }}>
          <textarea rows={2} aria-label={t('msg.editMessage')} value={draft} onChange={(e) => { edit.reset(); setDraft(e.target.value) }} />
          <span>
            <button type="submit" disabled={edit.isPending || (!draft.trim() && !m.task)}>{t('common.save')}</button>
            <button type="button" className="link" onClick={() => { setEditing(false); setDraft(m.messageText ?? '') }}>{t('common.cancel')}</button>
          </span>
        </form>
      ) : (
        <>
          {m.messageText && <span className="pre">{m.messageText}</span>}
          {m.fileUrl && <a href={m.fileUrl} target="_blank" rel="noreferrer">{t('msg.attachedLink')}</a>}
          {m.task && <TaskCard t={m.task} />}
        </>
      )}
      <span className="muted tiny">
        {dateTime(m.sentAt)}{m.editedAt && !m.deleted && ` · ${t('msg.edited')}`}
        {canChange && !editing && (
          <>
            {' · '}<button type="button" className="link tiny" onClick={() => setEditing(true)} aria-label={named(t('common.edit'), dateTime(m.sentAt))}>{t('common.edit')}</button>
            <button type="button" className="link tiny" disabled={remove.isPending} aria-label={named(t('common.delete'), dateTime(m.sentAt))}
                    onClick={() => { if (window.confirm(t('msg.confirmDelete'))) remove.mutate() }}>
              {t('common.delete')}
            </button>
          </>
        )}
        {!mine && !m.deleted && (m.reportedByMe
          ? <> · {t('msg.reported')}</>
          : <>{' · '}<button type="button" className="link tiny" disabled={report.isPending} aria-label={named(t('msg.report'), dateTime(m.sentAt))} onClick={onReport}>{t('msg.report')}</button></>)}
      </span>
      {error && <span className="error small" role="alert">{error.message}</span>}
    </div>
  )
}

/** A linked assessment; "Open" goes to it (the teacher straight to that student's work). */
function TaskCard({ t: task }: { t: TaskLink }) {
  const navigate = useNavigate()
  const handedIn = task.submissionStatus == null ? t('msg.nothingHandedIn')
    : `${label(task.submissionStatus)}${task.submittedAt ? ` · ${t('msg.handedIn', { when: dateTime(task.submittedAt) })}` : ''}`
  return (
    <div className="task-card" aria-label={t('msg.linkedTask', { title: task.title })}>
      <span className="small"><strong>{task.title}</strong> · {task.courseCode}-{task.sectionCode}</span>
      <span className="muted tiny">
        {task.studentName && <>{task.studentName}: </>}{handedIn}{task.dueDate && <> · {t('dash.due', { when: dateTime(task.dueDate) })}</>}
      </span>
      {task.openPath && <button type="button" className="small" onClick={() => navigate(task.openPath!)}>{t('msg.openTask')}</button>}
    </div>
  )
}

/** "Link a task": the assessments you share with the other person; hidden when there are none. */
function TaskPicker({ conversationId, onPick }: { conversationId: number; onPick: (task: TaskLink) => void }) {
  const [open, setOpen] = useState(false)
  const tasks = useQuery({ queryKey: ['linkable-tasks', conversationId], queryFn: () => fetchLinkableTasks(conversationId) })
  if (!tasks.data || tasks.data.length === 0) return null
  return (
    <div className="task-picker">
      <button type="button" className="secondary small-btn" aria-expanded={open} onClick={() => setOpen(!open)} title={t('msg.linkTask')}>
        {t('msg.linkTask')}
      </button>
      {open && (
        <ul className="card task-menu" aria-label={t('msg.tasksToLink')}>
          {tasks.data.map((x) => (
            <li key={x.assessmentId}>
              <button type="button" className="link" onClick={() => { onPick(x); setOpen(false) }}>
                {x.title} <span className="muted small">{x.courseCode}-{x.sectionCode}
                  {' · '}{x.submissionStatus ? label(x.submissionStatus) : t('msg.notHandedIn')}</span>
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

/** The current time, updated every 30 seconds, so Edit and Delete disappear when the 15 minutes are up. */
function useMinute() {
  const [now, setNow] = useState(() => new Date())
  useEffect(() => {
    const id = window.setInterval(() => setNow(new Date()), 30_000)
    return () => window.clearInterval(id)
  }, [])
  return now
}
