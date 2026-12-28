import { useState } from 'react'
import { admin, opt, optNum, useBuildings, useClassrooms, useWrite } from '../../api/adminApi'
import type { Building, Classroom } from '../../api/adminTypes'
import { ConfirmButton } from '../../components/ConfirmButton'
import { QueryState } from '../../components/QueryState'
import { SimpleForm, type Values } from '../../components/SimpleForm'
import { named } from '../../lib/named'
import { t } from '../../i18n'

type Editing = { kind: 'building'; b?: Building } | { kind: 'room'; buildingId: number; r?: Classroom } | null

export function RoomsPage() {
  const buildings = useBuildings()
  const rooms = useClassrooms()
  const [editing, setEditing] = useState<Editing>(null)
  const save = useWrite((v: Values) => {
    if (editing?.kind === 'building') {
      const body = { name: v.name.trim(), address: opt(v.address) }
      return editing.b ? { method: 'PUT', path: admin(`/buildings/${editing.b.id}`), body: { ...body, version: editing.b.version } } : { method: 'POST', path: admin('/buildings'), body }
    }
    const e = editing as Extract<Editing, { kind: 'room' }>
    const body = { buildingId: e.buildingId, roomNumber: v.roomNumber.trim(), capacity: optNum(v.capacity), roomType: opt(v.roomType) }
    return e.r ? { method: 'PUT', path: admin(`/classrooms/${e.r.id}`), body: { ...body, version: e.r.version } } : { method: 'POST', path: admin('/classrooms'), body }
  })
  const remove = useWrite((v: { path: string }) => ({ method: 'DELETE', path: admin(v.path) }))
  const start = (e: Editing) => { save.reset(); setEditing(e) }
  const close = { onSuccess: () => setEditing(null) }

  const form = editing && (editing.kind === 'building' ? (
    <SimpleForm key={`b${editing.b?.id ?? 'new'}`} title={editing.b ? t('common.editName', { name: editing.b.name }) : t('rooms.newBuilding')}
                submitLabel={editing.b ? t('common.saveChanges') : t('rooms.createBuilding')} busy={save.isPending}
                error={save.error}
                onReload={editing.b && (() => setEditing({ kind: 'building', b: buildings.data?.find((x) => x.id === editing.b?.id) ?? editing.b }))}
                initial={{ name: editing.b?.name ?? '', address: editing.b?.address ?? '' }}
                fields={[{ name: 'name', label: t('field.name'), required: true, maxLength: 100 }, { name: 'address', label: t('rooms.address'), maxLength: 255 }]}
                onSubmit={(v) => save.mutate(v, close)} onCancel={() => setEditing(null)} />
  ) : (
    <SimpleForm key={`r${editing.r?.id ?? 'new'}`} title={editing.r ? t('rooms.editRoom', { room: editing.r.roomNumber }) : t('rooms.newRoom')}
                submitLabel={editing.r ? t('common.saveChanges') : t('rooms.createRoom')} busy={save.isPending}
                error={save.error}
                onReload={editing.r && (() => setEditing({ ...editing, r: rooms.data?.find((x) => x.id === editing.r?.id) ?? editing.r }))}
                initial={{ roomNumber: editing.r?.roomNumber ?? '', capacity: editing.r?.capacity == null ? '' : String(editing.r.capacity), roomType: editing.r?.roomType ?? '' }}
                fields={[
                  { name: 'roomNumber', label: t('rooms.number'), required: true, maxLength: 20 },
                  { name: 'capacity', label: t('rooms.seats'), type: 'number', min: 1 },
                  { name: 'roomType', label: t('email.kind'), placeholder: t('rooms.kindPlaceholder'), maxLength: 50 },
                ]}
                onSubmit={(v) => save.mutate(v, close)} onCancel={() => setEditing(null)} />
  ))

  return (
    <section>
      <div className="row-between">
        <h1>{t('menu.rooms')}</h1>
        {!editing && <button type="button" onClick={() => start({ kind: 'building' })}>{t('rooms.newBuilding')}</button>}
      </div>
      {editing?.kind === 'building' && !editing.b && form}
      {remove.isError && <p className="error" role="alert">{remove.error.message}</p>}
      {rooms.isError && <p className="error" role="alert">{rooms.error.message}</p>}
      <QueryState query={buildings} empty={(d) => d.length === 0} emptyText={t('rooms.noBuildings')}>
        {(list) => <div className="stack">{list.map((b) => {
          const own = (rooms.data ?? []).filter((r) => r.buildingId === b.id)
          return (
            <article key={b.id} className="card" aria-label={b.name}>
              <div className="row-between">
                <h2>{b.name} {b.address && <span className="muted small">{b.address}</span>}</h2>
                <span className="row">
                  <button type="button" className="link" onClick={() => start({ kind: 'building', b })} aria-label={named(t('common.edit'), b.name)}>{t('common.edit')}</button>
                  <ConfirmButton label={t('common.delete')} about={b.name} danger question={t('common.deletePlain', { name: b.name })} confirmLabel={t('common.delete')} busy={remove.isPending}
                                 onConfirm={() => remove.mutate({ path: `/buildings/${b.id}` })} />
                  <button type="button" className="link" onClick={() => start({ kind: 'room', buildingId: b.id })} aria-label={named(t('rooms.add'), b.name)}>{t('rooms.add')}</button>
                </span>
              </div>
              {(editing?.kind === 'building' && editing.b?.id === b.id) || (editing?.kind === 'room' && editing.buildingId === b.id) ? form : null}
              {!rooms.data ? null : own.length === 0 ? <p className="muted small">{t('rooms.none')}</p> : (
                <table aria-label={b.name}>
                  <thead><tr><th>{t('rooms.room')}</th><th>{t('rooms.seats')}</th><th>{t('email.kind')}</th><th><span className="sr-only">{t('col.actions')}</span></th></tr></thead>
                  <tbody>
                    {own.map((r) => (
                      <tr key={r.id}>
                        <td>{r.roomNumber}</td><td>{r.capacity ?? '–'}</td><td>{r.roomType ?? '–'}</td>
                        <td className="actions">
                          <button type="button" className="link" onClick={() => start({ kind: 'room', buildingId: b.id, r })} aria-label={named(t('common.edit'), `${b.name} ${r.roomNumber}`)}>{t('common.edit')}</button>
                          <ConfirmButton label={t('common.delete')} about={`${b.name} ${r.roomNumber}`} danger question={t('rooms.deleteQ', { room: r.roomNumber })} confirmLabel={t('common.delete')}
                                         busy={remove.isPending} onConfirm={() => remove.mutate({ path: `/classrooms/${r.id}` })} />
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
