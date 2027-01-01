import { useAttendance } from '../api/queries'
import { QueryState } from '../components/QueryState'
import { date, dayName, label, num, time } from '../lib/format'
import { t } from '../i18n'

export function AttendancePage() {
  const query = useAttendance()
  return (
    <section>
      <h1>{t('menu.attendance')}</h1>
      <p className="muted">{t('attendance.rateNote')}</p>
      <QueryState query={query} empty={(d) => d.length === 0} emptyText={t('attendance.empty')}>
        {(sections) => (
          <div className="stack">
            {sections.map((s) => (
              <div key={s.courseSectionId} className="card">
                <div className="row-between">
                  <h2>{s.courseCode} <span className="muted">{t('common.sectionCode', { code: s.sectionCode })}</span></h2>
                  <span className="big">{s.attendanceRate === null ? '–' : `${num(s.attendanceRate)}%`}</span>
                </div>
                <p className="muted">{s.courseName}</p>
                {s.overAbsenceLimit && (
                  <p className="error" role="alert">{t('attendance.overLimit', { n: s.absent, total: s.total, percent: s.warnPercent ?? '' })}</p>
                )}
                {s.total > 0 && (
                  <div className="share-bar" aria-hidden="true">
                    <span className="ok" style={{ flexGrow: s.present }} /><span className="warn" style={{ flexGrow: s.late }} />
                    <span className="info" style={{ flexGrow: s.excused }} /><span className="bad" style={{ flexGrow: s.absent }} />
                  </div>
                )}
                <p className="chips">
                  <span className="chip ok">{t('attendance.present', { n: s.present })}</span>
                  <span className="chip warn">{t('attendance.late', { n: s.late })}</span>
                  <span className="chip">{t('attendance.excused', { n: s.excused })}</span>
                  <span className="chip bad">{t('attendance.absent', { n: s.absent })}</span>
                </p>
                {s.total === 0 ? <p className="muted">{t('attendance.noneMarked')}</p> : (
                  <details>
                    <summary>{t('attendance.allMarked', { n: s.total })}</summary>
                    <table aria-label={`${s.courseCode} ${t('common.sectionCode', { code: s.sectionCode })}`}>
                      <thead><tr><th>{t('col.date')}</th><th>{t('col.class')}</th><th>{t('col.status')}</th><th>{t('col.note')}</th></tr></thead>
                      <tbody>
                        {s.records.map((r, i) => (
                          <tr key={i}>
                            <td>{date(r.date)}</td>
                            <td>{dayName(r.dayOfWeek)} {time(r.startTime)}–{time(r.endTime)}</td>
                            <td><span className={`status status-${r.status.toLowerCase()}`}>{label(r.status)}</span></td>
                            <td>{r.note}</td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </details>
                )}
              </div>
            ))}
          </div>
        )}
      </QueryState>
    </section>
  )
}
