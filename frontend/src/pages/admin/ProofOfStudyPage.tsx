import { useParams } from 'react-router'
import { useStudent } from '../../api/adminApi'
import { BackLink } from '../../components/BackLink'
import { PrintButton, Signatures } from '../../components/Paper'
import { QueryState } from '../../components/QueryState'
import { label, shortDate } from '../../lib/format'
import { isEnrolledStatus } from '../../lib/studentStatus'
import { studyYear } from '../../lib/termName'
import { useNow } from '../../lib/useNow'
import { t } from '../../i18n'

/** A one-page letter that somebody studies here, for staff to print, sign and stamp. Only for current students. */
export function ProofOfStudyPage() {
  const id = Number(useParams().studentId)
  const student = useStudent(id)
  const today = useNow()
  return (
    <section>
      <div className="no-print">
        <BackLink to={`/admin/students/${id}`}>{student.data ? `${student.data.firstName} ${student.data.lastName}` : t('col.student')}</BackLink>
      </div>
      <QueryState query={student}>
        {(s) => {
          const name = `${s.firstName} ${s.lastName}`
          if (s.studentAccount === false) {
            return <><h1>{t('proof.open')}</h1><p className="notice">{t('person.notStudent')}</p></>
          }
          if (!isEnrolledStatus(s.status)) {
            return <><h1>{t('proof.open')}</h1><p className="notice">{t('proof.notStudying', { status: label(s.status ?? '') })}</p></>
          }
          return (
            <>
              <PrintButton />
              <article className="paper">
                {s.universityName && <p className="paper-name">{s.universityName}</p>}
                <h1>{t('proof.title', { name })}</h1>
                <p>{t('proof.text')}</p>
                <dl className="facts">
                  <dt>{t('proof.name')}</dt><dd><strong>{name}</strong></dd>
                  <dt>{t('person.uniNumber')}</dt><dd>{s.universityNumber ?? '–'}</dd>
                  <dt>{t('person.specialization')}</dt><dd>{s.specializationName ?? '–'}</dd>
                  <dt>{t('field.department')}</dt><dd>{s.departmentName ?? '–'}</dd>
                  <dt>{t('person.admitted')}</dt><dd>{s.admissionYear ?? '–'}</dd>
                  {s.yearOfStudy != null && <><dt>{t('proof.year')}</dt><dd>{studyYear(s.yearOfStudy)}</dd></>}
                  <dt>{t('col.status')}</dt><dd>{label(s.status ?? 'ACTIVE')}</dd>
                  <dt>{t('tprint.issued')}</dt><dd>{shortDate(today)}</dd>
                </dl>
                <p>{t('proof.purpose')}</p>
                <Signatures />
              </article>
            </>
          )
        }}
      </QueryState>
    </section>
  )
}
