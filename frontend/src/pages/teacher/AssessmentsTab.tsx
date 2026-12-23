import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router'
import { createAssessment, deleteAssessment, tkeys, updateAssessment, useSectionAssessments } from '../../api/teacherApi'
import type { AssessmentInput, AssessmentSummary } from '../../api/teacherTypes'
import { ConfirmButton } from '../../components/ConfirmButton'
import { QueryState } from '../../components/QueryState'
import { dateTime, label, num } from '../../lib/format'
import { AssessmentForm } from './AssessmentForm'
import { t } from '../../i18n'
import { Rich } from '../../i18n/rich'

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
                {t('tasks.weights', { total: num(total) })}
                {total !== 100 && ` · ${t('tasks.weightLeft', { left: num(d.weightLeft) })}`}
              </p>
              {editing === null && (
                <button type="button" onClick={() => { save.reset(); setEditing('new') }} disabled={d.weightLeft <= 0}
                        title={d.weightLeft <= 0 ? t('tasks.noWeight') : undefined}>
                  {t('tasks.new')}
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
            {d.assessments.length === 0 ? <p className="muted">{t('course.noAssessments')}</p> : (
              <div className="stack">
                {d.assessments.map((a) => (
                  <article key={a.assessmentId} className="card" aria-label={a.title}>
                    <div className="row-between">
                      <h3>{a.title} <span className="muted small">{label(a.type)}</span></h3>
                      <span className="small">
                        <Rich k="tasks.progress" values={{ submitted: <strong>{a.submitted}</strong>, total: d.activeStudents, graded: <strong>{a.graded + a.gradedWithoutWork}</strong> }} />
                      </span>
                    </div>
                    {a.description && <p>{a.description}</p>}
                    <p className="muted small">
                      {a.dueDate ? t('course.dueOn', { when: dateTime(a.dueDate) }) : t('course.noDueDate')} · {t('course.weight', { w: num(a.weight) })} · {t('course.outOf', { max: num(a.maxPoints) })}
                    </p>
                    <div className="row">
                      <Link to={`/grading/${a.assessmentId}`} className="btn-link">
                        {a.submitted > a.graded ? t('tasks.grade', { n: a.submitted - a.graded }) : a.submitted === 0 ? t('tasks.enterGrades') : t('tasks.viewWork')}
                      </Link>
                      <button type="button" className="link" onClick={() => { save.reset(); setEditing(a) }}>{t('common.edit')}</button>
                      {a.submitted + a.gradedWithoutWork === 0 ? (
                        <ConfirmButton label={t('common.delete')} danger question={t('common.deleteQ', { name: a.title })} confirmLabel={t('common.delete')}
                                       busy={remove.isPending} onConfirm={() => remove.mutate(a.assessmentId)} />
                      ) : <span className="muted small">{t('tasks.cantDelete')}</span>}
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
