import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Fragment, useEffect, useRef, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { enroll, joinWaitlist, leaveWaitlist } from '../api/endpoints'
import { keys, useOpenSections, useOpenSemesters, useSchedule } from '../api/queries'
import type { OpenSection, TimetableEntry } from '../api/types'
import { useAuth } from '../auth/useAuth'
import { ConfirmButton } from '../components/ConfirmButton'
import { Pager } from '../components/Pager'
import { QueryState } from '../components/QueryState'
import { clashesWith, date, dayName, isoDate, label, time } from '../lib/format'
import { useNow } from '../lib/useNow'
import { usePage } from '../lib/usePage'
import { useSearch, useSetFilter } from '../lib/useSearch'
import { named } from '../lib/named'
import { studyYear } from '../lib/termName'
import { t, tn, type Key } from '../i18n'

const HEADINGS: Record<NonNullable<OpenSection['suggestion']>, Key> = {
  PLANNED: 'enroll.planned', REPEAT: 'enroll.repeat', ELECTIVE: 'enroll.elective', LATER: 'enroll.later', OTHER: 'enroll.other',
}

export function EnrollPage() {
  const status = useAuth().user?.studentStatus ?? 'ACTIVE'
  if (status === 'ACTIVE') return <OpenSections />
  // The server refuses anyone on leave, graduated or withdrawn: say so instead of offering sections.
  return (
    <section>
      <h1>{t('menu.enroll')}</h1>
      <p className="notice">{t('enroll.notActive', { status: label(status) })}</p>
    </section>
  )
}

function OpenSections() {
  const [params] = useSearchParams()
  const setFilter = useSetFilter()
  const { search, setSearch, q } = useSearch()
  const semesterId = Number(params.get('semester')) || null
  // What the student can join, unless they ask for everything: full, clashing and locked sections are many.
  const joinable = params.get('joinable') !== '0'
  const semesters = useOpenSemesters().data ?? []
  // A section just joined leaves the "can join" list, so that list says it worked.
  const [joined, setJoined] = useState<string | null>(null)
  const [page, setPage] = usePage()
  // Searched on the server: there may be far too many sections to load at once. Newest semester first.
  const sections = useOpenSections({ q, semesterId, joinable, page })
  const schedule = useSchedule()

  return (
    <section>
      <h1>{t('menu.enroll')}</h1>
      <div className="filters">
        <label>
          {t('common.search')}
          <input type="search" placeholder={t('enroll.searchPlaceholder')} value={search}
                 onChange={(e) => setSearch(e.target.value)} />
        </label>
        {(semesters.length > 1 || semesterId !== null) && (
          <label>
            {t('field.semester')}
            <select value={semesterId ?? ''} onChange={(e) => setFilter('semester', e.target.value)}>
              <option value="">{t('asec.allSemesters')}</option>
              {semesters.map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
            </select>
          </label>
        )}
        <label className="inline">
          <input type="checkbox" checked={joinable} onChange={(e) => { setJoined(null); setFilter('joinable', e.target.checked ? '' : '0') }} />
          {t('enroll.joinableOnly')}
        </label>
      </div>
      {semesters.filter((s) => (s.creditLimit != null || s.yearOfStudy != null) && (semesterId === null || s.id === semesterId)).map((s) => (
        <p key={s.id} className="small"><strong>{s.name}</strong>: {[
          s.yearOfStudy != null && studyYear(s.yearOfStudy),
          s.creditLimit != null && t('enroll.credits', { n: s.credits ?? 0, limit: s.creditLimit }),
        ].filter(Boolean).join(' · ')}</p>
      ))}
      {joinable && joined && <Joined key={joined} name={joined} />}
      <QueryState query={sections} empty={(d) => d.total === 0}
                  emptyText={q || semesterId !== null || joinable ? t(joinable ? 'enroll.noneToJoin' : 'enroll.noMatch') : t('enroll.noneOpen')}
                  emptyAction={joinable && <button type="button" className="secondary" onClick={() => setFilter('joinable', '0')}>{t('enroll.showAll')}</button>}>
        {({ items, total, size }) => {
          // Without a study plan (and nothing to repeat) every course is just a course.
          const headed = items.some((s) => (s.suggestion ?? 'OTHER') !== 'OTHER')
          return (
          <>
            <div className="section-cards">
              {items.map((s, i) => {
                // A heading where the semester or the reason to take the course changes.
                const before = items[i - 1]
                const starts = headed && (before?.semesterId !== s.semesterId || before.suggestion !== s.suggestion)
                return (
                  <Fragment key={s.courseSectionId}>
                    {starts && <h2>{s.semester} · {t(HEADINGS[s.suggestion ?? 'OTHER'])}</h2>}
                    <SectionCard s={s} schedule={schedule.data ?? []} onEnrolled={setJoined} />
                  </Fragment>
                )
              })}
            </div>
            <Pager page={page} size={size} total={total} shown={items.length} onPage={setPage} />
          </>
          )
        }}
      </QueryState>
    </section>
  )
}

/** The card that was used has left the list, so the focus comes here instead of being lost. */
function Joined({ name }: { name: string }) {
  const ref = useRef<HTMLParagraphElement>(null)
  useEffect(() => ref.current?.focus(), [])
  return (
    <p ref={ref} tabIndex={-1} className="done-note" role="status">
      {t('asp.enrolledIn', { name })} <Link to="/courses">{t('menu.myCourses')}</Link>
    </p>
  )
}

function SectionCard({ s, schedule, onEnrolled }: { s: OpenSection; schedule: TimetableEntry[]; onEnrolled: (name: string) => void }) {
  const today = isoDate(useNow())
  // While a question is open it gets a line of its own, without the status label beside it.
  const [asking, setAsking] = useState(false)
  const queryClient = useQueryClient()
  const mutation = useMutation({
    mutationFn: () => enroll(s.courseSectionId),
    onSuccess: () => { onEnrolled(name); return Promise.all([
      queryClient.invalidateQueries({ queryKey: keys.openSections }),
      queryClient.invalidateQueries({ queryKey: keys.enrollments }),
      queryClient.invalidateQueries({ queryKey: keys.openSemesters }),
      queryClient.invalidateQueries({ queryKey: keys.studyPlan }),
      queryClient.invalidateQueries({ queryKey: keys.schedule }),
      queryClient.invalidateQueries({ queryKey: keys.attendance }),
      queryClient.invalidateQueries({ queryKey: keys.waitlists }),
    ]) },
  })
  const name = `${s.courseCode} ${t('common.sectionCode', { code: s.sectionCode })}`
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
  const missing = (s.prerequisites ?? []).filter((p) => !p.met)

  let action
  if (s.myEnrollmentStatus === 'ACTIVE') {
    action = <span className="status status-active">{t('enroll.enrolled')} · <Link to={`/courses/${s.courseSectionId}`} aria-label={named(t('enroll.open'), name)}>{t('enroll.open')}</Link></span>
  } else if (s.myEnrollmentStatus) {
    action = <span className="muted small">{t('enroll.before', { status: label(s.myEnrollmentStatus).toLowerCase() })}</span>
  } else if (s.inOtherSection) {
    // One section of a course per semester: the server refuses this one, so say why instead of offering a button.
    action = <span className="status status-absent">{t('enroll.inOtherShort', { code: s.inOtherSection })}</span>
  } else if (s.canRepeat === false) {
    action = <span className="status status-active">{t('enroll.passedShort', { grade: s.lastGrade ?? '' })}</span>
  } else if (missing.length > 0 && s.myWaitlistPosition == null) {
    action = <span className="status status-absent">{t('enroll.prereqShort')}</span>
  } else if (clashes.length > 0) {
    // The server refuses a clash (for the waitlist too): say why here instead of offering a button that fails.
    action = <span className="status status-absent">{t('enroll.clashShort')}</span>
  } else if (s.overCreditLimit && s.myWaitlistPosition == null) {
    action = <span className="status status-absent">{t('enroll.overLimitShort')}</span>
  } else if (full && s.myWaitlistPosition != null) {
    action = (
      <span className="row">
        {!asking && <span className="status status-submitted">{t('enroll.onWaitlist', { n: s.myWaitlistPosition, total: s.waitlistLength ?? s.myWaitlistPosition })}</span>}
        <ConfirmButton about={name} onAskingChange={setAsking} label={t('enroll.leaveWaitlist')} danger busy={queue.isPending}
                       question={t('enroll.leaveWaitlistQ', { name })} confirmLabel={t('enroll.leaveWaitlist')}
                       onConfirm={() => queue.mutate(false)} />
      </span>
    )
  } else if (full) {
    action = (
      <span className="row">
        {!asking && <span className="status status-absent">{t('enroll.full')}</span>}
        <ConfirmButton about={name} onAskingChange={setAsking} solid label={t('enroll.joinWaitlist')} busy={queue.isPending}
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
      <ConfirmButton about={name} onAskingChange={setAsking} solid busy={mutation.isPending}
                     label={mutation.isPending ? t('enroll.enrolling') : t('enroll.enroll')}
                     question={question}
                     confirmLabel={t('enroll.enroll')} onConfirm={() => mutation.mutate()} />
    )
  }

  return (
    <article className="card" aria-label={`${s.courseCode} ${t('common.sectionCode', { code: s.sectionCode })}`}>
      <div className={asking ? 'row-between asking' : 'row-between'}>
        <div>
          <h2 className="sub">{s.courseCode} <span className="muted">{t('common.sectionCode', { code: s.sectionCode })}</span></h2>
          <p>{s.courseName}</p>
        </div>
        {action}
      </div>
      {s.description && <p className="muted">{s.description}</p>}
      <p className="small">
        {s.semester}{s.credits != null && <> · {tn('common.credits', s.credits)}</>}
        {' · '}{s.seatsLeft === null ? t('enroll.noLimit', { n: s.enrolled }) : t('enroll.seatsLeft', { left: s.seatsLeft, capacity: s.capacity ?? '' })}
        {s.electiveList && <> · {s.electiveList}</>}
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
      {!s.myEnrollmentStatus && s.lastGrade && (
        <p className="notice">{t(s.canRepeat === false ? 'enroll.passed' : 'enroll.takenBefore', { course: s.courseCode, grade: s.lastGrade })}</p>
      )}
      {!!s.prerequisites?.length && (missing.length === 0 || s.myEnrollmentStatus) && (
        <p className="muted small">{t('prereq.requires', { list: s.prerequisites.map((p) => p.courseCode).join(', ') })}</p>
      )}
      {!s.myEnrollmentStatus && !s.inOtherSection && s.canRepeat !== false && missing.length > 0 && (
        <p className="notice">{t('enroll.prereq', { list: missing.map((p) => `${p.courseCode} ${p.courseName}`).join(', ') })}</p>
      )}
      {!s.myEnrollmentStatus && !s.inOtherSection && s.canRepeat !== false && s.overCreditLimit && (
        <p className="notice">{t('enroll.overLimit', { semester: s.semester })}</p>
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
