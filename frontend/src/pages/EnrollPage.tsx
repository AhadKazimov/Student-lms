import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router'
import { enroll } from '../api/endpoints'
import { keys, useOpenSections, useSchedule } from '../api/queries'
import type { OpenSection, TimetableEntry } from '../api/types'
import { QueryState } from '../components/QueryState'
import { clashesWith, dayName, time } from '../lib/format'

export function EnrollPage() {
  const sections = useOpenSections()
  const schedule = useSchedule()
  const [semester, setSemester] = useState<string>('')
  const [search, setSearch] = useState('')

  return (
    <section>
      <h1>Enroll</h1>
      <QueryState query={sections} empty={(d) => d.length === 0} emptyText="No sections are open for enrollment right now.">
        {(all) => {
          const semesters = [...new Map(all.map((s) => [s.semesterId, s.semester])).entries()]
          const q = search.trim().toLowerCase()
          const shown = all.filter((s) => (!semester || String(s.semesterId) === semester)
            && (!q || `${s.courseCode} ${s.courseName} ${s.teachers.map((t) => t.name).join(' ')}`.toLowerCase().includes(q)))
          return (
            <>
              <div className="filters">
                <label>
                  Search
                  <input type="search" placeholder="Course code, name or teacher" value={search}
                         onChange={(e) => setSearch(e.target.value)} />
                </label>
                {semesters.length > 1 && (
                  <label>
                    Semester
                    <select value={semester} onChange={(e) => setSemester(e.target.value)}>
                      <option value="">All</option>
                      {semesters.map(([id, name]) => <option key={id} value={id}>{name}</option>)}
                    </select>
                  </label>
                )}
              </div>
              {shown.length === 0 ? <p className="muted">No sections match.</p> : (
                <div className="stack">
                  {shown.map((s) => <SectionCard key={s.courseSectionId} s={s} schedule={schedule.data ?? []} />)}
                </div>
              )}
            </>
          )
        }}
      </QueryState>
    </section>
  )
}

function SectionCard({ s, schedule }: { s: OpenSection; schedule: TimetableEntry[] }) {
  const queryClient = useQueryClient()
  const mutation = useMutation({
    mutationFn: () => enroll(s.courseSectionId),
    onSuccess: () => Promise.all([
      queryClient.invalidateQueries({ queryKey: keys.openSections }),
      queryClient.invalidateQueries({ queryKey: keys.enrollments }),
      queryClient.invalidateQueries({ queryKey: keys.schedule }),
      queryClient.invalidateQueries({ queryKey: keys.attendance }),
    ]),
  })
  const clashes = s.myEnrollmentStatus ? [] : clashesWith(s, schedule)
  const full = s.seatsLeft === 0

  let action
  if (s.myEnrollmentStatus === 'ACTIVE') {
    action = <span className="status status-active">Enrolled · <Link to={`/courses/${s.courseSectionId}`}>open</Link></span>
  } else if (s.myEnrollmentStatus) {
    action = <span className="muted small">You were enrolled before ({s.myEnrollmentStatus.toLowerCase()}). Ask an admin to reinstate you.</span>
  } else if (full) {
    action = <span className="status status-absent">Full</span>
  } else {
    action = (
      <button type="button" disabled={mutation.isPending} onClick={() => mutation.mutate()}>
        {mutation.isPending ? 'Enrolling…' : 'Enroll'}
      </button>
    )
  }

  return (
    <article className="card" aria-label={`${s.courseCode} section ${s.sectionCode}`}>
      <div className="row-between">
        <div>
          <h3>{s.courseCode} <span className="muted">section {s.sectionCode}</span></h3>
          <p>{s.courseName}</p>
        </div>
        {action}
      </div>
      {s.description && <p className="muted">{s.description}</p>}
      <p className="small">
        {s.semester}{s.credits != null && <> · {s.credits} credits</>}
        {' · '}{s.seatsLeft === null ? `${s.enrolled} enrolled, no seat limit` : `${s.seatsLeft} of ${s.capacity} seats left`}
        {s.teachers.length > 0 && <> · {s.teachers.map((t) => t.name).join(', ')}</>}
      </p>
      {s.classes.length === 0 ? <p className="muted small">No class times yet.</p> : (
        <ul className="list small">
          {s.classes.map((c, i) => (
            <li key={i}>{dayName(c.dayOfWeek)} {time(c.startTime)}–{time(c.endTime)}, room {c.roomNumber}, {c.building}</li>
          ))}
        </ul>
      )}
      {clashes.length > 0 && (
        <p className="notice">
          Time clash with {clashes.map((c) => `${c.courseCode} (${dayName(c.dayOfWeek)} ${time(c.startTime)}–${time(c.endTime)})`).join(', ')}.
        </p>
      )}
      {mutation.isError && <p className="error" role="alert">{mutation.error.message}</p>}
    </article>
  )
}
