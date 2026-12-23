import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Link, useParams, useSearchParams } from 'react-router'
import { dropCourse, rateTeacher, submitWork } from '../api/endpoints'
import { keys, useAssessments, useEnrollments, useGrade, useMaterials } from '../api/queries'
import type { MyAssessment, MyEnrollment, TeacherRef } from '../api/types'
import { ConfirmButton } from '../components/ConfirmButton'
import { FileList } from '../components/FileList'
import { QueryState } from '../components/QueryState'
import { date, dateTime, gradedSoFar, label, num, parseLocal } from '../lib/format'
import { useNow } from '../lib/useNow'
import { showActiveTab } from '../lib/showActiveTab'
import { ACCEPT, fileProblem, fileSize, MAX_FILES } from '../lib/files'
import { useDraft } from '../lib/useDraft'
import { t } from '../i18n'

const TABS = [
  { id: 'assessments', label: 'tab.assessments' },
  { id: 'materials', label: 'tab.materials' },
  { id: 'grade', label: 'tab.grade' },
  { id: 'teachers', label: 'tab.teachers' },
] as const

export function CoursePage() {
  const sectionId = Number(useParams().sectionId)
  const [params, setParams] = useSearchParams()
  const tab = TABS.find((x) => x.id === params.get('tab'))?.id ?? 'assessments'
  const enrollments = useEnrollments()
  const enrollment = enrollments.data?.find((e) => e.courseSectionId === sectionId)

  if (!Number.isInteger(sectionId)) return <p className="error">{t('course.unknown')}</p>

  return (
    <section>
      <p><Link to="/courses">← {t('menu.myCourses')}</Link></p>
      <QueryState query={enrollments}>
        {() => !enrollment ? <p className="error" role="alert">{t('course.notEnrolled')}</p> : (
          <>
            <h1>{enrollment.courseCode}: {enrollment.courseName}</h1>
            <div className="row-between">
              <p className="muted">
                {t('common.sectionCap', { code: enrollment.sectionCode })} · {enrollment.semester}
                {enrollment.status !== 'ACTIVE' && <> · <strong>{label(enrollment.status)}</strong></>}
              </p>
              {enrollment.canDrop && <DropButton sectionId={sectionId} until={enrollment.dropUntil ?? null} />}
            </div>
            <div role="tablist" className="tabs">
              {TABS.map((x) => (
                <button key={x.id} ref={tab === x.id ? showActiveTab : undefined} type="button" role="tab" aria-selected={tab === x.id}
                        className={tab === x.id ? 'tab active' : 'tab'}
                        onClick={() => setParams({ tab: x.id }, { replace: true })}>
                  {t(x.label)}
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
    <QueryState query={query} empty={(d) => d.length === 0} emptyText={t('course.noAssessments')}>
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
        {s ? <span className={`status status-${s.status.toLowerCase()}`}>{label(s.status)}{s.late && `, ${t('course.lateSuffix')}`}</span>
          : <span className={`status ${pastDue ? 'status-absent' : ''}`}>{pastDue ? t('course.pastDue') : t('course.notSubmitted')}</span>}
      </div>
      {a.description && <p>{a.description}</p>}
      <p className="muted small">
        {a.dueDate ? t('course.dueOn', { when: dateTime(a.dueDate) }) : t('course.noDueDate')}
        {a.weight != null && <> · {t('course.weight', { w: num(a.weight) })}</>}
        {a.maxPoints != null && <> · {t('course.outOf', { max: num(a.maxPoints) })}</>}
      </p>
      {s ? (
        <div className="submission">
          <p className="small">
            {t('course.submittedOn', { when: dateTime(s.submittedAt) })}
            {s.fileUrl && <> · <a href={s.fileUrl} target="_blank" rel="noreferrer">{t('course.yourFile')}</a></>}
          </p>
          <FileList files={s.files} />
          {s.textAnswer && <blockquote>{s.textAnswer}</blockquote>}
          {s.status === 'GRADED' && (
            <p><strong>{t('course.score', { score: num(s.score), max: num(a.maxPoints) })}</strong>{s.feedback && <> · “{s.feedback}”</>}</p>
          )}
        </div>
      ) : canSubmit && <SubmitForm a={a} sectionId={sectionId} pastDue={pastDue} />}
    </article>
  )
}

function SubmitForm({ a, sectionId, pastDue }: { a: MyAssessment; sectionId: number; pastDue: boolean }) {
  const queryClient = useQueryClient()
  // What was typed before leaving the page: shown again, open, so it is not taken for handed in.
  // A browser cannot keep the chosen files themselves, only their names, to ask for them again.
  const [draft, keepDraft] = useDraft<{ text: string; link: string; files?: string[] }>(`submit.${a.assessmentId}`)
  const [open, setOpen] = useState(draft !== null)
  const [text, setText] = useState(draft?.text ?? '')
  const [link, setLink] = useState(draft?.link ?? '')
  const [files, setFiles] = useState<File[]>([])
  const [fileProblems, setFileProblems] = useState<string[]>([])
  const [lostFiles, setLostFiles] = useState(draft?.files ?? [])
  const change = (part: { text?: string; link?: string; files?: File[] }) => {
    const next = { text, link, files, ...part }
    setText(next.text)
    setLink(next.link)
    setFiles(next.files)
    const names = next.files.length > 0 ? next.files.map((f) => f.name) : lostFiles
    keepDraft(next.text || next.link || names.length > 0 ? { text: next.text, link: next.link, files: names } : null)
  }
  const addFiles = (chosen: File[]) => {
    const problems = chosen.map(fileProblem).filter((p) => p !== null)
    const fresh = chosen.filter((f) => fileProblem(f) === null
      && !files.some((x) => x.name === f.name && x.size === f.size && x.lastModified === f.lastModified))
    const all = [...files, ...fresh]
    if (all.length > MAX_FILES) problems.push(t('files.tooMany', { max: MAX_FILES }))
    setFileProblems(problems)
    if (fresh.length > 0) setLostFiles([])
    change({ files: all.slice(0, MAX_FILES) })
  }
  const mutation = useMutation({
    mutationFn: () => submitWork(a.assessmentId, {
      textAnswer: text.trim() || undefined,
      fileUrl: link.trim() || undefined,
    }, files),
    onSuccess: () => {
      keepDraft(null)
      return queryClient.invalidateQueries({ queryKey: keys.assessments(sectionId) })
    },
  })
  const linkInvalid = link.trim() !== '' && !/^https?:\/\/\S+$/i.test(link.trim())

  if (!open) {
    return <button type="button" onClick={() => setOpen(true)}>{t(text || link || files.length > 0 ? 'course.continueDraft' : 'course.submitWork')}</button>
  }
  function onSubmit(e: FormEvent) {
    e.preventDefault()
    mutation.mutate()
  }
  return (
    <form className="submit-form" onSubmit={onSubmit}>
      <p className="muted small">{t('course.submitOnce')}</p>
      {draft && <p className="notice" role="status">{t('course.draftKept')}</p>}
      {pastDue && <p className="notice">{t('course.willBeLate')}</p>}
      <label>
        {t('course.answer')}
        <textarea rows={4} value={text} onChange={(e) => change({ text: e.target.value })} />
      </label>
      <label>
        {t('files.attach')}
        <input type="file" multiple accept={ACCEPT} aria-describedby={`files-hint-${a.assessmentId}`}
               onChange={(e) => {
                 addFiles([...(e.target.files ?? [])])
                 e.target.value = '' // so the same file can be chosen again after removing it
               }} />
      </label>
      <p id={`files-hint-${a.assessmentId}`} className="muted small">{t('files.hint', { max: MAX_FILES })}</p>
      {lostFiles.length > 0 && <p className="notice" role="status">{t('files.chooseAgain', { names: lostFiles.join(', ') })}</p>}
      {files.length > 0 && (
        <ul className="files" aria-label={t('files.chosen')}>
          {files.map((f, i) => (
            <li key={`${f.name}-${f.size}-${f.lastModified}`}>
              {f.name} <span className="muted small">{fileSize(f.size)}</span>{' '}
              <button type="button" className="link" disabled={mutation.isPending} aria-label={t('files.removeName', { name: f.name })}
                      onClick={() => { setFileProblems([]); change({ files: files.filter((_, j) => j !== i) }) }}>{t('files.remove')}</button>
            </li>
          ))}
        </ul>
      )}
      {fileProblems.map((p) => <p key={p} className="error" role="alert">{p}</p>)}
      <label>
        {t('course.fileLink')}
        <input type="url" placeholder="https://…" value={link} onChange={(e) => change({ link: e.target.value })} />
      </label>
      {linkInvalid && <p className="error">{t('course.linkInvalid')}</p>}
      {mutation.isError && <p className="error" role="alert">{mutation.error.message}</p>}
      <div className="row">
        <button type="submit" disabled={mutation.isPending || linkInvalid || (!text.trim() && !link.trim() && files.length === 0)}>
          {mutation.isPending ? t('course.submitting') : t('course.submit')}
        </button>
        <button type="button" className="link" onClick={() => setOpen(false)}>{t('common.cancel')}</button>
      </div>
    </form>
  )
}

// ---------- materials ----------

function MaterialsTab({ sectionId }: { sectionId: number }) {
  const query = useMaterials(sectionId)
  return (
    <QueryState query={query} empty={(d) => d.length === 0} emptyText={t('course.noMaterials')}>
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

// ---------- drop ----------

function DropButton({ sectionId, until }: { sectionId: number; until: string | null }) {
  const queryClient = useQueryClient()
  const mutation = useMutation({
    mutationFn: () => dropCourse(sectionId),
    onSettled: () => Promise.all([
      queryClient.invalidateQueries({ queryKey: keys.enrollments }),
      queryClient.invalidateQueries({ queryKey: keys.openSections }),
      queryClient.invalidateQueries({ queryKey: keys.schedule }),
      queryClient.invalidateQueries({ queryKey: keys.attendance }),
    ]),
  })
  return (
    <div>
      {until && <span className="muted small">{t('course.dropUntil', { date: date(until) })} </span>}
      <ConfirmButton danger label={t('course.drop')} busy={mutation.isPending} question={t('course.dropQuestion')}
                     confirmLabel={t('course.drop')} onConfirm={() => mutation.mutate()} />
      {mutation.isError && <p className="error" role="alert">{mutation.error.message}</p>}
    </div>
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
            {sofar ? (
              // Part of the work is graded: lead with how they are doing on it. The total so far counts the rest
              // as 0, so it would read as failing mid-term; it comes second and without a letter.
              <>
                <div className="card stat">
                  <span className="muted">{t('course.soFar')}</span>
                  <span className="big">{num(g.gradedPercent ?? sofar.percent)}% {g.gradedLetter}</span>
                  <span className="muted small">{t('course.soFarNote', { weight: num(sofar.weight) })}</span>
                </div>
                <div className="card stat">
                  <span className="muted">{t('course.total')}</span>
                  <span className="big">{num(g.finalGrade)} / 100</span>
                  <span className="muted small">{t('course.totalNote')}</span>
                </div>
              </>
            ) : g.breakdown.some((b) => b.score !== null) ? (
              <div className="card stat">
                <span className="muted">{t('course.courseGrade')}</span>
                <span className="big">{num(g.finalGrade)} {g.letterGrade}</span>
                <span className="muted small">{t('course.gradeNote')}</span>
              </div>
            ) : (
              <div className="card stat">
                <span className="muted">{t('course.courseGrade')}</span>
                <span className="big">–</span>
                <span className="muted small">{t('course.noneGraded')}</span>
              </div>
            )}
          </div>
          <p className="muted small">{t('course.formula')}</p>
          {g.breakdown.length === 0 ? <p className="muted">{t('course.noAssessments')}</p> : (
            <table>
              <thead><tr><th>{t('col.assessment')}</th><th>{t('col.score')}</th><th>{t('col.weight')}</th><th>{t('col.adds')}</th><th>{t('col.status')}</th></tr></thead>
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
  if (enrollment.teachers.length === 0) return <p className="muted">{t('course.noTeacher')}</p>
  return (
    <div className="stack">
      {enrollment.teachers.map((x) => <RateTeacher key={x.id} teacher={x} sectionId={enrollment.courseSectionId} />)}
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
      {mutation.isSuccess ? <p className="ok-text" role="status">{t('course.rated')}</p> : (
        <form onSubmit={(e) => { e.preventDefault(); mutation.mutate() }}>
          <p className="muted small">{t('course.rateNote')}</p>
          <div className="stars" role="radiogroup" aria-label={t('course.rating')}>
            {[1, 2, 3, 4, 5].map((n) => (
              <button key={n} type="button" role="radio" aria-checked={rating === n} aria-label={t('course.ofFive', { n })}
                      className={n <= rating ? 'star on' : 'star'} onClick={() => setRating(n)}>★</button>
            ))}
          </div>
          <label>
            {t('course.comment')}
            <textarea rows={2} value={comment} maxLength={1000} onChange={(e) => setComment(e.target.value)} />
          </label>
          {mutation.isError && <p className="error" role="alert">{mutation.error.message}</p>}
          <button type="submit" disabled={rating === 0 || mutation.isPending}>
            {mutation.isPending ? t('form.saving') : t('course.sendRating')}
          </button>
        </form>
      )}
    </article>
  )
}
