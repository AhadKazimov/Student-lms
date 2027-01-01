import { Link } from 'react-router'
import { useEnrollments } from '../api/queries'
import type { MyEnrollment } from '../api/types'
import { CourseCover } from '../components/CourseCover'
import { QueryState } from '../components/QueryState'
import { label, num } from '../lib/format'
import { t, tn } from '../i18n'

export function CoursesPage() {
  const query = useEnrollments()
  return (
    <section>
      <div className="row-between">
        <h1>{t('menu.myCourses')}</h1>
        <Link to="/enroll">{t('courses.findSection')}</Link>
      </div>
      <QueryState query={query} empty={(d) => d.length === 0} emptyText={t('courses.empty')}
                  emptyAction={<Link to="/enroll">{t('courses.findSection')}</Link>}>
        {(list) => {
          const semesters = [...new Set(list.map((e) => e.semester))]
          return semesters.map((sem) => (
            <div key={sem}>
              <h2>{sem}</h2>
              <div className="cards">
                {list.filter((e) => e.semester === sem).map((e) => <CourseCard key={e.enrollmentId} e={e} />)}
              </div>
            </div>
          ))
        }}
      </QueryState>
    </section>
  )
}

function CourseCard({ e }: { e: MyEnrollment }) {
  const inactive = e.status !== 'ACTIVE'
  return (
    <Link to={`/courses/${e.courseSectionId}`} className={`card course-card${inactive ? ' dim' : ''}`}>
      <CourseCover code={e.courseCode} />
      <div className="row-between">
        <strong>{e.courseCode}</strong>
        <span className={`status status-${e.status.toLowerCase()}`}>{label(e.status)}</span>
      </div>
      <span>{e.courseName}</span>
      <span className="muted">
        {t('common.sectionCap', { code: e.sectionCode })}{e.credits != null && <> · {tn('common.credits', e.credits)}</>}
        {e.teachers.length > 0 && <> · {e.teachers.map((x) => x.name).join(', ')}</>}
      </span>
      {e.finalGrade != null && <span>{t('courses.finalGrade')} <strong>{num(e.finalGrade)} {e.letterGrade}</strong></span>}
    </Link>
  )
}
