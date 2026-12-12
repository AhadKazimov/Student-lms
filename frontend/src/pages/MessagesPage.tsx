import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { fetchConversations, fetchMessages, searchUsers, sendMessage, startConversation } from '../api/endpoints'
import { keys } from '../api/queries'
import type { Message } from '../api/types'
import { QueryState } from '../components/QueryState'
import { useAuth } from '../auth/useAuth'
import { dateTime, label } from '../lib/format'

/** How often open screens check for new messages (no live connection; see the frontend plan). */
const POLL_MS = 5000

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
      <h1>Messages</h1>
      <div className={`messages${open ? ' has-open' : ''}`}>
        <aside className="card conv-list">
          <NewConversation />
          <QueryState query={conversations} empty={(d) => d.pages[0].total === 0} emptyText="No conversations yet.">
            {(d) => (
              <>
              <ul>
                {d.pages.flatMap((p) => p.items).map((c) => (
                  <li key={c.conversationId}>
                    <Link to={`/messages/${c.conversationId}`} className={c.conversationId === open ? 'conv active' : 'conv'}>
                      <span className="row-between">
                        <strong>{c.otherUserName}</strong>
                        {c.unreadCount > 0 && <span className="badge" aria-label={`${c.unreadCount} unread`}>{c.unreadCount}</span>}
                      </span>
                      <span className="muted small">{label(c.otherUserRole)}{c.lastMessageAt && <> · {dateTime(c.lastMessageAt)}</>}</span>
                      {c.lastMessage && <span className="small ellipsis">{c.lastMessage}</span>}
                    </Link>
                  </li>
                ))}
              </ul>
              {conversations.hasNextPage && (
                <button type="button" className="link" disabled={conversations.isFetchingNextPage}
                        onClick={() => void conversations.fetchNextPage()}>
                  {conversations.isFetchingNextPage ? 'Loading…' : 'Show more'}
                </button>
              )}
              </>
            )}
          </QueryState>
        </aside>
        <div className="card thread">
          {open ? <Thread key={open} conversationId={open} /> : <p className="muted">Choose a conversation, or start a new one.</p>}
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
        New message to
        <input type="search" placeholder="Name or email (2+ letters)" value={query} onChange={(e) => setQuery(e.target.value)} />
      </label>
      {term.length >= 2 && (
        <QueryState query={results} empty={(d) => d.length === 0} emptyText="Nobody found.">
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
  const [text, setText] = useState('')
  const send = useMutation({
    mutationFn: () => sendMessage(conversationId, text.trim()),
    onSuccess: () => {
      setText('')
      void queryClient.invalidateQueries({ queryKey: keys.messages(conversationId) })
      void queryClient.invalidateQueries({ queryKey: keys.conversations })
    },
  })
  const end = useRef<HTMLDivElement>(null)
  // Scroll down when a new message arrives, not when older ones are added above.
  const newest = messages.data?.items.at(-1)?.messageId
  useEffect(() => { end.current?.scrollIntoView?.({ block: 'end' }) }, [newest])
  // Opening a thread marks its messages read: refresh the unread counts.
  useEffect(() => {
    if (messages.isSuccess) void queryClient.invalidateQueries({ queryKey: keys.conversations })
  }, [messages.isSuccess, conversationId, queryClient])

  function onSubmit(e: FormEvent) {
    e.preventDefault()
    if (text.trim()) send.mutate()
  }

  return (
    <>
      <p className="back-link"><Link to="/messages">← All conversations</Link></p>
      <div className="bubbles" aria-live="polite">
        <QueryState query={messages} empty={(d) => d.items.length === 0} emptyText="No messages yet. Say hello!">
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
                    {loadOlder.isPending ? 'Loading…' : 'Show older messages'}
                  </button>
                </p>
              )}
              {loadOlder.isError && <p className="error" role="alert">{loadOlder.error.message}</p>}
              {list.map((m) => {
            const mine = m.senderId === user?.id
            return (
              <div key={m.messageId} className={mine ? 'bubble mine' : 'bubble'}>
                {!mine && <span className="small"><strong>{m.senderName}</strong></span>}
                {m.messageText && <span className="pre">{m.messageText}</span>}
                {m.fileUrl && <a href={m.fileUrl} target="_blank" rel="noreferrer">Attached link</a>}
                <span className="muted tiny">{dateTime(m.sentAt)}</span>
              </div>
            )
              })}
              </>
            )
          }}
        </QueryState>
        <div ref={end} />
      </div>
      <form className="composer" onSubmit={onSubmit}>
        <textarea rows={2} aria-label="Message" placeholder="Write a message" value={text}
                  onChange={(e) => setText(e.target.value)}
                  onKeyDown={(e) => {
                    if (e.key === 'Enter' && !e.shiftKey) { e.preventDefault(); if (text.trim()) send.mutate() }
                  }} />
        <button type="submit" disabled={!text.trim() || send.isPending}>Send</button>
      </form>
      {send.isError && <p className="error" role="alert">{send.error.message}</p>}
    </>
  )
}
