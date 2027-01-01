import { Link } from 'react-router'
import { useTeacherSections } from '../../api/teacherApi'
import type { TeacherSection } from '../../api/teacherTypes'
import { QueryState } from '../../components/QueryState'
import { WeekView } from '../../components/WeekView'
import { time } from '../../lib/format'
import { t, tn } from '../../i18n'

const classesOf = (sections: TeacherSection[]) => sections
  .filter((s) => s.status !== 'CANCELLED')
  .flatMap((section) => section.classes.map((c) => ({
    ...c, section, semester: section.semester, semesterStart: section.semesterStart, semesterEnd: section.semesterEnd,
  })))

export function TeacherTimetablePage() {
  const query = useTeacherSections()
  return (
    <section>
      <h1>{t('menu.timetable')}</h1>
      <QueryState query={query} empty={(d) => classesOf(d).length === 0} emptyText={t('timetable.emptyTeacher')}>
        {(sections) => (
          <WeekView entries={classesOf(sections)} code={(e) => e.section.courseCode} card={({ section: s, ...c }) => (
            <Link to={`/sections/${s.courseSectionId}`} className="class-card">
              <span className="class-time">{time(c.startTime)}–{time(c.endTime)}</span>
              <strong>{s.courseCode}</strong> <span className="muted">{t('common.sectionCode', { code: s.sectionCode })}</span>
              <span>{s.courseName}</span>
              <span className="muted">{t('common.roomIn', { room: c.roomNumber, building: c.building })} · {tn('common.students', s.activeStudents)}</span>
            </Link>
          )} />
        )}
      </QueryState>
    </section>
  )
}
