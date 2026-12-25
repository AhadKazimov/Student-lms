import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useEffect, useId, useRef, useState, type FormEvent } from 'react'
import { Link, useParams, useSearchParams } from 'react-router'
import { dropCourse, rateTeacher, replaceWork, submitWork } from '../api/endpoints'
import { keys, useAnnouncements, useAssessments, useEnrollments, useGrade, useMaterials } from '../api/queries'
import type { MyAssessment, MyEnrollment, MySubmission, TeacherRef } from '../api/types'
import { AnnouncementText } from '../components/AnnouncementText'
import { ConfirmButton } from '../components/ConfirmButton'
import { FileList } from '../components/FileList'
import { FilePicker } from '../components/FilePicker'
import { FormError } from '../components/FormError'
import { QueryState } from '../components/QueryState'
import { RadioButtons } from '../components/RadioButtons'
import { Tabs } from '../components/Tabs'
import { date, dateTime, gradedSoFar, label, num, parseLocal } from '../lib/format'
import { fileSize } from '../lib/files'
import { named } from '../lib/named'
import { useNow } from '../lib/useNow'
import { useDraft } from '../lib/useDraft'
import { t } from '../i18n'

const TABS = [
  { id: 'assessments', label: 'tab.assessments' },
  { id: 'announcements', label: 'tab.announcements' },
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

  if (!Number.isInteger(sectionId)) return <p className="error" role="alert">{t('course.unknown')}</p>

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
            <Tabs tabs={TABS} active={tab} onChange={(id) => setParams({ tab: id }, { replace: true })}>
              {tab === 'assessments' && <AssessmentsTab sectionId={sectionId} canSubmit={enrollment.status === 'ACTIVE'} />}
              {tab === 'announcements' && <AnnouncementsTab sectionId={sectionId} />}
              {tab === 'materials' && <MaterialsTab sectionId={sectionId} />}
              {tab === 'grade' && <GradeTab sectionId={sectionId} />}
              {tab === 'teachers' && <TeachersTab enrollment={enrollment} />}
            </Tabs>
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
        <h2 className="sub">{a.title} <span className="muted small">{label(a.type)}</span></h2>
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
            {s.submittedAt ? t('course.submittedOn', { when: dateTime(s.submittedAt) }) : t('course.gradedWithoutWork')}
            {s.fileUrl && <> · <a href={s.fileUrl} target="_blank" rel="noreferrer">{t('course.yourFile')}</a></>}
          </p>
          {canSubmit && s.canChange && !pastDue ? <ChangeableWork a={a} work={s} sectionId={sectionId} /> : <WorkText work={s} />}
          {s.status === 'GRADED' && (
            <p><strong>{t('course.score', { score: num(s.score), max: num(a.maxPoints) })}</strong>{s.feedback && <> · “{s.feedback}”</>}</p>
          )}
        </div>
      ) : canSubmit && <SubmitForm a={a} sectionId={sectionId} pastDue={pastDue} />}
    </article>
  )
}

function WorkText({ work }: { work: MySubmission }) {
  return (
    <>
      <FileList files={work.files} />
      {work.textAnswer && <blockquote>{work.textAnswer}</blockquote>}
    </>
  )
}

/** Handed-in work the student may still replace: as it is, or as a form. */
function ChangeableWork({ a, work, sectionId }: { a: MyAssessment; work: MySubmission; sectionId: number }) {
  const [draft] = useDraft(`submit.${a.assessmentId}`)
  const [changing, setChanging] = useState(draft !== null)
  // The keyboard goes along: to the answer when the form opens, back to the button when it closes.
  const place = useRef<HTMLDivElement>(null)
  const was = useRef(changing)
  useEffect(() => {
    if (was.current !== changing) place.current?.querySelector<HTMLElement>(changing ? 'textarea' : 'button[data-change]')?.focus()
    was.current = changing
  }, [changing])
  return (
    <div ref={place}>{changing ? <SubmitForm a={a} work={work} sectionId={sectionId} pastDue={false} onClose={() => setChanging(false)} /> : <>
      <WorkText work={work} />
      <button type="button" data-change aria-label={named(t('course.changeWork'), a.title)} onClick={() => setChanging(true)}>{t('course.changeWork')}</button>
    </>}</div>
  )
}

/** Hands in work, or with `work` replaces it; onClose then goes back to showing it. */
function SubmitForm({ a, work, sectionId, pastDue, onClose }:
  { a: MyAssessment; work?: MySubmission; sectionId: number; pastDue: boolean; onClose?: () => void }) {
  const queryClient = useQueryClient()
  // What was typed before leaving the page: shown again, open, so it is not taken for handed in.
  // A browser cannot keep the chosen files themselves, only their names, to ask for them again.
  const [draft, keepDraft] = useDraft<{ text: string; link: string; files?: string[]; removed?: number[] }>(`submit.${a.assessmentId}`)
  const [open, setOpen] = useState(draft !== null || work !== undefined)
  const [text, setText] = useState(draft?.text ?? work?.textAnswer ?? '')
  const [link, setLink] = useState(draft?.link ?? work?.fileUrl ?? '')
  const [files, setFiles] = useState<File[]>([])
  const [lostFiles, setLostFiles] = useState(draft?.files ?? [])
  const [removed, setRemoved] = useState(draft?.removed ?? [])
  const attached = (work?.files ?? []).filter((f) => !removed.includes(f.id))
  const change = (part: { text?: string; link?: string; files?: File[]; removed?: number[] }) => {
    const next = { text, link, files, removed, ...part }
    setRemoved(next.removed)
    setText(next.text)
    setLink(next.link)
    setFiles(next.files)
    const names = next.files.length > 0 ? next.files.map((f) => f.name) : lostFiles
    keepDraft(work || next.text || next.link || names.length > 0
      ? { text: next.text, link: next.link, files: names, removed: next.removed } : null)
  }
  const mutation = useMutation({
    mutationFn: () => {
      const answer = { textAnswer: text.trim() || undefined, fileUrl: link.trim() || undefined }
      return work ? replaceWork(work.submissionId, answer, files, work.files.map((f) => f.id).filter((id) => removed.includes(id)), work.version)
        : submitWork(a.assessmentId, answer, files)
    },
    onSuccess: async () => {
      keepDraft(null)
      await refresh()
      onClose?.()
    },
  })
  const refresh = () => queryClient.invalidateQueries({ queryKey: keys.assessments(sectionId) })
  const problemId = useId()
  const linkInvalid = link.trim() !== '' && !/^https?:\/\/\S+$/i.test(link.trim())

  if (!open) {
    return <button type="button" onClick={() => setOpen(true)}>{t(text || link || files.length > 0 ? 'course.continueDraft' : 'course.submitWork')}</button>
  }
  function onSubmit(e: FormEvent) {
    e.preventDefault()
    mutation.mutate()
  }
  return (
    <form className="submit-form" onSubmit={onSubmit} aria-label={named(t(work ? 'course.changeWork' : 'course.submitWork'), a.title)}>
      <p className="muted small">
        {work ? t('course.changeNote') : <>
          {t('course.submitHow')} {t(pastDue ? 'course.noChangeLate' : a.dueDate ? 'course.changeUntilDue' : 'course.changeUntilGraded')}
        </>}
      </p>
      {draft && <p className="notice" role="status">{t('course.draftKept')}</p>}
      {pastDue && <p className="notice">{t('course.willBeLate')}</p>}
      <label>
        {t('course.answer')}
        <textarea rows={4} maxLength={100_000} value={text} onChange={(e) => change({ text: e.target.value })} />
      </label>
      {attached.length > 0 && (
        <div>
          <strong>{t('files.attached')}</strong>
          <ul className="files" aria-label={t('files.attached')}>
            {attached.map((f) => (
              <li key={f.id}>
                {f.name} <span className="muted small">{fileSize(f.size)}</span>{' '}
                <button type="button" className="link" disabled={mutation.isPending} aria-label={t('files.removeName', { name: f.name })}
                        onClick={() => change({ removed: [...removed, f.id] })}>{t('files.remove')}</button>
              </li>
            ))}
          </ul>
        </div>
      )}
      {removed.length > 0 && <p className="notice small" role="status">{t('files.removedOnSave')}</p>}
      <FilePicker files={files} taken={attached.length} disabled={mutation.isPending} onChange={(next) => { setLostFiles([]); change({ files: next }) }} />
      {lostFiles.length > 0 && <p className="notice" role="status">{t('files.chooseAgain', { names: lostFiles.join(', ') })}</p>}
      <label>
        {t('course.fileLink')}
        <input type="url" placeholder="https://…" value={link} aria-invalid={linkInvalid} aria-describedby={linkInvalid ? problemId : undefined}
               onChange={(e) => change({ link: e.target.value })} />
      </label>
      {linkInvalid && <p id={problemId} className="error" role="alert">{t('course.linkInvalid')}</p>}
      <FormError error={mutation.error} onReload={() => void refresh()} />
      <div className="row">
        <button type="submit" disabled={mutation.isPending || linkInvalid || (!text.trim() && !link.trim() && files.length === 0 && attached.length === 0)}>
          {work ? t(mutation.isPending ? 'form.saving' : 'common.saveChanges') : t(mutation.isPending ? 'course.submitting' : 'course.submit')}
        </button>
        <button type="button" className="link" onClick={() => { if (onClose) { keepDraft(null); onClose() } else setOpen(false) }}>{t('common.cancel')}</button>
      </div>
    </form>
  )
}

// ---------- materials ----------

function AnnouncementsTab({ sectionId }: { sectionId: number }) {
  const query = useAnnouncements(sectionId)
  return (
    <QueryState query={query} empty={(d) => d.length === 0} emptyText={t('course.noAnnouncements')}>
      {(list) => <div className="stack">{list.map((a) => <AnnouncementText key={a.announcementId} a={a} />)}</div>}
    </QueryState>
  )
}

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
              <FileList files={m.files} />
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
      queryClient.invalidateQueries({ queryKey: keys.openSemesters }),
      queryClient.invalidateQueries({ queryKey: keys.studyPlan }),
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
            <table aria-label={t('course.courseGrade')}>
              <thead><tr><th>{t('col.assessment')}</th><th>{t('col.score')}</th><th>{t('col.weight')}</th><th>{t('col.adds')}</th><th>{t('col.status')}</th></tr></thead>
              <tbody>
                {g.breakdown.map((b, i) => (
                  <tr key={i}>
                    <td>{b.title} <span className="muted small">{label(b.type)}</span>{b.retake && <> <span className="chip">{t('retake.chip')}</span></>}</td>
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
      <h2 className="sub">{teacher.name}</h2>
      {mutation.isSuccess ? <p className="ok-text" role="status">{t('course.rated')}</p> : (
        <form onSubmit={(e) => { e.preventDefault(); mutation.mutate() }}>
          <p className="muted small">{t('course.rateNote')}</p>
          <RadioButtons label={t('course.rating')} className="stars" value={rating || null} onChange={setRating}
                        options={[1, 2, 3, 4, 5].map((n) => ({
                          value: n, text: n <= rating ? '★' : '☆', label: t('course.ofFive', { n }), className: n <= rating ? 'star on' : 'star',
                        }))} />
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
