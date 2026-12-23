import { useState } from 'react'
import { admin, useAdminExams, useTeachers, useWrite } from '../../api/adminApi'
import type { ExamPaper } from '../../api/teacherTypes'
import { ConfirmButton } from '../../components/ConfirmButton'
import { FileList } from '../../components/FileList'
import { QueryState } from '../../components/QueryState'
import { label } from '../../lib/format'
import { named } from '../../lib/named'
import { t } from '../../i18n'

export function AdminExamsPage() {
  const exams = useAdminExams()
  const teachers = useTeachers()
  const [all, setAll] = useState(false)
  const name = (id: number) => {
    const found = teachers.data?.find((x) => x.teacherId === id)
    return found ? `${found.firstName} ${found.lastName}` : t('aexams.teacherN', { id })
  }

  return (
    <section>
      <h1>{t('menu.examPapers')}</h1>
      <div className="filters">
        <label className="inline"><input type="checkbox" checked={all} onChange={(e) => setAll(e.target.checked)} /> {t('aexams.showReviewed')}</label>
      </div>
      <QueryState query={exams}>
        {(list) => {
          const shown = [...list].filter((e) => all || e.status === 'PENDING')
            .sort((a, b) => Number(b.status === 'PENDING') - Number(a.status === 'PENDING') || b.examId - a.examId)
          return shown.length === 0 ? <p className="muted">{all ? t('aexams.none') : t('aexams.nothingWaiting')}</p> : (
            <div className="stack">{shown.map((e) => <Paper key={e.examId} e={e} teacher={name(e.teacherId)} />)}</div>
          )
        }}
      </QueryState>
    </section>
  )
}

function Paper({ e, teacher }: { e: ExamPaper; teacher: string }) {
  const [rejecting, setRejecting] = useState(false)
  const [comment, setComment] = useState('')
  const review = useWrite((v: { decision: 'APPROVED' | 'REJECTED'; comment: string | null }) =>
    ({ method: 'POST', path: admin(`/exams/${e.examId}/review`), body: v }))

  return (
    <article className="card" aria-label={`${e.courseCode} ${label(e.examType)}`}>
      <div className="row-between">
        <h2 className="sub">{e.courseCode}: {label(e.examType)} <span className="muted small">{t('aexams.from', { name: teacher })}</span></h2>
        <span className={`status exam-${e.status.toLowerCase()}`}>{label(e.status)}</span>
      </div>
      {e.fileUrl && <p><a href={e.fileUrl} target="_blank" rel="noreferrer">{t('aexams.openPaper')}</a></p>}
      <FileList files={e.files} />
      {e.adminComment && <p className="muted">{t('aexams.comment', { text: e.adminComment })}</p>}
      {e.status === 'PENDING' && (
        <>
          <div className="row">
            <ConfirmButton label={t('aexams.approve')} about={`${e.courseCode} ${label(e.examType)}`} question={t('aexams.approveQ')} confirmLabel={t('aexams.approve')}
                           busy={review.isPending} onConfirm={() => review.mutate({ decision: 'APPROVED', comment: null })} />
            {!rejecting && <button type="button" className="link danger" aria-label={named(t('aexams.reject'), `${e.courseCode} ${label(e.examType)}`)}
                                   onClick={() => setRejecting(true)}>{t('aexams.reject')}</button>}
          </div>
          {rejecting && (
            <form className="stack" onSubmit={(ev) => { ev.preventDefault(); review.mutate({ decision: 'REJECTED', comment: comment.trim() }) }}>
              <label>{t('aexams.whatChange')}
                <textarea rows={2} maxLength={10_000} value={comment} onChange={(ev) => setComment(ev.target.value)} />
              </label>
              <div className="row">
                <button type="submit" className="danger-btn" disabled={!comment.trim() || review.isPending}>{t('aexams.rejectWith')}</button>
                <button type="button" className="link" onClick={() => setRejecting(false)}>{t('common.cancel')}</button>
              </div>
            </form>
          )}
          {review.isError && <p className="error" role="alert">{review.error.message}</p>}
        </>
      )}
    </article>
  )
}
