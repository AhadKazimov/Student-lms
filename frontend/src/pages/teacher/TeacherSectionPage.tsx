import { Link, useParams, useSearchParams } from 'react-router'
import { useTeacherSections } from '../../api/teacherApi'
import { QueryState } from '../../components/QueryState'
import { dateTime, label } from '../../lib/format'
import { AnnouncementsTab } from './AnnouncementsTab'
import { AssessmentsTab } from './AssessmentsTab'
import { AttendanceTab } from './AttendanceTab'
import { MaterialsTab } from './MaterialsTab'
import { StudentsTab } from './StudentsTab'
import { showActiveTab } from '../../lib/showActiveTab'
import { t } from '../../i18n'

const TABS = [
  { id: 'students', label: 'tab.students' },
  { id: 'assessments', label: 'tab.assessments' },
  { id: 'announcements', label: 'tab.announcements' },
  { id: 'materials', label: 'tab.materials' },
  { id: 'attendance', label: 'menu.attendance' },
] as const

export function TeacherSectionPage() {
  const sectionId = Number(useParams().sectionId)
  const [params, setParams] = useSearchParams()
  const tab = TABS.find((x) => x.id === params.get('tab'))?.id ?? 'students'
  const sections = useTeacherSections()

  return (
    <section>
      <p><Link to="/sections">← {t('menu.mySections')}</Link></p>
      <QueryState query={sections}>
        {(list) => {
          const s = list.find((x) => x.courseSectionId === sectionId)
          if (!s) return <p className="error" role="alert">{t('tsec.notYours')}</p>
          return (
            <>
              <h1>{s.courseCode}: {s.courseName}</h1>
              <p className="muted">
                {t('common.sectionCap', { code: s.sectionCode })} · {s.semester}
                {s.status && s.status !== 'ACTIVE' && <> · <strong>{label(s.status)}</strong></>}
              </p>
              {s.gradesSubmittedAt && (
                <p className="notice" role="note">
                  {t('tsec.locked', { when: dateTime(s.gradesSubmittedAt) })}
                </p>
              )}
              <div role="tablist" className="tabs">
                {TABS.map((x) => (
                  <button key={x.id} ref={tab === x.id ? showActiveTab : undefined} type="button" role="tab" aria-selected={tab === x.id}
                          className={tab === x.id ? 'tab active' : 'tab'}
                          onClick={() => setParams({ tab: x.id }, { replace: true })}>
                    {t(x.label)}
                  </button>
                ))}
              </div>
              <div role="tabpanel">
                {tab === 'students' && <StudentsTab sectionId={s.courseSectionId} locked={s.gradesSubmittedAt != null} />}
                {tab === 'assessments' && <AssessmentsTab sectionId={s.courseSectionId} />}
                {tab === 'announcements' && <AnnouncementsTab sectionId={s.courseSectionId} />}
                {tab === 'materials' && <MaterialsTab sectionId={s.courseSectionId} />}
                {tab === 'attendance' && <AttendanceTab section={s} />}
              </div>
            </>
          )
        }}
      </QueryState>
    </section>
  )
}
