import { useState } from 'react'
import { Link, useParams } from 'react-router'
import { useSections, useStudent, useStudentEnrollments, useStudentPlan, useStudentTranscript, useTeacherRatings, useTeachers } from '../../api/adminApi'
import { BackLink } from '../../components/BackLink'
import { Pager } from '../../components/Pager'
import { QueryState } from '../../components/QueryState'
import { StudyPlanView } from '../../components/StudyPlanView'
import { label, num } from '../../lib/format'
import { isEnrolledStatus } from '../../lib/studentStatus'
import { studyYear } from '../../lib/termName'
import { EnrollForm } from './EnrollForm'
import { StudentStatusForm } from './StudentStatusForm'
import { useIsAdmin } from '../../auth/useAuth'
import { t } from '../../i18n'
import { Rich } from '../../i18n/rich'

export function AdminStudentPage() {
  const id = Number(useParams().studentId)
  const student = useStudent(id)
  const transcript = useStudentTranscript(id)
  const enrollments = useStudentEnrollments(id)
  const plan = useStudentPlan(id)
  return (
    <section>
      <BackLink to="/admin/users?role=STUDENT">{t('menu.users')}</BackLink>
      <QueryState query={student}>
        {(s) => (
          <>
            <h1>{s.firstName} {s.lastName}</h1>
            <dl className="card facts">
              <dt>{t('login.email')}</dt><dd><a href={`mailto:${s.email}`}>{s.email}</a></dd>
              <dt>{t('person.uniNumber')}</dt><dd>{s.universityNumber ?? '–'}</dd>
              <dt>{t('person.specialization')}</dt><dd>{s.specializationName ?? '–'}{s.departmentName && `, ${s.departmentName}`}</dd>
              <dt>{t('person.admitted')}</dt><dd>{s.admissionYear ?? '–'}{s.yearOfStudy != null && ` · ${studyYear(s.yearOfStudy)}`}</dd>
              <dt>{t('col.status')}</dt><dd>{label(s.status)}{s.graduationYear != null && ` · ${s.graduationYear}`}</dd>
            </dl>
            {s.studentAccount === false && <p className="notice">{t('person.notStudent')}</p>}
            {s.studentAccount !== false && isEnrolledStatus(s.status) && <p><Link to={`/admin/students/${id}/proof-of-study`}>{t('proof.open')}</Link></p>}
            {s.studentAccount !== false && <StudentStatusForm key={id} student={s} />}
          </>
        )}
      </QueryState>
      <h2>{t('menu.courses')}</h2>
      {student.data?.studentAccount !== false && (student.data?.status ?? 'ACTIVE') === 'ACTIVE' && <EnrollForm key={id} studentId={id} />}
      <QueryState query={enrollments} empty={(d) => d.length === 0} emptyText={t('person.noCourses')}>
        {(list) => (
          <table className="wide" aria-label={t('menu.courses')}>
            <thead><tr><th>{t('col.course')}</th><th>{t('col.section')}</th><th>{t('field.semester')}</th><th>{t('col.status')}</th></tr></thead>
            <tbody>
              {list.map((e) => (
                <tr key={e.enrollmentId} className={e.status === 'ACTIVE' ? undefined : 'dim'}>
                  <td><strong>{e.courseCode}</strong> {e.courseName}</td>
                  <td><Link to={`/admin/sections/${e.courseSectionId}`} aria-label={`${e.courseCode} ${t('common.sectionCode', { code: e.sectionCode })}`}>{t('common.sectionCode', { code: e.sectionCode })}</Link></td>
                  <td>{e.semester}</td><td>{label(e.status)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </QueryState>
      <h2>{t('menu.studyPlan')}</h2>
      <QueryState query={plan}>{(p) => <StudyPlanView plan={p} />}</QueryState>
      <h2>{t('menu.transcript')}</h2>
      <QueryState query={transcript}>
        {(tr) => (
          <>
            <p>GPA <strong>{tr.courses.length === 0 ? '–' : num(tr.cumulativeGpa)}</strong> · {t('person.gradedCredits', { n: tr.totalCreditsCompleted ?? 0 })}{tr.courses.length > 0 && <> · <Link to={`/admin/students/${id}/transcript`}>{t('tprint.open')}</Link></>}</p>
            {tr.courses.length === 0 ? <p className="muted">{t('transcript.empty')}</p> : (
              <table className="wide" aria-label={t('menu.transcript')}>
                <thead><tr><th>{t('col.course')}</th><th>{t('col.section')}</th><th>{t('field.semester')}</th><th>{t('col.credits')}</th><th>{t('col.grade')}</th><th>{t('col.letter')}</th></tr></thead>
                <tbody>
                  {tr.courses.map((c) => (
                    <tr key={`${c.courseCode}-${c.sectionCode}-${c.semester}`}>
                      <td><strong>{c.courseCode}</strong> {c.courseName}{c.gradeBeforeRetake != null && <div className="muted small">{t('retake.onTranscript', { grade: num(c.gradeBeforeRetake), letter: c.letterBeforeRetake ?? '' })}</div>}{!c.counted && <div className="muted small">{t('transcript.notCounted')}</div>}</td><td>{c.sectionCode}</td><td>{c.semester ?? '–'}</td>
                      <td>{c.credits ?? '–'}</td><td>{num(c.finalGrade)}</td><td><strong>{c.letterGrade ?? '–'}</strong></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </>
        )}
      </QueryState>
    </section>
  )
}

export function AdminTeacherPage() {
  const id = Number(useParams().teacherId)
  const teachers = useTeachers()
  const [page, setPage] = useState(0)
  const sections = useSections({ teacherId: id, page })
  const isAdmin = useIsAdmin()
  const ratings = useTeacherRatings(id, isAdmin)
  const teacher = teachers.data?.find((x) => x.teacherId === id)
  const average = ratings.data?.length ? ratings.data.reduce((a, r) => a + r.rating, 0) / ratings.data.length : null

  return (
    <section>
      <BackLink to="/admin/users?role=TEACHER">{t('menu.users')}</BackLink>
      <QueryState query={teachers}>
        {() => !teacher ? <p className="error" role="alert">{t('person.teacherNotFound')}</p> : (
          <>
            <h1>{teacher.academicTitle && `${teacher.academicTitle} `}{teacher.firstName} {teacher.lastName}</h1>
            <dl className="card facts">
              <dt>{t('login.email')}</dt><dd><a href={`mailto:${teacher.email}`}>{teacher.email}</a></dd>
              <dt>{t('field.department')}</dt><dd>{teacher.departmentName ?? '–'}</dd>
              <dt>{t('person.specialization')}</dt><dd>{teacher.specializationName ?? '–'}</dd>
              <dt>{t('person.office')}</dt><dd>{teacher.officeNumber ?? '–'}</dd>
            </dl>
          </>
        )}
      </QueryState>
      <h2>{t('menu.sections')}</h2>
      <QueryState query={sections} empty={(d) => d.total === 0} emptyText={t('person.noSections')}>
        {({ items: taught, total, size }) => (
          <>
            <ul className="list">
              {taught.map((s) => (
                <li key={s.id}><Link to={`/admin/sections/${s.id}`}>{s.courseCode} {t('common.sectionCode', { code: s.sectionCode })}</Link> <span className="muted">{s.semester}</span></li>
              ))}
            </ul>
            <Pager page={page} size={size} total={total} shown={taught.length} onPage={setPage} />
          </>
        )}
      </QueryState>
      {isAdmin && <h2>{t('ratings.count')}</h2>}
      {isAdmin && <QueryState query={ratings} empty={(d) => d.length === 0} emptyText={t('ratings.empty')}>
        {(list) => (
          <>
            <p><Rich k="person.average" values={{ avg: <strong>{num(average)} / 5</strong>, n: list.length }} /></p>
            <ul className="list">
              {list.map((r) => (
                <li key={r.feedbackId}>
                  <span className="rating-stars" role="img" aria-label={t('course.ofFive', { n: r.rating })}>{'★'.repeat(r.rating)}{'☆'.repeat(5 - r.rating)}</span>{' '}
                  {r.comment ?? <span className="muted">{t('ratings.noComment')}</span>}{r.sectionCode && <span className="muted small"> · {t('common.sectionCode', { code: r.sectionCode })}</span>}
                </li>
              ))}
            </ul>
          </>
        )}
      </QueryState>}
    </section>
  )
}
