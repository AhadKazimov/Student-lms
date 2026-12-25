import { Link } from 'react-router'
import { admin, useFailedPrerequisites, useWrite } from '../../api/adminApi'
import { ConfirmButton } from '../../components/ConfirmButton'
import { Pager } from '../../components/Pager'
import { QueryState } from '../../components/QueryState'
import { usePage } from '../../lib/usePage'
import { t } from '../../i18n'

/** Students in a course who failed or left one it requires, usually after enrolling: drop them or let them stay. */
export function FailedPrerequisitesPage() {
  const [page, setPage] = usePage()
  const list = useFailedPrerequisites(page)
  const act = useWrite((v: { id: number; action: 'drop' | 'waive-prerequisites' }) => ({ method: 'POST', path: admin(`/enrollments/${v.id}/${v.action}`) }))
  return (
    <section>
      <h1>{t('failed.title')}</h1>
      <p className="muted small">{t('failed.about')}</p>
      {act.isError && <p className="error" role="alert">{act.error.message}</p>}
      <QueryState query={list} empty={(d) => d.total === 0} emptyText={t('failed.none')}>
        {({ items, total, size }) => (
          <>
            <table className="wide" aria-label={t('failed.title')}>
              <thead><tr><th>{t('col.student')}</th><th>{t('failed.enrolledIn')}</th><th>{t('failed.missing')}</th><th><span className="sr-only">{t('col.actions')}</span></th></tr></thead>
              <tbody>
                {items.map((e) => {
                  const about = `${e.studentName}, ${e.courseCode}`
                  return (
                    <tr key={e.enrollmentId}>
                      <td><Link to={`/admin/students/${e.studentId}`}>{e.studentName}</Link><div className="muted small">{e.email}</div></td>
                      <td><Link to={`/admin/sections/${e.courseSectionId}`}>{e.courseCode} {t('common.sectionCode', { code: e.sectionCode })}</Link>
                        <div className="muted small">{e.courseName} · {e.semester}</div></td>
                      <td>{e.missing.map((m) => (
                        <div key={m.courseCode}><strong>{m.courseCode}</strong> {m.courseName}{' '}
                          <span className="status status-absent">{m.letterGrade ? t('failed.grade', { grade: m.letterGrade }) : t('failed.notFinished')}</span></div>
                      ))}</td>
                      <td className="actions">
                        <ConfirmButton label={t('failed.stay')} about={about} question={t('failed.stayQ', { name: e.studentName, course: e.courseCode })}
                                       confirmLabel={t('failed.stay')} busy={act.isPending} onConfirm={() => act.mutate({ id: e.enrollmentId, action: 'waive-prerequisites' })} />
                        <ConfirmButton label={t('asp.drop')} about={about} danger question={t('failed.dropQ', { name: e.studentName, course: e.courseCode })}
                                       confirmLabel={t('asp.drop')} busy={act.isPending} onConfirm={() => act.mutate({ id: e.enrollmentId, action: 'drop' })} />
                      </td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
            <Pager page={page} size={size} total={total} shown={items.length} onPage={setPage} />
          </>
        )}
      </QueryState>
    </section>
  )
}
