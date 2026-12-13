import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Link, useParams, useSearchParams } from 'react-router'
import { gradeSubmission, tkeys, useSubmissions } from '../../api/teacherApi'
import type { AssessmentSummary, SubmissionRow } from '../../api/teacherTypes'
import { QueryState } from '../../components/QueryState'
import { FormError } from '../../components/FormError'
import { dateTime, label, num } from '../../lib/format'

/** Waiting for a grade first, then graded, then students who handed nothing in. */
function order(r: SubmissionRow): number {
  if (r.submissionId === null) return 2
  return r.status === 'GRADED' ? 1 : 0
}

export function GradingPage() {
  const assessmentId = Number(useParams().assessmentId)
  const query = useSubmissions(assessmentId)
  const [showAll, setShowAll] = useState(false)
  // Opened from a task linked in a message: that student's work is shown and marked, whatever its state.
  const target = Number(useSearchParams()[0].get('student')) || null

  return (
    <section>
      <QueryState query={query}>
        {(d) => {
          const rows = [...d.rows].sort((a, b) => order(a) - order(b) || a.studentName.localeCompare(b.studentName))
          const waiting = rows.filter((r) => order(r) === 0).length
          const shown = showAll ? rows : rows.filter((r) => order(r) === 0 || r.studentId === target)
          return (
            <>
              <p><Link to={`/sections/${d.courseSectionId}?tab=assessments`}>← {d.courseCode} section {d.sectionCode}</Link></p>
              <h1>{d.assessment.title} <span className="muted small">{label(d.assessment.type)}</span></h1>
              <p className="muted">
                Out of {num(d.assessment.maxPoints)} · weight {num(d.assessment.weight)}%
                {d.assessment.dueDate && <> · due {dateTime(d.assessment.dueDate)}</>}
                {' · '}{d.assessment.submitted} submitted, {d.assessment.graded} graded
              </p>
              <div className="filters">
                <label className="inline">
                  <input type="checkbox" checked={showAll} onChange={(e) => setShowAll(e.target.checked)} />
                  Show graded work and students who submitted nothing
                </label>
              </div>
              {shown.length === 0
                ? <p className="muted">{waiting === 0 ? 'Nothing is waiting to be graded.' : ''}</p>
                : <div className="stack">{shown.map((r) => <GradeRow key={r.studentId} r={r} a={d.assessment} highlight={r.studentId === target} />)}</div>}
            </>
          )
        }}
      </QueryState>
    </section>
  )
}

function GradeRow({ r, a, highlight = false }: { r: SubmissionRow; a: AssessmentSummary; highlight?: boolean }) {
  const ref = useRef<HTMLElement>(null)
  useEffect(() => { if (highlight) ref.current?.scrollIntoView?.({ block: 'center' }) }, [highlight])
  const queryClient = useQueryClient()
  const [score, setScore] = useState(r.score == null ? '' : String(r.score))
  const [feedback, setFeedback] = useState(r.feedback ?? '')
  // The version this grade starts from: the row's when it was shown, then each save's own; Reload takes the latest.
  const [version, setVersion] = useState(r.version)
  const mutation = useMutation({
    mutationFn: () => gradeSubmission(r.submissionId!, Number(score), feedback, version),
    onSuccess: (saved) => setVersion(saved.version),
    onSettled: () => Promise.all([
      queryClient.invalidateQueries({ queryKey: tkeys.submissions(a.assessmentId) }),
      queryClient.invalidateQueries({ queryKey: ['t-assessments'] }),
    ]),
  })
  const value = Number(score)
  const problem = score === '' ? null
    : Number.isNaN(value) || value < 0 ? 'The score cannot be negative.'
    : value > a.maxPoints ? `The score cannot be above ${num(a.maxPoints)}.`
    : null

  function submit(e: FormEvent) {
    e.preventDefault()
    mutation.mutate()
  }

  return (
    <article ref={ref} className={highlight ? 'card highlight' : 'card'} aria-label={r.studentName}
             aria-current={highlight ? 'true' : undefined}>
      <div className="row-between">
        <h3>{r.studentName} <span className="muted small">{r.universityNumber}</span>
          {r.enrollmentStatus !== 'ACTIVE' && <span className="muted small"> ({label(r.enrollmentStatus)})</span>}</h3>
        {r.submissionId === null ? <span className="status">Nothing submitted</span>
          : <span className={`status status-${(r.status ?? '').toLowerCase()}`}>{label(r.status)}{r.late && ', late'}</span>}
      </div>
      {r.submissionId !== null && (
        <>
          <p className="muted small">
            Submitted {dateTime(r.submittedAt)}
            {r.fileUrl && <> · <a href={r.fileUrl} target="_blank" rel="noreferrer">open the file</a></>}
          </p>
          {r.textAnswer && <blockquote>{r.textAnswer}</blockquote>}
          <form className="grade-form" onSubmit={submit}>
            <label>
              <span>Score <span className="muted small">/ {num(a.maxPoints)}</span></span>
              <input type="number" min="0" max={a.maxPoints} step="any" value={score}
                     onChange={(e) => { mutation.reset(); setScore(e.target.value) }} />
            </label>
            <label className="grow">
              Feedback (optional)
              <textarea rows={2} value={feedback} onChange={(e) => { mutation.reset(); setFeedback(e.target.value) }} />
            </label>
            <button type="submit" disabled={score === '' || problem !== null || mutation.isPending}>
              {mutation.isPending ? 'Saving…' : r.status === 'GRADED' ? 'Update grade' : 'Save grade'}
            </button>
          </form>
          {problem && <p className="error">{problem}</p>}
          <FormError error={mutation.error} onReload={() => setVersion(r.version)} />
          {mutation.isSuccess && <p className="ok-text" role="status">Grade saved.</p>}
        </>
      )}
    </article>
  )
}
