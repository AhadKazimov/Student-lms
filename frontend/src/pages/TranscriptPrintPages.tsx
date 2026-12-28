import { useParams } from 'react-router'
import { useStudentTranscript } from '../api/adminApi'
import { useTranscript } from '../api/queries'
import { BackLink } from '../components/BackLink'
import { PrintableTranscript } from '../components/PrintableTranscript'
import { QueryState } from '../components/QueryState'
import { t } from '../i18n'

/** A student's own copy. */
export function MyTranscriptPrintPage() {
  return (
    <section>
      <div className="no-print"><BackLink to="/transcript">{t('menu.transcript')}</BackLink></div>
      <QueryState query={useTranscript()}>{(tr) => <PrintableTranscript transcript={tr} official={false} />}</QueryState>
    </section>
  )
}

/** Staff print it for a student, to sign and stamp. */
export function StudentTranscriptPrintPage() {
  const id = Number(useParams().studentId)
  const transcript = useStudentTranscript(id)
  return (
    <section>
      <div className="no-print"><BackLink to={`/admin/students/${id}`}>{transcript.data?.studentName ?? t('col.student')}</BackLink></div>
      <QueryState query={transcript}>{(tr) => <PrintableTranscript transcript={tr} official />}</QueryState>
    </section>
  )
}
