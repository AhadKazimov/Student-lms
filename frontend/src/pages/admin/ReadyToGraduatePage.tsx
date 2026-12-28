import { Link } from 'react-router'
import { admin, useReadyToGraduate, useWrite } from '../../api/adminApi'
import { ConfirmButton } from '../../components/ConfirmButton'
import { Pager } from '../../components/Pager'
import { QueryState } from '../../components/QueryState'
import { usePage } from '../../lib/usePage'
import { t } from '../../i18n'

/** Students who passed everything in their study plan: check them and mark them as graduated. */
export function ReadyToGraduatePage() {
  const [page, setPage] = usePage()
  const list = useReadyToGraduate(page)
  const graduate = useWrite((id: number) => ({ method: 'POST', path: admin(`/students/${id}/status`), body: { status: 'GRADUATED' } }))
  return (
    <section>
      <h1>{t('grad.title')}</h1>
      <p className="muted small">{t('grad.about')}</p>
      {graduate.isError && <p className="error" role="alert">{graduate.error.message}</p>}
      <QueryState query={list} empty={(d) => d.total === 0} emptyText={t('grad.none')}>
        {({ items, total, size }) => (
          <>
            <table className="wide" aria-label={t('grad.title')}>
              <thead><tr><th>{t('col.student')}</th><th>{t('person.specialization')}</th><th>{t('person.admitted')}</th><th>{t('col.credits')}</th><th><span className="sr-only">{t('col.actions')}</span></th></tr></thead>
              <tbody>
                {items.map((s) => (
                  <tr key={s.studentId}>
                    <td><Link to={`/admin/students/${s.studentId}`}>{s.studentName}</Link><div className="muted small">{s.email}</div></td>
                    <td>{s.specializationName}</td><td>{s.admissionYear ?? '–'}</td><td>{s.credits}</td>
                    <td className="actions">
                      {/* The server refuses while a course is unfinished, so say so instead of offering the button. */}
                      {s.unfinished > 0 ? <span className="muted small">{t('grad.unfinished', { n: s.unfinished })}</span> : (
                        <ConfirmButton label={t('grad.mark')} about={s.studentName} question={t('grad.markQ', { name: s.studentName })}
                                       confirmLabel={t('grad.mark')} busy={graduate.isPending} onConfirm={() => graduate.mutate(s.studentId)} />
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
            <Pager page={page} size={size} total={total} shown={items.length} onPage={setPage} />
          </>
        )}
      </QueryState>
    </section>
  )
}
