import type { Transcript } from '../api/types'
import { label, num, shortDate } from '../lib/format'
import { useNow } from '../lib/useNow'
import { t } from '../i18n'
import { PrintButton, Signatures } from './Paper'

type Course = Transcript['courses'][number]

/** The courses come oldest semester first, so each semester's are together. */
function bySemester(courses: Course[]): { semester: string; courses: Course[] }[] {
  const groups: { semester: string; courses: Course[] }[] = []
  for (const c of courses) {
    const semester = c.semester ?? '–'
    if (groups.at(-1)?.semester !== semester) groups.push({ semester, courses: [] })
    groups.at(-1)!.courses.push(c)
  }
  return groups
}

/**
 * A transcript to print or save as PDF (the browser's print window offers both); the menu and buttons stay off the
 * paper. Staff get lines for a signature and stamp; a student's own copy says it is not official.
 */
export function PrintableTranscript({ transcript: tr, official }: { transcript: Transcript; official: boolean }) {
  const today = useNow()
  const earned = tr.courses.filter((c) => c.counted && c.letterGrade !== 'F').reduce((sum, c) => sum + (c.credits ?? 0), 0)
  return (
    <>
      <PrintButton />
      <article className="paper">
        {tr.universityName && <p className="paper-name">{tr.universityName}</p>}
        <h1>{t('tprint.title', { name: tr.studentName ?? '' })}</h1>
        <dl className="facts">
          <dt>{t('person.uniNumber')}</dt><dd>{tr.universityNumber ?? '–'}</dd>
          <dt>{t('person.specialization')}</dt><dd>{tr.specializationName ?? '–'}</dd>
          <dt>{t('field.department')}</dt><dd>{tr.departmentName ?? '–'}</dd>
          <dt>{t('person.admitted')}</dt><dd>{tr.admissionYear ?? '–'}</dd>
          <dt>{t('col.status')}</dt><dd>{label(tr.status ?? 'ACTIVE')}{tr.graduationYear != null && ` · ${tr.graduationYear}`}</dd>
          <dt>{t('tprint.issued')}</dt><dd>{shortDate(today)}</dd>
        </dl>
        {tr.courses.length === 0 ? <p className="muted">{t('transcript.empty')}</p> : (
          <table aria-label={t('menu.transcript')}>
            <thead><tr><th>{t('col.course')}</th><th>{t('col.credits')}</th><th>{t('col.grade')}</th><th>{t('col.letter')}</th></tr></thead>
            {bySemester(tr.courses).map((g) => (
              <tbody key={g.semester}>
                <tr className="paper-term"><th colSpan={4} scope="rowgroup">{g.semester}</th></tr>
                {g.courses.map((c) => (
                  <tr key={`${c.courseCode}-${c.sectionCode}`}>
                    <td><strong>{c.courseCode}</strong> {c.courseName}
                      {c.gradeBeforeRetake != null && <div className="muted small">{t('retake.onTranscript', { grade: num(c.gradeBeforeRetake), letter: c.letterBeforeRetake ?? '' })}</div>}
                      {!c.counted && <div className="muted small">{t('transcript.notCounted')}</div>}</td>
                    <td>{c.credits ?? '–'}</td><td>{num(c.finalGrade)}</td><td><strong>{c.letterGrade ?? '–'}</strong></td>
                  </tr>
                ))}
              </tbody>
            ))}
          </table>
        )}
        <div className="paper-end">
          <p>
            {t('tprint.earned')}: <strong>{earned}</strong>{' · '}
            {t('transcript.gpa')}: <strong>{tr.totalCreditsCompleted ? num(tr.cumulativeGpa) : '–'}</strong> / 4
          </p>
          <p className="muted small">{t('tprint.scale')}</p>
          {official ? <Signatures /> : <p className="small"><strong>{t('tprint.unofficial')}</strong></p>}
        </div>
      </article>
    </>
  )
}
