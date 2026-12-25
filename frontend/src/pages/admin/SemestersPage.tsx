import { useState } from 'react'
import { admin, optNum, useAcademicYears, useSemesters, useWrite } from '../../api/adminApi'
import type { AcademicYear, Semester } from '../../api/adminTypes'
import { ConfirmButton } from '../../components/ConfirmButton'
import { QueryState } from '../../components/QueryState'
import { SimpleForm, type Values } from '../../components/SimpleForm'
import { date } from '../../lib/format'
import { named } from '../../lib/named'
import { t } from '../../i18n'

type Editing = { kind: 'year'; y?: AcademicYear } | { kind: 'semester'; yearId: number; s?: Semester } | null

const dateFields = () => [
  { name: 'startDate', label: t('sem.starts'), type: 'date' as const, required: true },
  { name: 'endDate', label: t('sem.ends'), type: 'date' as const, required: true },
]
const endAfterStart = (v: Values) => v.startDate && v.endDate && v.endDate <= v.startDate ? t('sem.endAfterStart') : null
const semesterCheck = (v: Values) => endAfterStart(v)
  ?? (v.dropDeadline && ((v.startDate && v.dropDeadline < v.startDate) || (v.endDate && v.dropDeadline > v.endDate))
    ? t('sem.dropInside') : null)

export function SemestersPage() {
  const years = useAcademicYears()
  const semesters = useSemesters()
  const [editing, setEditing] = useState<Editing>(null)
  const save = useWrite((v: Values) => {
    const dates = { startDate: v.startDate, endDate: v.endDate }
    if (editing?.kind === 'year') {
      const body = { name: v.name.trim(), ...dates }
      return editing.y ? { method: 'PUT', path: admin(`/academic-years/${editing.y.id}`), body: { ...body, version: editing.y.version } } : { method: 'POST', path: admin('/academic-years'), body }
    }
    const e = editing as Extract<Editing, { kind: 'semester' }>
    const body = { academicYearId: e.yearId, name: v.name.trim(), ...dates, dropDeadline: v.dropDeadline || null, creditLimit: optNum(v.creditLimit) }
    return e.s ? { method: 'PUT', path: admin(`/semesters/${e.s.id}`), body: { ...body, version: e.s.version } } : { method: 'POST', path: admin('/semesters'), body }
  })
  const remove = useWrite((id: number) => ({ method: 'DELETE', path: admin(`/semesters/${id}`) }))
  const start = (e: Editing) => { save.reset(); setEditing(e) }

  const form = editing && (
    <SimpleForm key={editing.kind === 'year' ? `y${editing.y?.id ?? 'new'}` : `s${editing.s?.id ?? 'new'}`}
                title={editing.kind === 'year' ? (editing.y ? t('common.editName', { name: editing.y.name }) : t('sem.newYear'))
                  : (editing.s ? t('common.editName', { name: editing.s.name }) : t('sem.newSemester'))}
                submitLabel={t('common.save')} busy={save.isPending} error={save.error}
                onReload={editing.kind === 'year'
                  ? editing.y && (() => setEditing({ kind: 'year', y: years.data?.find((x) => x.id === editing.y?.id) ?? editing.y }))
                  : editing.s && (() => setEditing({ ...editing, s: semesters.data?.find((x) => x.id === editing.s?.id) ?? editing.s }))}
                initial={editing.kind === 'year'
                  ? { name: editing.y?.name ?? '', startDate: editing.y?.startDate ?? '', endDate: editing.y?.endDate ?? '' }
                  : { name: editing.s?.name ?? '', startDate: editing.s?.startDate ?? '', endDate: editing.s?.endDate ?? '',
                     dropDeadline: editing.s?.dropDeadline ?? '',
                     creditLimit: editing.s ? String(editing.s.creditLimit ?? '') : '19' }}
                fields={[{ name: 'name', label: t('field.name'), required: true, maxLength: editing.kind === 'year' ? 20 : 30,
                           placeholder: editing.kind === 'year' ? '2027-2028' : t('sem.namePlaceholder') }, ...dateFields(),
                         ...(editing.kind === 'semester'
                           ? [{ name: 'dropDeadline', label: t('sem.dropDeadline'), type: 'date' as const, hint: t('sem.dropDeadlineHint') },
                              { name: 'creditLimit', label: t('sem.creditLimit'), type: 'number' as const, min: 1, max: 100, hint: t('sem.creditLimitHint') }]
                           : [])]}
                check={editing.kind === 'year' ? endAfterStart : semesterCheck}
                onSubmit={(v) => save.mutate(v, { onSuccess: () => setEditing(null) })} onCancel={() => setEditing(null)} />
  )

  return (
    <section>
      <div className="row-between">
        <h1>{t('menu.semesters')}</h1>
        {!editing && <button type="button" onClick={() => start({ kind: 'year' })}>{t('sem.newYear')}</button>}
      </div>
      <p className="muted small">{t('sem.rule')}</p>
      {editing?.kind === 'year' && !editing.y && form}
      {remove.isError && <p className="error" role="alert">{remove.error.message}</p>}
      {semesters.isError && <p className="error" role="alert">{semesters.error.message}</p>}
      <QueryState query={years} empty={(d) => d.length === 0} emptyText={t('sem.noYears')}>
        {(list) => list.map((y) => {
          const own = (semesters.data ?? []).filter((s) => s.academicYearId === y.id)
            .sort((a, b) => (a.startDate ?? '').localeCompare(b.startDate ?? ''))
          return (
            <article key={y.id} className="card" aria-label={y.name}>
              <div className="row-between">
                <h2>{y.name} <span className="muted small">{date(y.startDate)} – {date(y.endDate)}</span></h2>
                <span className="row">
                  <button type="button" className="link" onClick={() => start({ kind: 'year', y })} aria-label={named(t('common.edit'), y.name)}>{t('common.edit')}</button>
                  <button type="button" className="link" onClick={() => start({ kind: 'semester', yearId: y.id })} aria-label={named(t('sem.add'), y.name)}>{t('sem.add')}</button>
                </span>
              </div>
              {(editing?.kind === 'year' && editing.y?.id === y.id) || (editing?.kind === 'semester' && editing.yearId === y.id) ? form : null}
              {!semesters.data ? null : own.length === 0 ? <p className="muted small">{t('sem.none')}</p> : (
                <ul className="list plain">
                  {own.map((s) => (
                    <li key={s.id} className="row-between">
                      <span><strong>{s.name}</strong> <span className="muted">{date(s.startDate)} – {date(s.endDate)}</span>
                        {s.dropUntil && <span className="muted small"> · {t(s.dropDeadline ? 'sem.dropUntil' : 'sem.dropUntilDefault', { date: date(s.dropUntil) })}</span>}
                        {s.creditLimit != null && <span className="muted small"> · {t('sem.upTo', { n: s.creditLimit })}</span>}</span>
                      <span className="row">
                        <button type="button" className="link" onClick={() => start({ kind: 'semester', yearId: y.id, s })} aria-label={named(t('common.edit'), s.name)}>{t('common.edit')}</button>
                        <ConfirmButton label={t('common.delete')} about={s.name} danger question={t('common.deletePlain', { name: s.name })} confirmLabel={t('common.delete')}
                                       busy={remove.isPending} onConfirm={() => remove.mutate(s.id)} />
                      </span>
                    </li>
                  ))}
                </ul>
              )}
            </article>
          )
        })}
      </QueryState>
    </section>
  )
}
