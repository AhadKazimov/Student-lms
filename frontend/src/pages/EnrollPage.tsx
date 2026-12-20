import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useDeferredValue, useState } from 'react'
import { Link } from 'react-router'
import { enroll, joinWaitlist, leaveWaitlist } from '../api/endpoints'
import { keys, useOpenSections, useSchedule } from '../api/queries'
import type { OpenSection, TimetableEntry } from '../api/types'
import { ConfirmButton } from '../components/ConfirmButton'
import { Pager } from '../components/Pager'
import { QueryState } from '../components/QueryState'
import { clashesWith, date, dayName, isoDate, label, time } from '../lib/format'
import { useNow } from '../lib/useNow'
import { usePage } from '../lib/usePage'
import { t, tn } from '../i18n'

export function EnrollPage() {
  const [search, setSearch] = useState('')
  const q = useDeferredValue(search.trim())
  const [page, setPage] = usePage()
  // Searched on the server: there may be far too many sections to load at once. Newest semester first.
  const sections = useOpenSections(q, page)
  const schedule = useSchedule()

  return (
    <section>
      <h1>{t('menu.enroll')}</h1>
      <div className="filters">
        <label>
          {t('common.search')}
          <input type="search" placeholder={t('enroll.searchPlaceholder')} value={search}
                 onChange={(e) => { setSearch(e.target.value); if (page !== 0) setPage(0) }} />
        </label>
      </div>
      <QueryState query={sections} empty={(d) => d.total === 0}
                  emptyText={q ? t('enroll.noMatch') : t('enroll.noneOpen')}>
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
  const today = isoDate(useNow())
  // While a question is open it gets a line of its own, without the status label beside it.
  const [asking, setAsking] = useState(false)
  const queryClient = useQueryClient()
  const mutation = useMutation({
    mutationFn: () => enroll(s.courseSectionId),
    onSuccess: () => Promise.all([
      queryClient.invalidateQueries({ queryKey: keys.openSections }),
      queryClient.invalidateQueries({ queryKey: keys.enrollments }),
      queryClient.invalidateQueries({ queryKey: keys.schedule }),
      queryClient.invalidateQueries({ queryKey: keys.attendance }),
      queryClient.invalidateQueries({ queryKey: keys.waitlists }),
    ]),
  })
  const queue = useMutation({
    mutationFn: async (join: boolean) => { await (join ? joinWaitlist(s.courseSectionId) : leaveWaitlist(s.courseSectionId)) },
    onSettled: () => Promise.all([
      queryClient.invalidateQueries({ queryKey: keys.openSections }),
      queryClient.invalidateQueries({ queryKey: keys.waitlists }),
    ]),
  })
  // Only classes of the same semester can clash: next term's timetable is a different week plan.
  const clashes = s.myEnrollmentStatus || s.inOtherSection ? [] : clashesWith(s, schedule.filter((mine) => mine.semester === s.semester))
  const full = s.seatsLeft === 0
  const name = `${s.courseCode} ${t('common.sectionCode', { code: s.sectionCode })}`

  let action
  if (s.myEnrollmentStatus === 'ACTIVE') {
    action = <span className="status status-active">{t('enroll.enrolled')} · <Link to={`/courses/${s.courseSectionId}`}>{t('enroll.open')}</Link></span>
  } else if (s.myEnrollmentStatus) {
    action = <span className="muted small">{t('enroll.before', { status: label(s.myEnrollmentStatus).toLowerCase() })}</span>
  } else if (s.inOtherSection) {
    // One section of a course per semester: the server refuses this one, so say why instead of offering a button.
    action = <span className="status status-absent">{t('enroll.inOtherShort', { code: s.inOtherSection })}</span>
  } else if (clashes.length > 0) {
    // The server refuses a clash (for the waitlist too): say why here instead of offering a button that fails.
    action = <span className="status status-absent">{t('enroll.clashShort')}</span>
  } else if (full && s.myWaitlistPosition != null) {
    action = (
      <span className="row">
        {!asking && <span className="status status-submitted">{t('enroll.onWaitlist', { n: s.myWaitlistPosition, total: s.waitlistLength ?? s.myWaitlistPosition })}</span>}
        <ConfirmButton onAskingChange={setAsking} label={t('enroll.leaveWaitlist')} danger busy={queue.isPending}
                       question={t('enroll.leaveWaitlistQ', { name })} confirmLabel={t('enroll.leaveWaitlist')}
                       onConfirm={() => queue.mutate(false)} />
      </span>
    )
  } else if (full) {
    action = (
      <span className="row">
        {!asking && <span className="status status-absent">{t('enroll.full')}</span>}
        <ConfirmButton onAskingChange={setAsking} solid label={t('enroll.joinWaitlist')} busy={queue.isPending}
                       question={t('enroll.joinWaitlistQ', { name })} confirmLabel={t('enroll.joinWaitlist')}
                       onConfirm={() => queue.mutate(true)} />
      </span>
    )
  } else {
    // Past the drop deadline, joining is for the rest of the term: only an admin can take the student out.
    const question = !s.dropUntil ? t('enroll.confirm', { name })
      : s.dropUntil >= today ? t('enroll.confirmUntil', { name, date: date(s.dropUntil) })
      : t('enroll.confirmNoDrop', { name })
    action = (
      <ConfirmButton onAskingChange={setAsking} solid busy={mutation.isPending}
                     label={mutation.isPending ? t('enroll.enrolling') : t('enroll.enroll')}
                     question={question}
                     confirmLabel={t('enroll.enroll')} onConfirm={() => mutation.mutate()} />
    )
  }

  return (
    <article className="card" aria-label={`${s.courseCode} ${t('common.sectionCode', { code: s.sectionCode })}`}>
      <div className={asking ? 'row-between asking' : 'row-between'}>
        <div>
          <h3>{s.courseCode} <span className="muted">{t('common.sectionCode', { code: s.sectionCode })}</span></h3>
          <p>{s.courseName}</p>
        </div>
        {action}
      </div>
      {s.description && <p className="muted">{s.description}</p>}
      <p className="small">
        {s.semester}{s.credits != null && <> · {tn('common.credits', s.credits)}</>}
        {' · '}{s.seatsLeft === null ? t('enroll.noLimit', { n: s.enrolled }) : t('enroll.seatsLeft', { left: s.seatsLeft, capacity: s.capacity ?? '' })}
        {(s.waitlistLength ?? 0) > 0 && <> · {tn('enroll.waiting', s.waitlistLength ?? 0)}</>}
        {s.teachers.length > 0 && <> · {s.teachers.map((x) => x.name).join(', ')}</>}
      </p>
      {s.classes.length === 0 ? <p className="muted small">{t('enroll.noTimes')}</p> : (
        <ul className="list small">
          {s.classes.map((c, i) => (
            <li key={i}>{dayName(c.dayOfWeek)} {time(c.startTime)}–{time(c.endTime)}, {t('common.roomIn', { room: c.roomNumber, building: c.building })}</li>
          ))}
        </ul>
      )}
      {s.inOtherSection && (
        <p className="notice">{t('enroll.inOther', { course: s.courseCode, code: s.inOtherSection })}</p>
      )}
      {clashes.length > 0 && (
        <p className="notice">
          {t('enroll.clash', { list: clashes.map((c) => `${c.courseCode} (${dayName(c.dayOfWeek)} ${time(c.startTime)}–${time(c.endTime)})`).join(', ') })}
        </p>
      )}
      {mutation.isError && <p className="error" role="alert">{mutation.error.message}</p>}
      {queue.isError && <p className="error" role="alert">{queue.error.message}</p>}
    </article>
  )
}
