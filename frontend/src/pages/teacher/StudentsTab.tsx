import { useMutation, useQueryClient } from '@tanstack/react-query'
import { calculateGrades, submitGrades, tkeys, useSectionStudents } from '../../api/teacherApi'
import { ConfirmButton } from '../../components/ConfirmButton'
import { QueryState } from '../../components/QueryState'
import { label, num } from '../../lib/format'
import { RetakesToGrade } from './RetakesToGrade'
import { t, tn } from '../../i18n'

export function StudentsTab({ sectionId, locked }: { sectionId: number; locked: boolean }) {
  const queryClient = useQueryClient()
  const students = useSectionStudents(sectionId)
  const calc = useMutation({
    mutationFn: () => calculateGrades(sectionId),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: tkeys.students(sectionId) }),
  })
  const submit = useMutation({
    mutationFn: () => submitGrades(sectionId),
    onSettled: () => {
      queryClient.invalidateQueries({ queryKey: tkeys.students(sectionId) })
      queryClient.invalidateQueries({ queryKey: tkeys.sections })
    },
  })

  return (
    <QueryState query={students} empty={(d) => d.length === 0} emptyText={t('students.empty')}>
      {(list) => (
        <>
          <div className="row-between">
            <p className="muted small">{tn('students.active', list.filter((s) => s.status === 'ACTIVE').length)}</p>
            {!locked && (
              <div className="row">
                <ConfirmButton label={t('students.calc')} busy={calc.isPending}
                               question={t('students.calcQuestion')}
                               confirmLabel={t('students.calcConfirm')} onConfirm={() => calc.mutate()} />
                <ConfirmButton label={t('students.submit')} busy={submit.isPending} solid
                               question={t('students.submitQuestion')}
                               confirmLabel={t('course.submit')} onConfirm={() => submit.mutate()} />
              </div>
            )}
          </div>
          {locked && <RetakesToGrade sectionId={sectionId} />}
          {calc.isError && <p className="error" role="alert">{calc.error.message}</p>}
          {submit.isError && <p className="error" role="alert">{submit.error.message}</p>}
          {submit.isSuccess && <p className="ok-text" role="status">{tn('students.submitted', submit.data.grades.length)}</p>}
          {calc.isSuccess && <p className="ok-text" role="status">{tn('students.saved', calc.data.length)}</p>}
          <table className="wide" aria-label={t('tab.students')}>
            <thead><tr><th>{t('col.student')}</th><th>{t('col.number')}</th><th>{t('login.email')}</th><th>{t('col.status')}</th><th>{t('students.absences')}</th><th>{t('course.soFar')}</th><th>{t('col.finalGrade')}</th></tr></thead>
            <tbody>
              {list.map((s) => (
                <tr key={s.enrollmentId} className={s.status !== 'ACTIVE' ? 'dim' : undefined}>
                  <td>{s.firstName} {s.lastName}</td>
                  <td>{s.universityNumber ?? '–'}</td>
                  <td><a href={`mailto:${s.email}`}>{s.email}</a></td>
                  <td><span className={`status status-${s.status.toLowerCase()}`}>{label(s.status)}</span></td>
                  <td className="nowrap">
                    {s.marked ? t('students.absentOf', { n: s.absent ?? 0, total: s.marked }) : '–'}
                    {s.overAbsenceLimit && <> <span className="chip bad">{t('students.overLimit')}</span></>}
                  </td>
                  <td className="nowrap">{s.gradeSoFar == null ? '–' : `${num(s.gradeSoFar)}% ${s.gradeSoFarLetter ?? ''}`}</td>
                  <td>{s.finalGrade == null ? '–' : <strong>{num(s.finalGrade)} {s.letterGrade}</strong>}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </>
      )}
    </QueryState>
  )
}
