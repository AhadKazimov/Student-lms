import { useMutation, useQueryClient } from '@tanstack/react-query'
import { calculateGrades, submitGrades, tkeys, useSectionStudents } from '../../api/teacherApi'
import { ConfirmButton } from '../../components/ConfirmButton'
import { QueryState } from '../../components/QueryState'
import { label, num, plural } from '../../lib/format'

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
    <QueryState query={students} empty={(d) => d.length === 0} emptyText="No students enrolled yet.">
      {(list) => (
        <>
          <div className="row-between">
            <p className="muted small">{plural(list.filter((s) => s.status === 'ACTIVE').length, 'active student')}</p>
            {!locked && (
              <div className="row">
                <ConfirmButton label="Calculate final grades" busy={calc.isPending}
                               question="Work out and save the final grade of every active student now? Students do not see it until you submit."
                               confirmLabel="Calculate" onConfirm={() => calc.mutate()} />
                <ConfirmButton label="Submit final grades" busy={submit.isPending}
                               question="Submit the final grades? They are calculated again, students see them on their transcripts, and the section is locked until an admin reopens it."
                               confirmLabel="Submit" onConfirm={() => submit.mutate()} />
              </div>
            )}
          </div>
          {calc.isError && <p className="error" role="alert">{calc.error.message}</p>}
          {submit.isError && <p className="error" role="alert">{submit.error.message}</p>}
          {submit.isSuccess && <p className="ok-text" role="status">Final grades submitted for {plural(submit.data.grades.length, 'student')}.</p>}
          {calc.isSuccess && <p className="ok-text" role="status">Final grades saved for {plural(calc.data.length, 'student')}.</p>}
          <table>
            <thead><tr><th>Student</th><th>Number</th><th>Email</th><th>Status</th><th>Final grade</th></tr></thead>
            <tbody>
              {list.map((s) => (
                <tr key={s.enrollmentId} className={s.status !== 'ACTIVE' ? 'dim' : undefined}>
                  <td>{s.firstName} {s.lastName}</td>
                  <td>{s.universityNumber ?? '–'}</td>
                  <td><a href={`mailto:${s.email}`}>{s.email}</a></td>
                  <td><span className={`status status-${s.status.toLowerCase()}`}>{label(s.status)}</span></td>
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
