import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useDeferredValue, useState } from 'react'
import { Link } from 'react-router'
import { enroll } from '../api/endpoints'
import { keys, useOpenSections, useSchedule } from '../api/queries'
import type { OpenSection, TimetableEntry } from '../api/types'
import { Pager } from '../components/Pager'
import { QueryState } from '../components/QueryState'
import { clashesWith, dayName, time } from '../lib/format'
import { usePage } from '../lib/usePage'

export function EnrollPage() {
  const [search, setSearch] = useState('')
  const q = useDeferredValue(search.trim())
  const [page, setPage] = usePage()
  // Searched on the server: there may be far too many sections to load at once. Newest semester first.
  const sections = useOpenSections(q, page)
  const schedule = useSchedule()

  return (
    <section>
      <h1>Enroll</h1>
      <div className="filters">
        <label>
          Search
          <input type="search" placeholder="Course code or name" value={search}
                 onChange={(e) => { setSearch(e.target.value); if (page !== 0) setPage(0) }} />
        </label>
      </div>
      <QueryState query={sections} empty={(d) => d.total === 0}
                  emptyText={q ? 'No sections match.' : 'No sections are open for enrollment right now.'}>
        {({ items, total, size }) => (
          <>
            <div className="stack">
              {items.map((s) => <SectionCard key={s.courseSectionId} s={s} schedule={schedule.data ?? []} />)}
            </div>
            <Pager page={page} size={size} total={total} shown={items.length} onPage={setPage} />
          </>
        )}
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
