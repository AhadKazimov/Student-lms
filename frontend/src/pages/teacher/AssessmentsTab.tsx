import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router'
import { createAssessment, deleteAssessment, tkeys, updateAssessment, useSectionAssessments } from '../../api/teacherApi'
import type { AssessmentInput, AssessmentSummary } from '../../api/teacherTypes'
import { ConfirmButton } from '../../components/ConfirmButton'
import { QueryState } from '../../components/QueryState'
import { dateTime, label, num } from '../../lib/format'
import { AssessmentForm } from './AssessmentForm'

export function AssessmentsTab({ sectionId }: { sectionId: number }) {
  const queryClient = useQueryClient()
  const query = useSectionAssessments(sectionId)
  const [editing, setEditing] = useState<AssessmentSummary | 'new' | null>(null)
  const refresh = () => queryClient.invalidateQueries({ queryKey: tkeys.assessments(sectionId) })

  const save = useMutation({
    mutationFn: (a: AssessmentInput) => editing && editing !== 'new'
      ? updateAssessment(editing.assessmentId, a, editing.version) : createAssessment(sectionId, a),
    onSuccess: async () => { await refresh(); setEditing(null) },
    onError: () => refresh(),
  })
  const remove = useMutation({ mutationFn: deleteAssessment, onSuccess: refresh })

  return (
    <QueryState query={query}>
      {(d) => {
        const total = Number(d.totalWeight)
        return (
          <>
            <div className="row-between">
              <p className={total === 100 ? 'muted small' : 'notice small'}>
                Weights add up to {num(total)}%
                {total !== 100 && ` · ${num(d.weightLeft)}% left. Final grades can only be calculated at exactly 100%.`}
              </p>
              {editing === null && (
                <button type="button" onClick={() => { save.reset(); setEditing('new') }} disabled={d.weightLeft <= 0}
                        title={d.weightLeft <= 0 ? 'No weight left: lower another assessment first' : undefined}>
                  New assessment
                </button>
              )}
            </div>
            {editing !== null && (
              <AssessmentForm
                key={editing === 'new' ? 'new' : editing.assessmentId}
                initial={editing === 'new' ? undefined : editing}
                maxWeight={Number(d.weightLeft) + (editing === 'new' ? 0 : Number(editing.weight))}
                busy={save.isPending}
                error={save.error}
                onReload={editing === 'new' ? undefined
                  : () => setEditing(d.assessments.find((x) => x.assessmentId === editing.assessmentId) ?? editing)}
                onSubmit={(a) => save.mutate(a)}
                onCancel={() => setEditing(null)} />
            )}
            {remove.isError && <p className="error" role="alert">{remove.error.message}</p>}
            {d.assessments.length === 0 ? <p className="muted">No assessments yet.</p> : (
              <div className="stack">
                {d.assessments.map((a) => (
                  <article key={a.assessmentId} className="card" aria-label={a.title}>
                    <div className="row-between">
                      <h3>{a.title} <span className="muted small">{label(a.type)}</span></h3>
                      <span className="small">
                        <strong>{a.submitted}</strong> of {d.activeStudents} submitted · <strong>{a.graded}</strong> graded
                      </span>
                    </div>
                    {a.description && <p>{a.description}</p>}
                    <p className="muted small">
                      {a.dueDate ? `Due ${dateTime(a.dueDate)}` : 'No due date'} · weight {num(a.weight)}% · out of {num(a.maxPoints)}
                    </p>
                    <div className="row">
                      <Link to={`/grading/${a.assessmentId}`} className="btn-link">
                        {a.submitted > a.graded ? `Grade (${a.submitted - a.graded} waiting)` : 'View work'}
                      </Link>
                      <button type="button" className="link" onClick={() => { save.reset(); setEditing(a) }}>Edit</button>
                      {a.submitted === 0 ? (
                        <ConfirmButton label="Delete" danger question={`Delete “${a.title}”?`} confirmLabel="Delete"
                                       busy={remove.isPending} onConfirm={() => remove.mutate(a.assessmentId)} />
                      ) : <span className="muted small">Can't be deleted: work was submitted</span>}
                    </div>
                  </article>
                ))}
              </div>
            )}
          </>
        )
      }}
    </QueryState>
  )
}
