import { useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef, useState } from 'react'
import { useAsk, useAssistant, type AssistantInfo, type Exchange } from '../api/assistantApi'
import { QueryState } from '../components/QueryState'
import { t, tn, type Key } from '../i18n'
import { dateTime } from '../lib/format'
import { useDraft } from '../lib/useDraft'

const SUGGESTIONS: Key[] = ['assist.askPass', 'assist.askExcuse', 'assist.askSecondExam', 'assist.askWhere']

/** The university's rules, and an assistant that answers questions about them and the student's own courses. */
export function AssistantPage() {
  const info = useAssistant()
  return (
    <section>
      <h1>{t('menu.assistant')}</h1>
      <QueryState query={info}>
        {(d) => (
          <>
            {d.enabled ? <Chat info={d} /> : <p className="notice">{t('assist.off')}</p>}
            <Rules info={d} />
          </>
        )}
      </QueryState>
    </section>
  )
}

function Rules({ info }: { info: AssistantInfo }) {
  if (!info.rules) return <p className="muted">{t('assist.noRules')}</p>
  return (
    <details className="card" open={!info.enabled}>
      <summary>{t('assist.rules')}</summary>
      <p className="pre-line">{info.rules}</p>
      {info.rulesUpdatedAt && <p className="muted small">{t('assist.updated', { date: dateTime(info.rulesUpdatedAt) })}</p>}
    </details>
  )
}

function Chat({ info }: { info: AssistantInfo }) {
  const queryClient = useQueryClient()
  const ask = useAsk()
  // Kept in this tab only, until the student logs out or starts over.
  const [kept, keep] = useDraft<Exchange[]>('assistant')
  const [talk, setTalk] = useState<Exchange[]>(kept ?? [])
  const [text, setText] = useState('')
  const end = useRef<HTMLDivElement>(null)
  const input = useRef<HTMLTextAreaElement>(null)
  useEffect(() => { if (talk.length > 0 || ask.isPending) end.current?.scrollIntoView?.({ block: 'nearest' }) }, [talk, ask.isPending])

  const send = (question: string) => {
    if (!question || ask.isPending) return
    setText('')
    input.current?.focus()
    ask.mutate({ question, earlier: talk.slice(-6) }, {
      onSuccess: ({ answer, left }) => {
        const next = [...talk, { question, answer }]
        setTalk(next)
        keep(next)
        queryClient.setQueryData<AssistantInfo>(['assistant'], (d) => d && { ...d, left })
      },
      // The question goes back into the box, unless something new is being written.
      onError: () => setText((now) => now || question),
    })
  }

  return (
    <div className="card assistant">
      <p className="muted small">{t('assist.about')}</p>
      <div className="bubbles" role="log" aria-label={t('assist.talk')}>
        {talk.map((e, i) => (
          <div key={i} className="exchange">
            <p className="bubble mine pre-line">{e.question}</p>
            <p className="bubble pre-line">{e.answer}</p>
          </div>
        ))}
        {ask.isPending && (
          <div className="exchange">
            <p className="bubble mine pre-line">{ask.variables.question}</p>
            <p className="bubble muted">{t('assist.thinking')}</p>
          </div>
        )}
        <div ref={end} />
      </div>
      {talk.length === 0 && !ask.isPending && (
        <div className="row suggestions">
          {SUGGESTIONS.map((k) => <button key={k} type="button" className="secondary" onClick={() => send(t(k))}>{t(k)}</button>)}
        </div>
      )}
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
    </div>
  )
}
