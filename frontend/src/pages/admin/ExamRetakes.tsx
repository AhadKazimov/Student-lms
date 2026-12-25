import { admin, useExamRetakes, useWrite } from '../../api/adminApi'
import { useIsAdmin } from '../../auth/useAuth'
import { ConfirmButton } from '../../components/ConfirmButton'
import { SimpleForm } from '../../components/SimpleForm'
import { dateTime, num } from '../../lib/format'
import { t } from '../../i18n'

/** The section's exam retakes: staff can cancel one before it has a score; an admin can take a wrong score away. */
export function ExamRetakes({ sectionId }: { sectionId: number }) {
  const list = useExamRetakes(sectionId)
  const isAdmin = useIsAdmin()
  const remove = useWrite((v: { id: number; score: boolean }) => ({ method: 'DELETE', path: admin(`/enrollments/${v.id}/exam-retake${v.score ? '/score' : ''}`) }))
  if (list.isError) return <p className="error" role="alert">{list.error.message}</p>
  if (!list.data?.length) return null
  return (
    <>
      <h2>{t('retake.title')}</h2>
      {remove.isError && <p className="error" role="alert">{remove.error.message}</p>}
      <table className="wide" aria-label={t('retake.title')}>
        <thead><tr><th>{t('col.student')}</th><th>{t('retake.when')}</th><th>{t('col.score')}</th><th>{t('col.finalGrade')}</th><th><span className="sr-only">{t('col.actions')}</span></th></tr></thead>
        <tbody>
          {list.data.map((r) => (
            <tr key={r.enrollmentId}>
              <td>{r.studentName}</td>
              <td>{dateTime(r.examAt)}<div className="muted small">{r.place}</div></td>
              <td>{r.score == null ? t('retake.waiting') : `${num(r.score)} / ${num(r.maxPoints)}`}</td>
              <td>{num(r.finalGrade)} {r.letterGrade}
                {r.previousGrade != null && <div className="muted small">{t('retake.before', { grade: num(r.previousGrade), letter: r.previousLetter ?? '' })}</div>}</td>
              <td className="actions">
                {r.score == null ? (
                  <ConfirmButton label={t('retake.cancel')} about={r.studentName} danger question={t('retake.cancelQ', { name: r.studentName })}
                                 confirmLabel={t('retake.cancel')} busy={remove.isPending} onConfirm={() => remove.mutate({ id: r.enrollmentId, score: false })} />
                ) : isAdmin && (
                  <ConfirmButton label={t('retake.removeScore')} about={r.studentName} danger question={t('retake.removeScoreQ', { name: r.studentName })}
                                 confirmLabel={t('retake.removeScore')} busy={remove.isPending} onConfirm={() => remove.mutate({ id: r.enrollmentId, score: true })} />
                )}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </>
  )
}

/** The form opens above the list, maybe out of sight: focusing it also scrolls to it. */
const focusFirst = (el: HTMLElement | null) => el?.querySelector('input')?.focus()

/** For a student who failed: when and where they take the final exam again. */
export function AllowRetake({ enrollmentId, name, onClose }: { enrollmentId: number; name: string; onClose: () => void }) {
  const allow = useWrite((v: Record<string, string>) => ({ method: 'POST', path: admin(`/enrollments/${enrollmentId}/exam-retake`), body: { examAt: `${v.date}T${v.time}`, place: v.place.trim() } }))
  return (
    <div ref={focusFirst}>
    <SimpleForm title={t('retake.allowFor', { name })} submitLabel={t('retake.allow')} busy={allow.isPending} error={allow.error}
                fields={[
                  { name: 'date', label: t('retake.date'), type: 'date', required: true },
                  { name: 'time', label: t('retake.time'), type: 'time', required: true },
                  { name: 'place', label: t('retake.place'), required: true, maxLength: 100, wide: true, hint: t('retake.allowNote') },
                ]}
                onSubmit={(v) => allow.mutate(v, { onSuccess: onClose })} onCancel={onClose} />
    </div>
  )
}
