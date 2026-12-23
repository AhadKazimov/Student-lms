import type { ReactNode } from 'react'
import type { Announcement } from '../api/types'
import { dateTime } from '../lib/format'
import { t } from '../i18n'

/** One announcement as its readers see it; a teacher's buttons go in `children`. */
export function AnnouncementText({ a, children }: { a: Announcement; children?: ReactNode }) {
  return (
    <article className="card" aria-label={a.title}>
      <div className="row-between">
        <h2 className="sub">{a.title}</h2>
        {children}
      </div>
      <p className="muted small">
        {a.teacherName} · {dateTime(a.createdAt)}
        {a.editedAt && <> · {t('ann.edited', { when: dateTime(a.editedAt) })}</>}
      </p>
      <p className="pre">{a.text}</p>
    </article>
  )
}
