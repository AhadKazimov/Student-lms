import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useId, useState, type FormEvent } from 'react'
import { submitExam, tkeys, useExams, useTeacherSections } from '../../api/teacherApi'
import { FileList } from '../../components/FileList'
import { FilePicker } from '../../components/FilePicker'
import { QueryState } from '../../components/QueryState'
import { label } from '../../lib/format'
import { t } from '../../i18n'

const EXAM_TYPES = ['MIDTERM', 'FINAL', 'MAKEUP', 'QUIZ']

export function ExamsPage() {
  const exams = useExams()
  return (
    <section>
      <h1>{t('menu.examPapers')}</h1>
      <p className="muted">{t('exams.intro')}</p>
      <SendForm />
      <h2>{t('exams.sent')}</h2>
      <QueryState query={exams} empty={(d) => d.length === 0} emptyText={t('exams.empty')}>
        {(list) => (
          <table aria-label={t('exams.sent')}>
            <thead><tr><th>{t('col.course')}</th><th>{t('field.type')}</th><th>{t('col.paper')}</th><th>{t('col.status')}</th><th>{t('col.adminComment')}</th></tr></thead>
            <tbody>
              {[...list].sort((a, b) => b.examId - a.examId).map((e) => (
                <tr key={e.examId}>
                  <td>{e.courseCode}</td>
                  <td>{label(e.examType)}</td>
                  <td>
                    {e.fileUrl && <a href={e.fileUrl} target="_blank" rel="noreferrer">{t('common.open')}</a>}
                    <FileList files={e.files} />
                  </td>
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
  const [files, setFiles] = useState<File[]>([])
  const mutation = useMutation({
    mutationFn: () => submitExam(Number(sectionId), type, link, files),
    onSuccess: async () => { setLink(''); setFiles([]); await queryClient.invalidateQueries({ queryKey: tkeys.exams }) },
  })
  const problemId = useId()
  const badLink = link.trim() !== '' && !/^https?:\/\/\S+$/i.test(link.trim())

  function submit(e: FormEvent) {
    e.preventDefault()
    mutation.mutate()
  }

  return (
    <form className="card form-grid" onSubmit={submit} aria-label={t('exams.sendTitle')}>
      <label>
        {t('col.section')}
        <select value={sectionId} onChange={(e) => { mutation.reset(); setSectionId(e.target.value) }}>
          <option value="">{t('form.choose')}</option>
          {(sections.data ?? []).map((s) => (
            <option key={s.courseSectionId} value={s.courseSectionId}>{s.courseCode} {t('common.sectionCode', { code: s.sectionCode })} ({s.semester})</option>
          ))}
        </select>
      </label>
      <label>
        {t('field.type')}
        <select value={type} onChange={(e) => setType(e.target.value)}>
          {EXAM_TYPES.map((x) => <option key={x} value={x}>{label(x)}</option>)}
        </select>
      </label>
      <div className="span-2">
        <FilePicker files={files} disabled={mutation.isPending} onChange={(next) => { mutation.reset(); setFiles(next) }} />
      </div>
      <label className="span-2">
        {t('exams.link')}
        <input type="url" placeholder="https://…" value={link} aria-invalid={badLink} aria-describedby={badLink ? problemId : undefined}
               onChange={(e) => { mutation.reset(); setLink(e.target.value) }} />
      </label>
      {badLink && <p id={problemId} className="error span-2" role="alert">{t('course.linkInvalid')}</p>}
      {mutation.isError && <p className="error span-2" role="alert">{mutation.error.message}</p>}
      {mutation.isSuccess && <p className="ok-text span-2" role="status">{t('exams.sentOk')}</p>}
      <div className="span-2">
        <button type="submit" disabled={!sectionId || (!link.trim() && files.length === 0) || badLink || mutation.isPending}>
          {mutation.isPending ? t('exams.sending') : t('exams.send')}
        </button>
      </div>
    </form>
  )
}
