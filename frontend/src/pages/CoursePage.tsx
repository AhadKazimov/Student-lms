import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Link, useParams, useSearchParams } from 'react-router'
import { rateTeacher, submitWork } from '../api/endpoints'
import { keys, useAssessments, useEnrollments, useGrade, useMaterials } from '../api/queries'
import type { MyAssessment, MyEnrollment, TeacherRef } from '../api/types'
import { QueryState } from '../components/QueryState'
import { dateTime, gradedSoFar, label, num, parseLocal } from '../lib/format'
import { useNow } from '../lib/useNow'

const TABS = [
  { id: 'assessments', label: 'Assessments' },
  { id: 'materials', label: 'Materials' },
  { id: 'grade', label: 'Grade' },
  { id: 'teachers', label: 'Teachers' },
] as const

export function CoursePage() {
  const sectionId = Number(useParams().sectionId)
  const [params, setParams] = useSearchParams()
  const tab = TABS.find((t) => t.id === params.get('tab'))?.id ?? 'assessments'
  const enrollments = useEnrollments()
  const enrollment = enrollments.data?.find((e) => e.courseSectionId === sectionId)

  if (!Number.isInteger(sectionId)) return <p className="error">Unknown course.</p>

  return (
    <section>
      <p><Link to="/courses">← My courses</Link></p>
      <QueryState query={enrollments}>
        {() => !enrollment ? <p className="error" role="alert">You are not enrolled in this course section.</p> : (
          <>
            <h1>{enrollment.courseCode}: {enrollment.courseName}</h1>
            <p className="muted">
              Section {enrollment.sectionCode} · {enrollment.semester}
              {enrollment.status !== 'ACTIVE' && <> · <strong>{label(enrollment.status)}</strong></>}
            </p>
            <div role="tablist" className="tabs">
              {TABS.map((t) => (
                <button key={t.id} type="button" role="tab" aria-selected={tab === t.id}
                        className={tab === t.id ? 'tab active' : 'tab'}
                        onClick={() => setParams({ tab: t.id }, { replace: true })}>
                  {t.label}
                </button>
              ))}
            </div>
            <div role="tabpanel">
              {tab === 'assessments' && <AssessmentsTab sectionId={sectionId} canSubmit={enrollment.status === 'ACTIVE'} />}
              {tab === 'materials' && <MaterialsTab sectionId={sectionId} />}
              {tab === 'grade' && <GradeTab sectionId={sectionId} />}
              {tab === 'teachers' && <TeachersTab enrollment={enrollment} />}
            </div>
          </>
        )}
      </QueryState>
    </section>
  )
}

// ---------- assessments ----------

function AssessmentsTab({ sectionId, canSubmit }: { sectionId: number; canSubmit: boolean }) {
  const query = useAssessments(sectionId)
  // Opened from a task linked in a message: that assessment is marked and scrolled to.
  const target = Number(useSearchParams()[0].get('assessment')) || null
  return (
    <QueryState query={query} empty={(d) => d.length === 0} emptyText="No assessments yet.">
      {(list) => (
        <div className="stack">
          {list.map((a) => <AssessmentCard key={a.assessmentId} a={a} sectionId={sectionId} canSubmit={canSubmit}
                                          highlight={a.assessmentId === target} />)}
        </div>
      )}
    </QueryState>
  )
}

function AssessmentCard({ a, sectionId, canSubmit, highlight = false }:
  { a: MyAssessment; sectionId: number; canSubmit: boolean; highlight?: boolean }) {
  const s = a.submission
  const ref = useRef<HTMLElement>(null)
  useEffect(() => { if (highlight) ref.current?.scrollIntoView?.({ block: 'center' }) }, [highlight])
  const now = useNow()
  const pastDue = a.dueDate != null && parseLocal(a.dueDate) < now
  return (
    <article ref={ref} className={highlight ? 'card highlight' : 'card'} aria-label={a.title}
             aria-current={highlight ? 'true' : undefined}>
      <div className="row-between">
        <h3>{a.title} <span className="muted small">{label(a.type)}</span></h3>
        {s ? <span className={`status status-${s.status.toLowerCase()}`}>{label(s.status)}{s.late && ', late'}</span>
          : <span className={`status ${pastDue ? 'status-absent' : ''}`}>{pastDue ? 'Past due' : 'Not submitted'}</span>}
      </div>
      {a.description && <p>{a.description}</p>}
      <p className="muted small">
        {a.dueDate ? <>Due {dateTime(a.dueDate)}</> : 'No due date'}
        {a.weight != null && <> · weight {num(a.weight)}%</>}
        {a.maxPoints != null && <> · out of {num(a.maxPoints)}</>}
      </p>
      {s ? (
        <div className="submission">
          <p className="small">
            Submitted {dateTime(s.submittedAt)}
            {s.fileUrl && <> · <a href={s.fileUrl} target="_blank" rel="noreferrer">your file</a></>}
          </p>
          {s.textAnswer && <blockquote>{s.textAnswer}</blockquote>}
          {s.status === 'GRADED' && (
            <p><strong>Score: {num(s.score)} / {num(a.maxPoints)}</strong>{s.feedback && <> · “{s.feedback}”</>}</p>
          )}
        </div>
      ) : canSubmit && <SubmitForm a={a} sectionId={sectionId} pastDue={pastDue} />}
    </article>
  )
}

function SubmitForm({ a, sectionId, pastDue }: { a: MyAssessment; sectionId: number; pastDue: boolean }) {
  const queryClient = useQueryClient()
  const [open, setOpen] = useState(false)
  const [text, setText] = useState('')
  const [link, setLink] = useState('')
  const mutation = useMutation({
    mutationFn: () => submitWork(a.assessmentId, {
      textAnswer: text.trim() || undefined,
      fileUrl: link.trim() || undefined,
    }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: keys.assessments(sectionId) }),
  })
  const linkInvalid = link.trim() !== '' && !/^https?:\/\/\S+$/i.test(link.trim())

  if (!open) {
    return <button type="button" onClick={() => setOpen(true)}>Submit work</button>
  }
  function onSubmit(e: FormEvent) {
    e.preventDefault()
    mutation.mutate()
  }
  return (
    <form className="submit-form" onSubmit={onSubmit}>
      <p className="muted small">You can submit once. Give an answer, a link to your file, or both.</p>
      {pastDue && <p className="notice">The due date has passed: this submission will be marked late.</p>}
      <label>
        Answer
        <textarea rows={4} value={text} onChange={(e) => setText(e.target.value)} />
      </label>
      <label>
        Link to your file
        <input type="url" placeholder="https://…" value={link} onChange={(e) => setLink(e.target.value)} />
      </label>
      {linkInvalid && <p className="error">The link must start with http:// or https://</p>}
      {mutation.isError && <p className="error" role="alert">{mutation.error.message}</p>}
      <div className="row">
        <button type="submit" disabled={mutation.isPending || linkInvalid || (!text.trim() && !link.trim())}>
          {mutation.isPending ? 'Submitting…' : 'Submit'}
        </button>
        <button type="button" className="link" onClick={() => setOpen(false)}>Cancel</button>
      </div>
    </form>
  )
}

// ---------- materials ----------

function MaterialsTab({ sectionId }: { sectionId: number }) {
  const query = useMaterials(sectionId)
  return (
    <QueryState query={query} empty={(d) => d.length === 0} emptyText="No materials posted yet.">
      {(list) => (
        <ul className="list">
          {list.map((m) => (
            <li key={m.materialId}>
              {m.fileUrl ? <a href={m.fileUrl} target="_blank" rel="noreferrer"><strong>{m.title}</strong></a>
                : <strong>{m.title}</strong>}
              {m.materialType && <span className="muted small"> {label(m.materialType)}</span>}
              {m.description && <p className="muted">{m.description}</p>}
            </li>
          ))}
        </ul>
      )}
    </QueryState>
  )
}

// ---------- grade ----------

function GradeTab({ sectionId }: { sectionId: number }) {
  const query = useGrade(sectionId)
  return (
    <QueryState query={query}>
      {(g) => {
        const sofar = gradedSoFar(g.breakdown)
        return (
        <>
          <div className="stats">
            <div className="card stat">
              <span className="muted">Course grade</span>
              <span className="big">{num(g.finalGrade)} {g.letterGrade}</span>
              <span className="muted small">out of 100, ungraded work counts as 0</span>
            </div>
            {sofar && (
              <div className="card stat">
                <span className="muted">On graded work so far</span>
                <span className="big">{num(sofar.percent)}%</span>
                <span className="muted small">{num(sofar.earned)} of {num(sofar.weight)} points graded so far</span>
              </div>
            )}
          </div>
          <p className="muted small">Each assessment adds score ÷ max points × weight.</p>
          {g.breakdown.length === 0 ? <p className="muted">No assessments yet.</p> : (
            <table>
              <thead><tr><th>Assessment</th><th>Score</th><th>Weight</th><th>Adds</th><th>Status</th></tr></thead>
              <tbody>
                {g.breakdown.map((b, i) => (
                  <tr key={i}>
                    <td>{b.title} <span className="muted small">{label(b.type)}</span></td>
                    <td>{b.score == null ? '–' : `${num(b.score)} / ${num(b.maxPoints)}`}</td>
                    <td>{num(b.weight)}%</td>
                    <td>{num(b.contribution)}</td>
                    <td>{label(b.status)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </>
        )
      }}
    </QueryState>
  )
}

// ---------- teachers ----------

function TeachersTab({ enrollment }: { enrollment: MyEnrollment }) {
  if (enrollment.teachers.length === 0) return <p className="muted">No teacher assigned yet.</p>
  return (
    <div className="stack">
      {enrollment.teachers.map((t) => <RateTeacher key={t.id} teacher={t} sectionId={enrollment.courseSectionId} />)}
    </div>
  )
}

function RateTeacher({ teacher, sectionId }: { teacher: TeacherRef; sectionId: number }) {
  const [rating, setRating] = useState(0)
  const [comment, setComment] = useState('')
  const mutation = useMutation({ mutationFn: () => rateTeacher(teacher.id, sectionId, rating, comment.trim()) })

  return (
    <article className="card" aria-label={teacher.name}>
      <h3>{teacher.name}</h3>
      {mutation.isSuccess ? <p className="ok-text" role="status">Thank you, your rating was saved.</p> : (
        <form onSubmit={(e) => { e.preventDefault(); mutation.mutate() }}>
          <p className="muted small">Rate this teacher for this course. You can do it once, and it can't be changed.</p>
          <div className="stars" role="radiogroup" aria-label="Rating">
            {[1, 2, 3, 4, 5].map((n) => (
              <button key={n} type="button" role="radio" aria-checked={rating === n} aria-label={`${n} of 5`}
                      className={n <= rating ? 'star on' : 'star'} onClick={() => setRating(n)}>★</button>
            ))}
          </div>
          <label>
            Comment (optional)
            <textarea rows={2} value={comment} maxLength={1000} onChange={(e) => setComment(e.target.value)} />
          </label>
          {mutation.isError && <p className="error" role="alert">{mutation.error.message}</p>}
          <button type="submit" disabled={rating === 0 || mutation.isPending}>
            {mutation.isPending ? 'Saving…' : 'Send rating'}
          </button>
        </form>
      )}
    </article>
  )
}
