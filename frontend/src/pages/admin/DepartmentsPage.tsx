import { useState } from 'react'
import { Link } from 'react-router'
import { admin, useDepartments, useSpecializations, useWrite } from '../../api/adminApi'
import type { Department, Specialization } from '../../api/adminTypes'
import { ConfirmButton } from '../../components/ConfirmButton'
import { QueryState } from '../../components/QueryState'
import { SimpleForm, type Values } from '../../components/SimpleForm'
import { named } from '../../lib/named'
import { t } from '../../i18n'

type Editing = { kind: 'department'; d?: Department } | { kind: 'spec'; departmentId: number; s?: Specialization } | null

/** The departments, each with its specializations: what courses, people and study plans belong to. */
export function DepartmentsPage() {
  const departments = useDepartments()
  const specs = useSpecializations()
  const [editing, setEditing] = useState<Editing>(null)
  const save = useWrite((v: Values) => {
    const e = editing!
    const body = { code: v.code.trim(), name: v.name.trim() }
    if (e.kind === 'department') {
      return e.d ? { method: 'PUT', path: admin(`/departments/${e.d.id}`), body: { ...body, version: e.d.version } }
        : { method: 'POST', path: admin('/departments'), body }
    }
    return e.s ? { method: 'PUT', path: admin(`/specializations/${e.s.id}`), body: { ...body, departmentId: Number(v.departmentId), version: e.s.version } }
      : { method: 'POST', path: admin('/specializations'), body: { ...body, departmentId: e.departmentId } }
  })
  const remove = useWrite((path: string) => ({ method: 'DELETE', path: admin(path) }))
  const start = (e: Editing) => { save.reset(); setEditing(e) }
  const close = { onSuccess: () => setEditing(null) }

  const form = editing && (editing.kind === 'department' ? (
    <SimpleForm key={`d${editing.d?.id ?? 'new'}`} title={editing.d ? t('common.editName', { name: editing.d.name }) : t('dept.new')}
                submitLabel={editing.d ? t('common.saveChanges') : t('dept.create')} busy={save.isPending} error={save.error}
                onReload={editing.d && (() => setEditing({ kind: 'department', d: departments.data?.find((x) => x.id === editing.d?.id) ?? editing.d }))}
                initial={{ code: editing.d?.code ?? '', name: editing.d?.name ?? '' }}
                fields={[{ name: 'code', label: t('field.code'), required: true, maxLength: 20 }, { name: 'name', label: t('field.name'), required: true, maxLength: 150 }]}
                onSubmit={(v) => save.mutate(v, close)} onCancel={() => setEditing(null)} />
  ) : (
    <SimpleForm key={`s${editing.s?.id ?? `new${editing.departmentId}`}`} title={editing.s ? t('common.editName', { name: editing.s.name }) : t('dept.newSpec')}
                submitLabel={editing.s ? t('common.saveChanges') : t('dept.createSpec')} busy={save.isPending} error={save.error}
                onReload={editing.s && (() => setEditing({ ...editing, s: specs.data?.find((x) => x.id === editing.s?.id) ?? editing.s }))}
                initial={{ code: editing.s?.code ?? '', name: editing.s?.name ?? '', departmentId: String(editing.departmentId) }}
                fields={[
                  { name: 'code', label: t('field.code'), required: true, maxLength: 30 },
                  { name: 'name', label: t('field.name'), required: true, maxLength: 150 },
                  // Only when editing: a specialization can move to another department.
                  ...(editing.s ? [{ name: 'departmentId', label: t('field.department'), type: 'select' as const, required: true,
                                     options: (departments.data ?? []).map((d) => ({ value: String(d.id), label: d.name })) }] : []),
                ]}
                onSubmit={(v) => save.mutate(v, close)} onCancel={() => setEditing(null)} />
  ))

  return (
    <section>
      <div className="row-between">
        <h1>{t('menu.departments')}</h1>
        {!editing && <button type="button" onClick={() => start({ kind: 'department' })}>{t('dept.new')}</button>}
      </div>
      <p className="muted small">{t('dept.about')}</p>
      {editing?.kind === 'department' && !editing.d && form}
      {remove.isError && <p className="error" role="alert">{remove.error.message}</p>}
      {specs.isError && <p className="error" role="alert">{specs.error.message}</p>}
      <QueryState query={departments} empty={(d) => d.length === 0} emptyText={t('dept.none')}>
        {(list) => <div className="stack">{list.map((d) => {
          const own = (specs.data ?? []).filter((s) => s.departmentId === d.id)
          return (
            <article key={d.id} className="card" aria-label={d.name}>
              <div className="row-between">
                <h2>{d.name} <span className="muted small">{d.code}</span></h2>
                <span className="row">
                  <button type="button" className="link" onClick={() => start({ kind: 'department', d })} aria-label={named(t('common.edit'), d.name)}>{t('common.edit')}</button>
                  <ConfirmButton label={t('common.delete')} about={d.name} danger question={t('common.deletePlain', { name: d.name })} confirmLabel={t('common.delete')}
                                 busy={remove.isPending} onConfirm={() => remove.mutate(`/departments/${d.id}`)} />
                  <button type="button" className="link" onClick={() => start({ kind: 'spec', departmentId: d.id })} aria-label={named(t('dept.addSpec'), d.name)}>{t('dept.addSpec')}</button>
                </span>
              </div>
              {(editing?.kind === 'department' && editing.d?.id === d.id) || (editing?.kind === 'spec' && editing.departmentId === d.id) ? form : null}
              {!specs.data ? null : own.length === 0 ? <p className="muted small">{t('dept.noSpecs')}</p> : (
                <table aria-label={d.name}>
                  <thead><tr><th>{t('field.code')}</th><th>{t('person.specialization')}</th><th><span className="sr-only">{t('col.actions')}</span></th></tr></thead>
                  <tbody>
                    {own.map((s) => (
                      <tr key={s.id}>
                        <td>{s.code ?? '–'}</td><td>{s.name}</td>
                        <td className="actions">
                          <Link to={`/admin/study-plans?program=${s.id}`} aria-label={named(t('dept.plan'), s.name)}>{t('dept.plan')}</Link>
                          <button type="button" className="link" onClick={() => start({ kind: 'spec', departmentId: d.id, s })} aria-label={named(t('common.edit'), s.name)}>{t('common.edit')}</button>
                          <ConfirmButton label={t('common.delete')} about={s.name} danger question={t('common.deletePlain', { name: s.name })} confirmLabel={t('common.delete')}
                                         busy={remove.isPending} onConfirm={() => remove.mutate(`/specializations/${s.id}`)} />
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              )}
            </article>
          )
        })}</div>}
      </QueryState>
    </section>
  )
}
