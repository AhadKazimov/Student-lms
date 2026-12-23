import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useEffect, useId, useRef, useState, type FormEvent } from 'react'
import { Link, useParams, useSearchParams } from 'react-router'
import { gradeSubmission, gradeWithoutWork, removeGrade, tkeys, useSubmissions } from '../../api/teacherApi'
import type { AssessmentSummary, SubmissionRow } from '../../api/teacherTypes'
import { ConfirmButton } from '../../components/ConfirmButton'
import { FileList } from '../../components/FileList'
import { QueryState } from '../../components/QueryState'
import { FormError } from '../../components/FormError'
import { ClassResults } from './ClassResults'
import { ScoreUpload } from './ScoreUpload'
import { useDraft } from '../../lib/useDraft'
import { dateTime, label, num } from '../../lib/format'
import { named } from '../../lib/named'
import { t } from '../../i18n'

/** Waiting for a grade first, then graded, then students who handed nothing in, graded or not. */
function order(r: SubmissionRow): number {
  if (r.submittedAt === null) return 2
  return r.status === 'GRADED' ? 1 : 0
}

export function GradingPage() {
  const assessmentId = Number(useParams().assessmentId)
  const query = useSubmissions(assessmentId)
  const [showAll, setShowAll] = useState(false)
  // Opened from a task linked in a message: that student's work is shown and marked, whatever its state.
  const target = Number(useSearchParams()[0].get('student')) || null
  // The card of a graded paper leaves the "waiting" list, so the last save is confirmed up here.
  const [lastSaved, setLastSaved] = useState<string | null>(null)
  // Raised by an upload: every card starts afresh from the saved grades.
  const [uploads, setUploads] = useState(0)

  return (
    <section>
      <QueryState query={query}>
        {(d) => {
          const rows = [...d.rows].sort((a, b) => order(a) - order(b)) // within each group as the server sends them: by last name
          const waiting = rows.filter((r) => order(r) === 0).length
          // Nothing handed in at all, as for an exam on paper: the whole class is there to grade.
          const onPaper = d.assessment.submitted === 0
          const shown = showAll || onPaper ? rows : rows.filter((r) => order(r) === 0 || r.studentId === target)
          return (
            <>
              <p><Link to={`/sections/${d.courseSectionId}?tab=assessments`}>← {d.courseCode} {t('common.sectionCode', { code: d.sectionCode })}</Link></p>
              <h1>{d.assessment.title} <span className="muted small">{label(d.assessment.type)}</span></h1>
              <p className="muted">
                {t('grading.outOf', { max: num(d.assessment.maxPoints) })} · {t('course.weight', { w: num(d.assessment.weight) })}
                {d.assessment.dueDate && <> · {t('dash.due', { when: dateTime(d.assessment.dueDate) })}</>}
                {' · '}{t('grading.counts', { submitted: d.assessment.submitted, graded: d.assessment.graded + d.assessment.gradedWithoutWork })}
              </p>
              <ClassResults d={d} />
              {d.rows.length > 0 && (
                <ScoreUpload d={d} onSaved={(message) => { setLastSaved(message); setUploads((n) => n + 1) }} />
              )}
              <div className="filters">
                {!onPaper && (
                  <label className="inline">
                    <input type="checkbox" checked={showAll} onChange={(e) => setShowAll(e.target.checked)} />
                    {t('grading.showAll')}
                  </label>
                )}
                <span className="muted small">{t('grading.keys')}</span>
              </div>
              {shown.some((r) => r.submissionId === null) && <p className="muted small">{t('grading.withoutWork')}</p>}
              {lastSaved && <p className="ok-text" role="status">{lastSaved}</p>}
              {shown.length === 0
                ? <p className="muted">{waiting === 0 ? t('grading.nothingWaiting') : ''}</p>
                : <div className="stack">{shown.map((r) => <GradeRow key={`${r.studentId}-${uploads}`} r={r} a={d.assessment} highlight={r.studentId === target}
                                                                 onSaved={setLastSaved} />)}</div>}
            </>
          )
        }}
      </QueryState>
    </section>
  )
}

/** The score box of the next paper on the page after this card, if any. */
function nextScoreBox(card: HTMLElement | null): HTMLInputElement | null {
  for (let el = card?.nextElementSibling; el; el = el.nextElementSibling) {
    const input = el.querySelector<HTMLInputElement>('input[type="number"]')
    if (input) return input
  }
  return null
}

function GradeRow({ r, a, highlight = false, onSaved }: {
  r: SubmissionRow; a: AssessmentSummary; highlight?: boolean; onSaved: (message: string) => void
}) {
  const ref = useRef<HTMLElement>(null)
  useEffect(() => { if (highlight) ref.current?.scrollIntoView?.({ block: 'center' }) }, [highlight])
  const queryClient = useQueryClient()
  const savedScore = r.score == null ? '' : String(r.score)
  const [draft, keepDraft] = useDraft<{ score: string; feedback: string; version: number | null }>(`grade.${a.assessmentId}.${r.studentId}`)
  const [score, setScore] = useState(draft?.score ?? savedScore)
  const [feedback, setFeedback] = useState(draft?.feedback ?? r.feedback ?? '')
  // The version this grade starts from (a draft keeps its own, so it cannot hide a newer grade): the row's when it was shown, then each save's own; Reload takes the latest.
  const [version, setVersion] = useState(draft ? draft.version : r.version)
  // Like the version: null until a student who handed nothing in is graded.
  const [submissionId, setSubmissionId] = useState(draft && draft.version === null ? null : r.submissionId)
  const refresh = () => Promise.all([
    queryClient.invalidateQueries({ queryKey: tkeys.submissions(a.assessmentId) }),
    queryClient.invalidateQueries({ queryKey: ['t-assessments'] }),
    queryClient.invalidateQueries({ queryKey: ['t-students'] }),
  ])
  const change = (next: { score: string; feedback: string }) => {
    mutation.reset()
    setScore(next.score)
    setFeedback(next.feedback)
    keepDraft(next.score === savedScore && next.feedback === (r.feedback ?? '') ? null : { ...next, version })
  }
  const mutation = useMutation({
    mutationFn: () => submissionId === null ? gradeWithoutWork(a.assessmentId, r.studentId, Number(score), feedback)
      : gradeSubmission(submissionId, Number(score), feedback, version),
    onSuccess: (saved) => {
      keepDraft(null)
      setVersion(saved.version)
      setSubmissionId(saved.submissionId ?? submissionId)
      onSaved(t('grading.savedFor', { name: r.studentName, score: num(Number(score)), max: num(a.maxPoints) }))
      // On to the next paper, ready to type its score.
      const next = nextScoreBox(ref.current)
      if (next) {
        next.focus()
        next.scrollIntoView?.({ block: 'center' })
      }
    },
    onSettled: refresh,
  })
  const removal = useMutation({
    mutationFn: () => removeGrade(submissionId!, version),
    onSuccess: () => {
      mutation.reset()
      keepDraft(null)
      setScore('')
      setFeedback('')
      setVersion(null)
      setSubmissionId(null)
      onSaved(t('grading.removedFor', { name: r.studentName }))
    },
    onSettled: refresh,
  })
  const reload = () => { mutation.reset(); removal.reset(); setVersion(r.version); setSubmissionId(r.submissionId) }
  const value = Number(score)
  const problemId = useId()
  const problem = score === '' ? null
    : Number.isNaN(value) || value < 0 ? t('grading.negative')
    : value > a.maxPoints ? t('grading.tooHigh', { max: num(a.maxPoints) })
    : null

  const saveLabel = mutation.isPending ? t('form.saving') : r.status === 'GRADED' ? t('grading.update') : t('grading.save')

  function submit(e: FormEvent) {
    e.preventDefault()
    mutation.mutate()
  }

  return (
    <article ref={ref} className={highlight ? 'card highlight' : 'card'} aria-label={r.studentName}
             aria-current={highlight ? 'true' : undefined}>
      <div className="row-between">
        <h2 className="sub">{r.studentName} <span className="muted small">{r.universityNumber}</span>
          {r.enrollmentStatus !== 'ACTIVE' && <span className="muted small"> ({label(r.enrollmentStatus)})</span>}</h2>
        {r.submissionId === null ? <span className="status">{t('grading.nothingSubmitted')}</span>
          : <span className={`status status-${(r.status ?? '').toLowerCase()}`}>{label(r.status)}{r.late && `, ${t('course.lateSuffix')}`}</span>}
      </div>
      {(r.submissionId !== null || r.enrollmentStatus === 'ACTIVE') && (
        <>
          {r.submittedAt !== null ? (
            <p className="muted small">
              {t('course.submittedOn', { when: dateTime(r.submittedAt) })}
              {r.fileUrl && <> · <a href={r.fileUrl} target="_blank" rel="noreferrer">{t('grading.openFile')}</a></>}
            </p>
          ) : r.submissionId !== null && <p className="muted small">{t('grading.nothingSubmitted')}</p>}
          <FileList files={r.files} />
          {r.textAnswer && <blockquote>{r.textAnswer}</blockquote>}
          <form className="grade-form" onSubmit={submit}>
            <label>
              <span>{t('col.score')} <span className="muted small">/ {num(a.maxPoints)}</span></span>
              <input type="number" min="0" max={a.maxPoints} step="any" value={score}
                     aria-invalid={problem !== null} aria-describedby={problem ? problemId : undefined}
                     onChange={(e) => change({ score: e.target.value, feedback })} />
            </label>
            <label className="grow">
              {t('grading.feedback')}
              <textarea rows={2} maxLength={10_000} value={feedback} onChange={(e) => change({ score, feedback: e.target.value })}
                        onKeyDown={(e) => {
                          // Enter makes a new line in a comment; Ctrl+Enter (Cmd+Enter) saves, like Enter in the score.
                          if (e.key === 'Enter' && (e.ctrlKey || e.metaKey)) {
                            e.preventDefault()
                            e.currentTarget.form?.requestSubmit()
                          }
                        }} />
            </label>
            <button type="submit" disabled={score === '' || problem !== null || mutation.isPending} aria-label={named(saveLabel, r.studentName)}>
              {saveLabel}
            </button>
          </form>
          {draft && !mutation.isSuccess && <p className="muted small" role="status">{t('draft.restored')}</p>}
          {problem && <p id={problemId} className="error" role="alert">{problem}</p>}
          <FormError error={mutation.error ?? removal.error} onReload={reload} />
          {mutation.isSuccess && <p className="ok-text" role="status">{t('grading.saved')}</p>}
          {r.submittedAt === null && r.submissionId !== null && submissionId !== null && (
            <div className="row">
              <ConfirmButton label={t('grading.remove')} about={r.studentName} danger busy={removal.isPending} confirmLabel={t('grading.remove')}
                             question={t('grading.removeQ')} onConfirm={() => removal.mutate()} />
            </div>
          )}
        </>
      )}
    </article>
  )
}
