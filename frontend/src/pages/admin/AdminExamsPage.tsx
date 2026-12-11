import { useState } from 'react'
import { admin, useAdminExams, useTeachers, useWrite } from '../../api/adminApi'
import type { ExamPaper } from '../../api/teacherTypes'
import { ConfirmButton } from '../../components/ConfirmButton'
import { QueryState } from '../../components/QueryState'
import { label } from '../../lib/format'

export function AdminExamsPage() {
  const exams = useAdminExams()
  const teachers = useTeachers()
  const [all, setAll] = useState(false)
  const name = (id: number) => {
    const t = teachers.data?.find((x) => x.teacherId === id)
    return t ? `${t.firstName} ${t.lastName}` : `Teacher ${id}`
  }

  return (
    <section>
      <h1>Exam papers</h1>
      <div className="filters">
        <label className="inline"><input type="checkbox" checked={all} onChange={(e) => setAll(e.target.checked)} /> Show reviewed papers too</label>
      </div>
      <QueryState query={exams}>
        {(list) => {
          const shown = [...list].filter((e) => all || e.status === 'PENDING')
            .sort((a, b) => Number(b.status === 'PENDING') - Number(a.status === 'PENDING') || b.examId - a.examId)
          return shown.length === 0 ? <p className="muted">{all ? 'No exam papers yet.' : 'Nothing waiting for review.'}</p> : (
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
        <h3>{e.courseCode}: {label(e.examType)} <span className="muted small">from {teacher}</span></h3>
        <span className={`status exam-${e.status.toLowerCase()}`}>{label(e.status)}</span>
      </div>
      <p><a href={e.fileUrl} target="_blank" rel="noreferrer">Open the paper</a></p>
      {e.adminComment && <p className="muted">Comment: {e.adminComment}</p>}
      {e.status === 'PENDING' && (
        <>
          <div className="row">
            <ConfirmButton label="Approve" question="Approve this paper? This cannot be changed later." confirmLabel="Approve"
                           busy={review.isPending} onConfirm={() => review.mutate({ decision: 'APPROVED', comment: null })} />
            {!rejecting && <button type="button" className="link danger" onClick={() => setRejecting(true)}>Reject…</button>}
          </div>
          {rejecting && (
            <form className="stack" onSubmit={(ev) => { ev.preventDefault(); review.mutate({ decision: 'REJECTED', comment: comment.trim() }) }}>
              <label>What should the teacher change?
                <textarea rows={2} value={comment} onChange={(ev) => setComment(ev.target.value)} />
              </label>
              <div className="row">
                <button type="submit" className="danger-btn" disabled={!comment.trim() || review.isPending}>Reject with this comment</button>
                <button type="button" className="link" onClick={() => setRejecting(false)}>Cancel</button>
              </div>
            </form>
          )}
          {review.isError && <p className="error" role="alert">{review.error.message}</p>}
        </>
      )}
    </article>
  )
}
