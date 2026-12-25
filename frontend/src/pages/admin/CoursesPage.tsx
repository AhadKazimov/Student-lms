import { useState } from 'react'
import { admin, opt, optNum, useCourses, useDepartments, useWrite } from '../../api/adminApi'
import type { Course } from '../../api/adminTypes'
import { ConfirmButton } from '../../components/ConfirmButton'
import { Prerequisites } from '../../components/Prerequisites'
import { QueryState } from '../../components/QueryState'
import { Pager } from '../../components/Pager'
import { SimpleForm, type Values } from '../../components/SimpleForm'
import { usePage } from '../../lib/usePage'
import { useSearch } from '../../lib/useSearch'
import { named } from '../../lib/named'
import { t } from '../../i18n'

export function CoursesPage() {
  const { search, setSearch, q } = useSearch()
  const [page, setPage] = usePage()
  const courses = useCourses(q, page)
  const depts = useDepartments()
  const [editing, setEditing] = useState<Course | 'new' | null>(null)
  const save = useWrite((v: Values) => {
    const body = { departmentId: Number(v.departmentId), courseCode: v.courseCode.trim(), courseName: v.courseName.trim(),
                   description: opt(v.description), credits: optNum(v.credits) }
    return editing && editing !== 'new'
      ? { method: 'PUT', path: admin(`/courses/${editing.id}`), body: { ...body, version: editing.version } }
      : { method: 'POST', path: admin('/courses'), body }
  })
  const remove = useWrite((id: number) => ({ method: 'DELETE', path: admin(`/courses/${id}`) }))

  const start = (c: Course | 'new') => { save.reset(); setEditing(c) }
  const initial = editing && editing !== 'new' ? {
    departmentId: String(editing.departmentId), courseCode: editing.courseCode, courseName: editing.courseName,
    description: editing.description ?? '', credits: editing.credits == null ? '' : String(editing.credits),
  } : undefined

  return (
    <section>
      <div className="row-between">
        <h1>{t('menu.courses')}</h1>
        {editing === null && <button type="button" onClick={() => start('new')}>{t('acourses.new')}</button>}
      </div>
      {editing !== null && (
        <SimpleForm key={editing === 'new' ? 'new' : editing.id} title={editing === 'new' ? t('acourses.new') : t('common.editName', { name: editing.courseCode })}
                    initial={initial} submitLabel={editing === 'new' ? t('acourses.create') : t('common.saveChanges')}
                    busy={save.isPending} error={save.error}
                    onReload={editing === 'new' ? undefined
                      : () => setEditing(courses.data?.items.find((c) => c.id === editing.id) ?? editing)}
                    fields={[
                      { name: 'courseCode', label: t('field.code'), required: true, maxLength: 20 },
                      { name: 'departmentId', label: t('field.department'), type: 'select', required: true,
                        options: (depts.data ?? []).map((d) => ({ value: String(d.id), label: `${d.name} (${d.code})` })) },
                      { name: 'courseName', label: t('field.name'), required: true, wide: true, maxLength: 150 },
                      { name: 'credits', label: t('col.credits'), type: 'number', required: true, min: 0 },
                      { name: 'description', label: t('field.description'), type: 'textarea', maxLength: 10_000 },
                    ]}
                    check={(v) => v.credits !== '' && !(Number(v.credits) >= 0 && Number(v.credits) <= 30) ? t('acourses.creditsRange') : null}
                    onSubmit={(v) => save.mutate(v, { onSuccess: () => setEditing(null) })}
                    onCancel={() => setEditing(null)} />
      )}
      {editing !== null && editing !== 'new' && <Prerequisites key={editing.id} courseId={editing.id} courseCode={editing.courseCode} />}
      <div className="filters">
        <label>
          {t('common.search')}
          <input type="search" placeholder={t('acourses.searchPlaceholder')} value={search}
                 onChange={(e) => setSearch(e.target.value)} />
        </label>
      </div>
      {remove.isError && <p className="error" role="alert">{remove.error.message}</p>}
      <QueryState query={courses} empty={(d) => d.total === 0} emptyText={q ? t('acourses.noMatch') : t('acourses.none')}>
        {({ items: list, total, size }) => (
          <>
          <table aria-label={t('menu.courses')}>
            <thead><tr><th>{t('field.code')}</th><th>{t('field.name')}</th><th>{t('field.department')}</th><th>{t('col.credits')}</th><th><span className="sr-only">{t('col.actions')}</span></th></tr></thead>
            <tbody>
              {list.map((c) => (
                <tr key={c.id}>
                  <td><strong>{c.courseCode}</strong></td>
                  <td>{c.courseName}{c.description && <div className="muted small">{c.description}</div>}
                    {!!c.prerequisites?.length && <div className="muted small">{t('prereq.requires', { list: c.prerequisites.join(', ') })}</div>}</td>
                  <td>{c.departmentCode}</td>
                  <td>{c.credits ?? '–'}</td>
                  <td className="actions">
                    <button type="button" className="link" onClick={() => start(c)} aria-label={named(t('common.edit'), c.courseCode)}>{t('common.edit')}</button>
                    <ConfirmButton label={t('common.delete')} about={c.courseCode} danger question={t('common.deletePlain', { name: c.courseCode })} confirmLabel={t('common.delete')}
                                   busy={remove.isPending} onConfirm={() => remove.mutate(c.id)} />
                  </td>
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
