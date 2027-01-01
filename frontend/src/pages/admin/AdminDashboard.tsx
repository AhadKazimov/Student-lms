import { GraduationCap, Layers, Users } from 'lucide-react'
import { Link } from 'react-router'
import { useAdminExams, useDashboard, useSemesters } from '../../api/adminApi'
import { useIsAdmin } from '../../auth/useAuth'
import { StatTile } from '../../components/StatTile'
import { UnreadNotice } from '../../components/UnreadNotice'
import { QueryState } from '../../components/QueryState'
import { isoDate, label } from '../../lib/format'
import { currentSemester } from '../../lib/semesters'
import { useNow } from '../../lib/useNow'
import { locale, t, tn } from '../../i18n'

export function AdminDashboard() {
  const today = isoDate(useNow())
  const semesters = useSemesters()
  const current = semesters.data ? currentSemester(semesters.data, today) : undefined
  // Counted on the server: the lists may be far too long to load here.
  const dash = useDashboard(current?.id ?? null, semesters.isSuccess)
  const isAdmin = useIsAdmin()
  const exams = useAdminExams(isAdmin)
  const d = dash.data
  const pending = (exams.data ?? []).filter((e) => e.status === 'PENDING')
  const more = (shown: number, all: number) => all > shown && (
    <li className="muted small">{t('adash.more', { n: all - shown })} · <Link to="/admin/sections">{t('adash.allSections')}</Link></li>
  )

  return (
    <section>
      <h1>{t('menu.dashboard')}</h1>
      <UnreadNotice />
      {!!d?.failedPrerequisiteCount && (
        <p className="notice">{tn('failed.notice', d.failedPrerequisiteCount)} <Link to="/admin/failed-prerequisites">{t('failed.review')}</Link></p>
      )}
      {!!d?.readyToGraduateCount && (
        <p className="notice">{tn('grad.notice', d.readyToGraduateCount)} <Link to="/admin/ready-to-graduate">{t('grad.review')}</Link></p>
      )}
      <div className="stats">
        <StatTile icon={GraduationCap} label={t('tab.students')} value={d ? d.activeStudents.toLocaleString(locale()) : '…'} to="/admin/users?role=STUDENT" />
        <StatTile icon={Users} label={t('tab.teachers')} value={d ? d.activeTeachers.toLocaleString(locale()) : '…'} to="/admin/users?role=TEACHER" />
        <StatTile icon={Layers} label={current ? t('adash.sectionsIn', { name: current.name }) : t('menu.sections')}
                  value={d ? d.sections.toLocaleString(locale()) : '…'} to="/admin/sections" />
      </div>
      <div className="grid-2">
        {isAdmin && (
          <div className="card">
            <h2>{t('adash.examsToReview')}</h2>
            <QueryState query={exams} empty={() => pending.length === 0} emptyText={t('adash.nothingWaiting')}>
              {() => (
                <ul className="rows">
                  {pending.map((e) => <li key={e.examId}>{e.courseCode}: {label(e.examType)}</li>)}
                  <li><Link to="/admin/exams">{t('adash.reviewThem')}</Link></li>
                </ul>
              )}
            </QueryState>
          </div>
        )}
        <div className="card">
          <h2>{t('adash.noTeacher')}</h2>
          <QueryState query={dash} empty={(x) => x.withoutTeacherCount === 0} emptyText={t('adash.allHaveTeacher')}>
            {(x) => (
              <ul className="rows">
                {x.withoutTeacher.map((s) => <li key={s.id}><Link to={`/admin/sections/${s.id}`}>{s.courseCode} {t('common.sectionCode', { code: s.sectionCode })}</Link></li>)}
                {more(x.withoutTeacher.length, x.withoutTeacherCount)}
              </ul>
            )}
          </QueryState>
        </div>
        <div className="card">
          <h2>{t('adash.nearlyFull')}</h2>
          <QueryState query={dash} empty={(x) => x.nearlyFullCount === 0} emptyText={t('adash.noneFull')}>
            {(x) => (
              <ul className="rows">
                {x.nearlyFull.map((s) => (
                  <li key={s.id}>
                    <Link to={`/admin/sections/${s.id}`}>{s.courseCode} {t('common.sectionCode', { code: s.sectionCode })}</Link>{' '}
                    <span className="chip warn">{t('adash.ofCapacity', { n: s.enrolled, capacity: s.capacity ?? '–' })}</span>
                  </li>
                ))}
                {more(x.nearlyFull.length, x.nearlyFullCount)}
              </ul>
            )}
          </QueryState>
        </div>
      </div>
    </section>
  )
}
