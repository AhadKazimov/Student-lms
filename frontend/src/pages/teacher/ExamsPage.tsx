import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { submitExam, tkeys, useExams, useTeacherSections } from '../../api/teacherApi'
import { QueryState } from '../../components/QueryState'
import { label } from '../../lib/format'

const EXAM_TYPES = ['MIDTERM', 'FINAL', 'MAKEUP', 'QUIZ']

export function ExamsPage() {
  const exams = useExams()
  return (
    <section>
      <h1>Exam papers</h1>
      <p className="muted">Send an exam paper to the admins for review before you use it. Rejected papers come back with a comment.</p>
      <SendForm />
      <h2>Sent papers</h2>
      <QueryState query={exams} empty={(d) => d.length === 0} emptyText="You have not sent any exam papers yet.">
        {(list) => (
          <table>
            <thead><tr><th>Course</th><th>Type</th><th>Paper</th><th>Status</th><th>Admin's comment</th></tr></thead>
            <tbody>
              {[...list].sort((a, b) => b.examId - a.examId).map((e) => (
                <tr key={e.examId}>
                  <td>{e.courseCode}</td>
                  <td>{label(e.examType)}</td>
                  <td><a href={e.fileUrl} target="_blank" rel="noreferrer">Open</a></td>
                  <td><span className={`status exam-${e.status.toLowerCase()}`}>{label(e.status)}</span></td>
                  <td>{e.adminComment ?? ''}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </QueryState>
    </section>
  )
}

function SendForm() {
  const queryClient = useQueryClient()
  const sections = useTeacherSections()
  const [sectionId, setSectionId] = useState('')
  const [type, setType] = useState('MIDTERM')
  const [link, setLink] = useState('')
  const mutation = useMutation({
    mutationFn: () => submitExam(Number(sectionId), type, link),
    onSuccess: async () => { setLink(''); await queryClient.invalidateQueries({ queryKey: tkeys.exams }) },
  })
  const badLink = link.trim() !== '' && !/^https?:\/\/\S+$/i.test(link.trim())

  function submit(e: FormEvent) {
    e.preventDefault()
    mutation.mutate()
  }

  return (
    <form className="card form-grid" onSubmit={submit} aria-label="Send an exam paper">
      <label>
        Section
        <select value={sectionId} onChange={(e) => { mutation.reset(); setSectionId(e.target.value) }}>
          <option value="">Choose…</option>
          {(sections.data ?? []).map((s) => (
            <option key={s.courseSectionId} value={s.courseSectionId}>{s.courseCode} section {s.sectionCode} ({s.semester})</option>
          ))}
        </select>
      </label>
      <label>
        Type
        <select value={type} onChange={(e) => setType(e.target.value)}>
          {EXAM_TYPES.map((t) => <option key={t} value={t}>{label(t)}</option>)}
        </select>
      </label>
      <label className="span-2">
        Link to the paper
        <input type="url" placeholder="https://…" value={link} onChange={(e) => { mutation.reset(); setLink(e.target.value) }} />
      </label>
      {badLink && <p className="error span-2">The link must start with http:// or https://</p>}
      {mutation.isError && <p className="error span-2" role="alert">{mutation.error.message}</p>}
      {mutation.isSuccess && <p className="ok-text span-2" role="status">Sent for review.</p>}
      <div className="span-2">
        <button type="submit" disabled={!sectionId || !link.trim() || badLink || mutation.isPending}>
          {mutation.isPending ? 'Sending…' : 'Send for review'}
        </button>
      </div>
    </form>
  )
}
