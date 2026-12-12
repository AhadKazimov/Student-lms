import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { createMaterial, deleteMaterial, tkeys, updateMaterial, useSectionMaterials } from '../../api/teacherApi'
import type { MaterialInput } from '../../api/teacherTypes'
import type { Material } from '../../api/types'
import { ConfirmButton } from '../../components/ConfirmButton'
import { QueryState } from '../../components/QueryState'
import { FormError } from '../../components/FormError'
import { label } from '../../lib/format'

export function MaterialsTab({ sectionId }: { sectionId: number }) {
  const queryClient = useQueryClient()
  const query = useSectionMaterials(sectionId)
  const [editing, setEditing] = useState<Material | 'new' | null>(null)
  const refresh = () => queryClient.invalidateQueries({ queryKey: tkeys.materials(sectionId) })
  const save = useMutation({
    mutationFn: (m: MaterialInput) => editing && editing !== 'new'
      ? updateMaterial(editing.materialId, m, editing.version) : createMaterial(sectionId, m),
    onSuccess: async () => { await refresh(); setEditing(null) },
    onError: () => refresh(),
  })
  const remove = useMutation({ mutationFn: deleteMaterial, onSuccess: refresh })

  return (
    <>
      <div className="row-between">
        <p className="muted small">Students of this section see these under Materials.</p>
        {editing === null && <button type="button" onClick={() => { save.reset(); setEditing('new') }}>Post material</button>}
      </div>
      {editing !== null && (
        <MaterialForm key={editing === 'new' ? 'new' : editing.materialId} initial={editing === 'new' ? undefined : editing}
                      busy={save.isPending} error={save.error}
                      onReload={editing === 'new' ? undefined
                        : () => setEditing(query.data?.find((m) => m.materialId === editing.materialId) ?? editing)}
                      onSubmit={(m) => save.mutate(m)} onCancel={() => setEditing(null)} />
      )}
      {remove.isError && <p className="error" role="alert">{remove.error.message}</p>}
      <QueryState query={query} empty={(d) => d.length === 0} emptyText="Nothing posted yet.">
        {(list) => (
          <ul className="list plain">
            {list.map((m) => (
              <li key={m.materialId} className="card">
                <div className="row-between">
                  <span>
                    {m.fileUrl ? <a href={m.fileUrl} target="_blank" rel="noreferrer"><strong>{m.title}</strong></a>
                      : <strong>{m.title}</strong>}
                    {m.materialType && <span className="muted small"> {label(m.materialType)}</span>}
                  </span>
                  <span className="row">
                    <button type="button" className="link" onClick={() => { save.reset(); setEditing(m) }}>Edit</button>
                    <ConfirmButton label="Delete" danger question={`Delete “${m.title}”?`} confirmLabel="Delete"
                                   busy={remove.isPending} onConfirm={() => remove.mutate(m.materialId)} />
                  </span>
                </div>
                {m.description && <p className="muted">{m.description}</p>}
              </li>
            ))}
          </ul>
        )}
      </QueryState>
    </>
  )
}

function MaterialForm({ initial, busy, error, onSubmit, onCancel, onReload }: {
  initial?: Material
  busy: boolean
  error: string | Error | null
  onReload?: () => void
  onSubmit: (m: MaterialInput) => void
  onCancel: () => void
}) {
  const [title, setTitle] = useState(initial?.title ?? '')
  const [fileUrl, setFileUrl] = useState(initial?.fileUrl ?? '')
  const [materialType, setMaterialType] = useState(initial?.materialType ?? '')
  const [description, setDescription] = useState(initial?.description ?? '')
  const badLink = fileUrl.trim() !== '' && !/^https?:\/\/\S+$/i.test(fileUrl.trim())

  function submit(e: FormEvent) {
    e.preventDefault()
    onSubmit({ title, fileUrl, materialType, description })
  }

  return (
    <form className="card form-grid" onSubmit={submit} aria-label={initial ? 'Edit material' : 'New material'}>
      <label className="span-2">Title<input value={title} maxLength={200} onChange={(e) => setTitle(e.target.value)} /></label>
      <label>Link<input type="url" placeholder="https://…" value={fileUrl} onChange={(e) => setFileUrl(e.target.value)} /></label>
      <label>Kind (optional)<input placeholder="Slides, reading, video…" value={materialType} maxLength={50}
                                   onChange={(e) => setMaterialType(e.target.value)} /></label>
      <label className="span-2">Description (optional)
        <textarea rows={2} value={description} onChange={(e) => setDescription(e.target.value)} />
      </label>
      {badLink && <p className="error span-2">The link must start with http:// or https://</p>}
      <FormError error={error} onReload={onReload} className="span-2" />
      <div className="row span-2">
        <button type="submit" disabled={busy || !title.trim() || badLink}>{busy ? 'Saving…' : initial ? 'Save changes' : 'Post'}</button>
        <button type="button" className="link" onClick={onCancel}>Cancel</button>
      </div>
    </form>
  )
}
