import { Link } from 'react-router'
import { useTeacherSections } from '../../api/teacherApi'
import { CourseCover } from '../../components/CourseCover'
import { QueryState } from '../../components/QueryState'
import { dayName, label, time } from '../../lib/format'
import { t, tn } from '../../i18n'

export function TeacherSectionsPage() {
  const query = useTeacherSections()
  return (
    <section>
      <h1>{t('menu.mySections')}</h1>
      <QueryState query={query} empty={(d) => d.length === 0} emptyText={t('tsec.empty')}>
        {(list) => [...new Set(list.map((s) => s.semester))].map((sem) => (
          <div key={sem}>
            <h2>{sem}</h2>
            <div className="cards">
              {list.filter((s) => s.semester === sem).map((s) => (
                <Link key={s.courseSectionId} to={`/sections/${s.courseSectionId}`}
                      className={`card course-card${s.status === 'CANCELLED' ? ' dim' : ''}`}>
                  <CourseCover code={s.courseCode} />
                  <div className="row-between">
                    <strong>{s.courseCode} <span className="muted">{t('common.sectionCode', { code: s.sectionCode })}</span></strong>
                    {s.status && <span className={`status status-${s.status.toLowerCase()}`}>{label(s.status)}</span>}
                  </div>
                  <span>{s.courseName}</span>
                  <span className="muted small">
                    {s.capacity != null ? t('tsec.studentsOf', { n: s.activeStudents, capacity: s.capacity }) : tn('common.students', s.activeStudents)}
                    {s.myRole && <> · {t('tsec.myRole', { role: label(s.myRole) })}</>}
                  </span>
                  {s.classes.map((c) => (
                    <span key={c.scheduleId} className="small">
                      {dayName(c.dayOfWeek)} {time(c.startTime)}–{time(c.endTime)}, {t('common.room', { room: c.roomNumber })}
                    </span>
                  ))}
                </Link>
              ))}
            </div>
          </div>
        ))}
      </QueryState>
    </section>
  )
}
