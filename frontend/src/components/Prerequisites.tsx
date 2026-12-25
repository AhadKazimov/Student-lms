import { useState } from 'react'
import { admin, usePrerequisites, useWrite } from '../api/adminApi'
import { t } from '../i18n'
import { named } from '../lib/named'
import { QueryState } from './QueryState'
import { SearchPicker } from './SearchPicker'

/** The courses to pass before a course. Each change is saved at once, apart from the course's own form. */
export function Prerequisites({ courseId, courseCode }: { courseId: number; courseCode: string }) {
  const list = usePrerequisites(courseId)
  const [added, setAdded] = useState(0)
  const path = admin(`/courses/${courseId}/prerequisites`)
  const change = useWrite((v: { add?: number; remove?: number }) =>
    v.add ? { method: 'POST', path, body: { courseId: v.add } } : { method: 'DELETE', path: `${path}/${v.remove}` })
  return (
    <section className="card" aria-label={t('prereq.title', { course: courseCode })}>
      <h2 className="sub">{t('prereq.title', { course: courseCode })}</h2>
      <p className="muted small">{t('prereq.about')}</p>
      <QueryState query={list} empty={(d) => d.length === 0} emptyText={t('prereq.none')}>
        {(items) => (
          <ul className="list plain">
            {items.map((p) => (
              <li key={p.courseId} className="row-between">
                <span><strong>{p.courseCode}</strong> {p.courseName}</span>
                <button type="button" className="link" disabled={change.isPending} aria-label={named(t('plans.remove'), p.courseCode)}
                        onClick={() => change.mutate({ remove: p.courseId })}>{t('plans.remove')}</button>
              </li>
            ))}
          </ul>
        )}
      </QueryState>
      <SearchPicker key={added} kind="course" label={t('prereq.add')} value={null}
                    onChange={(o) => { if (o) change.mutate({ add: o.id }, { onSettled: () => setAdded((n) => n + 1) }) }} />
      {change.isError && <p className="error" role="alert">{change.error.message}</p>}
    </section>
  )
}
