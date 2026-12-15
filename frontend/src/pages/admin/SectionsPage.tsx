import { useDeferredValue, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { admin, optNum, useSections, useSemesters, useWrite } from '../../api/adminApi'
import { QueryState } from '../../components/QueryState'
import { Pager } from '../../components/Pager'
import { SearchPicker } from '../../components/SearchPicker'
import { SimpleForm } from '../../components/SimpleForm'
import { isoDate, label } from '../../lib/format'
import { useNow } from '../../lib/useNow'
import { currentSemester } from '../../lib/semesters'
import { usePage, withoutPage } from '../../lib/usePage'
import { t } from '../../i18n'

export function SectionsPage() {
  const today = isoDate(useNow())
  const [params, setParams] = useSearchParams()
  const semesters = useSemesters()
  const fallback = semesters.data ? currentSemester(semesters.data, today)?.id : undefined
  const semesterId = params.get('semester') ? Number(params.get('semester')) || null : fallback ?? null
  const [search, setSearch] = useState(params.get('q') ?? '')
  const q = useDeferredValue(search.trim())
  const [page, setPage] = usePage()
  const sections = useSections({ semesterId, q, page })
  const [creating, setCreating] = useState(false)
  const create = useWrite((v: Record<string, string>) => ({ method: 'POST', path: admin('/course-sections'), body: {
    courseId: Number(v.courseId), semesterId: Number(v.semesterId), sectionCode: v.sectionCode.trim(), capacity: optNum(v.capacity),
  } }))

  const choose = (k: string, v: string) => {
    const next = withoutPage(params)
    if (v) next.set(k, v); else next.delete(k)
    setParams(next, { replace: true })
  }

  return (
    <section>
      <div className="row-between">
        <h1>{t('menu.sections')}</h1>
        {!creating && <button type="button" onClick={() => { create.reset(); setCreating(true) }}>{t('asec.new')}</button>}
      </div>
      <div className="filters">
        <label>
          {t('field.semester')}
          <select value={semesterId ?? ''} onChange={(e) => choose('semester', e.target.value || 'all')}>
            <option value="">{t('asec.allSemesters')}</option>
            {(semesters.data ?? []).map((s) => <option key={s.id} value={s.id}>{s.name}</option>)}
          </select>
        </label>
        <label>
          {t('common.search')}
          <input type="search" placeholder={t('asec.searchPlaceholder')} value={search}
                 onChange={(e) => { setSearch(e.target.value); choose('q', e.target.value.trim()) }} />
        </label>
      </div>
      {creating && (
        <SimpleForm title={t('asec.new')} submitLabel={t('asec.create')} busy={create.isPending}
                    error={create.isError ? create.error.message : null}
                    initial={{ semesterId: semesterId ? String(semesterId) : '' }}
                    fields={[
                      { name: 'courseId', label: t('col.course'), type: 'custom', required: true,
                        render: (value, set) => (
                          <SearchPicker kind="course" label={t('col.course')} required placeholder={t('asec.coursePlaceholder')}
                                        value={value ? Number(value) : null} onChange={(o) => set(o ? String(o.id) : '')} />
                        ) },
                      { name: 'semesterId', label: t('field.semester'), type: 'select', required: true,
                        options: (semesters.data ?? []).map((s) => ({ value: String(s.id), label: s.name })) },
                      { name: 'sectionCode', label: t('asec.code'), required: true, maxLength: 10, placeholder: 'A' },
                      { name: 'capacity', label: t('asec.capacity'), type: 'number', min: 1, placeholder: t('asec.noLimit') },
                    ]}
                    onSubmit={(v) => create.mutate(v, { onSuccess: () => setCreating(false) })}
                    onCancel={() => setCreating(false)} />
      )}
      <QueryState query={sections} empty={(d) => d.total === 0} emptyText={q ? t('enroll.noMatch') : t('asec.none')}>
        {({ items: list, total, size }) => (
          <>
          <table>
            <thead><tr><th>{t('col.section')}</th><th>{t('field.semester')}</th><th>{t('tab.students')}</th><th>{t('tab.teachers')}</th><th>{t('col.status')}</th></tr></thead>
            <tbody>
              {list.map((s) => (
                <tr key={s.id} className={s.status === 'CANCELLED' ? 'dim' : undefined}>
                  <td><Link to={`/admin/sections/${s.id}`}><strong>{s.courseCode}</strong> {t('common.sectionCode', { code: s.sectionCode })}</Link>
                    <div className="muted small">{s.courseName}</div></td>
                  <td>{s.semester}</td>
                  <td>{s.capacity != null ? t('adash.ofCapacity', { n: s.enrolled, capacity: s.capacity }) : s.enrolled}</td>
                  <td>{s.teachers.length ? s.teachers.map((x) => x.name).join(', ') : <span className="notice small">{t('common.none')}</span>}</td>
                  <td>{s.status && <span className={`status status-${s.status.toLowerCase()}`}>{label(s.status)}</span>}</td>
                </tr>
              ))}
            </tbody>
          </table>
          <Pager page={page} size={size} total={total} shown={list.length} onPage={setPage} />
          </>
        )}
      </QueryState>
    </section>
  )
}
