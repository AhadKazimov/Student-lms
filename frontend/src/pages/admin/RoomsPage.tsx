import { useState } from 'react'
import { admin, opt, optNum, useBuildings, useClassrooms, useWrite } from '../../api/adminApi'
import type { Building, Classroom } from '../../api/adminTypes'
import { ConfirmButton } from '../../components/ConfirmButton'
import { QueryState } from '../../components/QueryState'
import { SimpleForm, type Values } from '../../components/SimpleForm'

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
    <SimpleForm key={`b${editing.b?.id ?? 'new'}`} title={editing.b ? `Edit ${editing.b.name}` : 'New building'}
                submitLabel={editing.b ? 'Save changes' : 'Create building'} busy={save.isPending}
                error={save.error}
                onReload={editing.b && (() => setEditing({ kind: 'building', b: buildings.data?.find((x) => x.id === editing.b?.id) ?? editing.b }))}
                initial={{ name: editing.b?.name ?? '', address: editing.b?.address ?? '' }}
                fields={[{ name: 'name', label: 'Name', required: true, maxLength: 100 }, { name: 'address', label: 'Address', maxLength: 255 }]}
                onSubmit={(v) => save.mutate(v, close)} onCancel={() => setEditing(null)} />
  ) : (
    <SimpleForm key={`r${editing.r?.id ?? 'new'}`} title={editing.r ? `Edit room ${editing.r.roomNumber}` : 'New room'}
                submitLabel={editing.r ? 'Save changes' : 'Create room'} busy={save.isPending}
                error={save.error}
                onReload={editing.r && (() => setEditing({ ...editing, r: rooms.data?.find((x) => x.id === editing.r?.id) ?? editing.r }))}
                initial={{ roomNumber: editing.r?.roomNumber ?? '', capacity: editing.r?.capacity == null ? '' : String(editing.r.capacity), roomType: editing.r?.roomType ?? '' }}
                fields={[
                  { name: 'roomNumber', label: 'Room number', required: true, maxLength: 20 },
                  { name: 'capacity', label: 'Seats', type: 'number', min: 1 },
                  { name: 'roomType', label: 'Kind', placeholder: 'Lecture hall, lab…', maxLength: 50 },
                ]}
                onSubmit={(v) => save.mutate(v, close)} onCancel={() => setEditing(null)} />
  ))

  return (
    <section>
      <div className="row-between">
        <h1>Rooms</h1>
        {!editing && <button type="button" onClick={() => start({ kind: 'building' })}>New building</button>}
      </div>
      {editing?.kind === 'building' && !editing.b && form}
      {remove.isError && <p className="error" role="alert">{remove.error.message}</p>}
      <QueryState query={buildings} empty={(d) => d.length === 0} emptyText="No buildings yet.">
        {(list) => list.map((b) => {
          const own = (rooms.data ?? []).filter((r) => r.buildingId === b.id)
          return (
            <article key={b.id} className="card" aria-label={b.name}>
              <div className="row-between">
                <h2>{b.name} {b.address && <span className="muted small">{b.address}</span>}</h2>
                <span className="row">
                  <button type="button" className="link" onClick={() => start({ kind: 'building', b })}>Edit</button>
                  <ConfirmButton label="Delete" danger question={`Delete ${b.name}?`} confirmLabel="Delete" busy={remove.isPending}
                                 onConfirm={() => remove.mutate({ path: `/buildings/${b.id}` })} />
                  <button type="button" className="link" onClick={() => start({ kind: 'room', buildingId: b.id })}>Add room</button>
                </span>
              </div>
              {(editing?.kind === 'building' && editing.b?.id === b.id) || (editing?.kind === 'room' && editing.buildingId === b.id) ? form : null}
              {own.length === 0 ? <p className="muted small">No rooms yet.</p> : (
                <table>
                  <thead><tr><th>Room</th><th>Seats</th><th>Kind</th><th /></tr></thead>
                  <tbody>
                    {own.map((r) => (
                      <tr key={r.id}>
                        <td>{r.roomNumber}</td><td>{r.capacity ?? '–'}</td><td>{r.roomType ?? '–'}</td>
                        <td className="actions">
                          <button type="button" className="link" onClick={() => start({ kind: 'room', buildingId: b.id, r })}>Edit</button>
                          <ConfirmButton label="Delete" danger question={`Delete room ${r.roomNumber}?`} confirmLabel="Delete"
                                         busy={remove.isPending} onConfirm={() => remove.mutate({ path: `/classrooms/${r.id}` })} />
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              )}
            </article>
          )
        })}
      </QueryState>
    </section>
  )
}
