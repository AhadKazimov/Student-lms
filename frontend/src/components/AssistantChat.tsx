import { useQueryClient } from '@tanstack/react-query'
import { ArrowRight, Bot, X } from 'lucide-react'
import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { useAsk, useAssistant, type AssistantInfo, type Exchange } from '../api/assistantApi'
import { t, tn, type Key } from '../i18n'
import { useDraft } from '../lib/useDraft'
import { QueryState } from './QueryState'

const SUGGESTIONS: Key[] = ['assist.askPass', 'assist.askExcuse', 'assist.askSecondExam', 'assist.askWhere', 'assist.askOpen']

/** The pages an answer can point to, by the server's names for them (AssistantModel.PAGES). */
const PAGES: Record<string, { to: string; label: Key }> = {
  dashboard: { to: '/', label: 'menu.dashboard' },
  timetable: { to: '/timetable', label: 'menu.timetable' },
  courses: { to: '/courses', label: 'menu.myCourses' },
  enroll: { to: '/enroll', label: 'menu.enroll' },
  study_plan: { to: '/study-plan', label: 'menu.studyPlan' },
  attendance: { to: '/attendance', label: 'menu.attendance' },
  transcript: { to: '/transcript', label: 'menu.transcript' },
  messages: { to: '/messages', label: 'menu.messages' },
  notifications: { to: '/notifications', label: 'notif.title' },
  account: { to: '/account', label: 'account.title' },
  rules: { to: '/rules', label: 'menu.rules' },
}

/** On a phone the window covers the page, so it closes when a page is opened from it. */
const coversPage = () => window.matchMedia?.('(max-width: 700px)').matches ?? false

type Said = Exchange & { page?: string | null }

/**
 * The students' assistant: a round button in the corner of every page, and the window it opens. The window stays while
 * the student moves between pages, and closing it keeps the conversation.
 */
export function AssistantChat() {
  const [wasOpen, keepOpen] = useDraft<boolean>('assistant-open')
  const [open, setOpen] = useState(wasOpen === true)
  // Nothing is asked of the server until the window is opened for the first time.
  const [used, setUsed] = useState(open)
  const button = useRef<HTMLButtonElement>(null)
  const show = (next: boolean) => {
    setOpen(next)
    keepOpen(next || null)
    if (next) setUsed(true)
  }
  const close = () => { show(false); button.current?.focus() }

  return (
    <div className="assistant no-print">
      {used && (
        <div className="assistant-window" role="dialog" aria-label={t('menu.assistant')} id="assistant-window" hidden={!open}
             onKeyDown={(e) => { if (e.key === 'Escape') { e.stopPropagation(); close() } }}>
          <div className="assistant-head">
            <Bot size={20} aria-hidden="true" />
            <strong>{t('menu.assistant')}</strong>
            <button type="button" className="icon-btn" onClick={close} aria-label={t('assist.close')} title={t('assist.close')}>
              <X size={18} aria-hidden="true" />
            </button>
          </div>
          <Chat open={open} onOpenPage={() => { if (coversPage()) show(false) }} />
        </div>
      )}
      <button ref={button} type="button" className="assistant-button" aria-expanded={open} aria-controls={used ? 'assistant-window' : undefined}
              aria-label={t('menu.assistant')} title={t('menu.assistant')} onClick={() => show(!open)}>
        {open ? <X size={26} aria-hidden="true" /> : <Bot size={28} aria-hidden="true" />}
      </button>
    </div>
  )
}

function Chat({ open, onOpenPage }: { open: boolean; onOpenPage: () => void }) {
  const info = useAssistant()
  return (
    <div className="assistant-body">
      <QueryState query={info}>
        {(d) => d.enabled ? <Talk info={d} open={open} onOpenPage={onOpenPage} /> : (
          <>
            <p className="notice">{t('assist.off')}</p>
            <PageLink page="rules" onOpenPage={onOpenPage} />
          </>
        )}
      </QueryState>
    </div>
  )
}

function PageLink({ page, onOpenPage }: { page: string; onOpenPage: () => void }) {
  const p = PAGES[page]
  return p ? <Link className="assistant-link" to={p.to} onClick={onOpenPage}>{t(p.label)} <ArrowRight size={15} aria-hidden="true" /></Link> : null
}

function Talk({ info, open, onOpenPage }: { info: AssistantInfo; open: boolean; onOpenPage: () => void }) {
  const queryClient = useQueryClient()
  const navigate = useNavigate()
  const ask = useAsk()
  // Kept in this tab only, until the student logs out or starts over.
  const [kept, keep] = useDraft<Said[]>('assistant')
  const [talk, setTalk] = useState<Said[]>(kept ?? [])
  const [text, setText] = useState('')
  const log = useRef<HTMLDivElement>(null)
  const input = useRef<HTMLTextAreaElement>(null)
  const isOpen = useRef(open)
  useEffect(() => {
    isOpen.current = open
    if (open) input.current?.focus()
  }, [open])
  useEffect(() => { if (open && log.current) log.current.scrollTop = log.current.scrollHeight }, [open, talk, ask.isPending])

  const send = (question: string) => {
    if (!question || ask.isPending) return
    setText('')
    input.current?.focus()
    ask.mutate({ question, earlier: talk.slice(-6).map((e) => ({ question: e.question, answer: e.answer })) }, {
      onSuccess: ({ answer, page, open: go, left }) => {
        const next = [...talk, { question, answer, page }]
        setTalk(next)
        keep(next)
        queryClient.setQueryData<AssistantInfo>(['assistant'], (d) => d && { ...d, left })
        // Not if the student has closed the window since: they are doing something else.
        if (go && page && PAGES[page] && isOpen.current) {
          navigate(PAGES[page].to)
          onOpenPage()
        }
      },
      // The question goes back into the box, unless something new is being written.
      onError: () => setText((now) => now || question),
    })
  }

  return (
    <>
      <div className="assistant-log" ref={log}>
        <p className="muted small">{t('assist.about')}</p>
        <PageLink page="rules" onOpenPage={onOpenPage} />
        <div className="bubbles" role="log" aria-label={t('assist.talk')}>
          {talk.map((e, i) => (
            <div key={i} className="exchange">
              <p className="bubble mine pre-line">{e.question}</p>
              <div className="bubble">
                <p className="pre-line">{e.answer}</p>
                {e.page && <PageLink page={e.page} onOpenPage={onOpenPage} />}
              </div>
            </div>
          ))}
          {ask.isPending && (
            <div className="exchange">
              <p className="bubble mine pre-line">{ask.variables.question}</p>
              <p className="bubble muted">{t('assist.thinking')}</p>
            </div>
          )}
        </div>
        {talk.length === 0 && !ask.isPending && (
          <div className="suggestions">
            {SUGGESTIONS.map((k) => <button key={k} type="button" className="secondary" onClick={() => send(t(k))}>{t(k)}</button>)}
          </div>
        )}
      </div>
      {ask.isError && <p className="error" role="alert">{ask.error.message}</p>}
      <form className="composer" onSubmit={(e) => { e.preventDefault(); send(text.trim()) }}>
        <textarea ref={input} rows={2} maxLength={1000} aria-label={t('assist.question')} placeholder={t('assist.write')} value={text}
                  onChange={(e) => setText(e.target.value)}
                  onKeyDown={(e) => {
                    if (e.key === 'Enter' && !e.shiftKey) { e.preventDefault(); send(text.trim()) }
                  }} />
        <button type="submit" disabled={!text.trim() || ask.isPending}>{t('assist.ask')}</button>
      </form>
      <div className="row-between">
        <span className="muted small">{tn('assist.left', info.left)}</span>
        {talk.length > 0 && !ask.isPending && (
          <button type="button" className="link" onClick={() => { ask.reset(); setTalk([]); keep(null); input.current?.focus() }}>{t('assist.clear')}</button>
        )}
      </div>
    </>
  )
}
