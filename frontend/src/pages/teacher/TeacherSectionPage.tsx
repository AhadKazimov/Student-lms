import { Link, useParams, useSearchParams } from 'react-router'
import { useTeacherSections } from '../../api/teacherApi'
import { QueryState } from '../../components/QueryState'
import { dateTime, label } from '../../lib/format'
import { AssessmentsTab } from './AssessmentsTab'
import { AttendanceTab } from './AttendanceTab'
import { MaterialsTab } from './MaterialsTab'
import { StudentsTab } from './StudentsTab'

const TABS = [
  { id: 'students', label: 'Students' },
  { id: 'assessments', label: 'Assessments' },
  { id: 'materials', label: 'Materials' },
  { id: 'attendance', label: 'Attendance' },
] as const

export function TeacherSectionPage() {
  const sectionId = Number(useParams().sectionId)
  const [params, setParams] = useSearchParams()
  const tab = TABS.find((t) => t.id === params.get('tab'))?.id ?? 'students'
  const sections = useTeacherSections()

  return (
    <section>
      <p><Link to="/sections">← My sections</Link></p>
      <QueryState query={sections}>
        {(list) => {
          const s = list.find((x) => x.courseSectionId === sectionId)
          if (!s) return <p className="error" role="alert">You do not teach this course section.</p>
          return (
            <>
              <h1>{s.courseCode}: {s.courseName}</h1>
              <p className="muted">
                Section {s.sectionCode} · {s.semester}
                {s.status && s.status !== 'ACTIVE' && <> · <strong>{label(s.status)}</strong></>}
              </p>
              {s.gradesSubmittedAt && (
                <p className="notice" role="note">
                  Final grades were submitted on {dateTime(s.gradesSubmittedAt)}. The section is locked: grades, attendance
                  and assessments can no longer change. Ask an admin to reopen it if something needs correcting.
                </p>
              )}
              <div role="tablist" className="tabs">
                {TABS.map((t) => (
                  <button key={t.id} type="button" role="tab" aria-selected={tab === t.id}
                          className={tab === t.id ? 'tab active' : 'tab'}
                          onClick={() => setParams({ tab: t.id }, { replace: true })}>
                    {t.label}
                  </button>
                ))}
              </div>
              <div role="tabpanel">
                {tab === 'students' && <StudentsTab sectionId={s.courseSectionId} locked={s.gradesSubmittedAt != null} />}
                {tab === 'assessments' && <AssessmentsTab sectionId={s.courseSectionId} />}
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
