import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useId, useState, type FormEvent } from 'react'
import { createMaterial, deleteMaterial, tkeys, updateMaterial, useSectionMaterials } from '../../api/teacherApi'
import type { MaterialInput } from '../../api/teacherTypes'
import type { Material } from '../../api/types'
import { ConfirmButton } from '../../components/ConfirmButton'
import { FileList } from '../../components/FileList'
import { FilePicker } from '../../components/FilePicker'
import { QueryState } from '../../components/QueryState'
import { FormError } from '../../components/FormError'
import { fileSize } from '../../lib/files'
import { label } from '../../lib/format'
import { named } from '../../lib/named'
import { t } from '../../i18n'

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
        <p className="muted small">{t('mat.intro')}</p>
        {editing === null && <button type="button" onClick={() => { save.reset(); setEditing('new') }}>{t('mat.post')}</button>}
      </div>
      {editing !== null && (
        <MaterialForm key={editing === 'new' ? 'new' : editing.materialId} initial={editing === 'new' ? undefined : editing}
                      busy={save.isPending} error={save.error}
                      onReload={editing === 'new' ? undefined
                        : () => setEditing(query.data?.find((m) => m.materialId === editing.materialId) ?? editing)}
                      onSubmit={(m) => save.mutate(m)} onCancel={() => setEditing(null)} />
      )}
      {remove.isError && <p className="error" role="alert">{remove.error.message}</p>}
      <QueryState query={query} empty={(d) => d.length === 0} emptyText={t('mat.empty')}>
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
                    <button type="button" className="link" onClick={() => { save.reset(); setEditing(m) }} aria-label={named(t('common.edit'), m.title)}>{t('common.edit')}</button>
                    <ConfirmButton label={t('common.delete')} about={m.title} danger question={t('common.deleteQ', { name: m.title })} confirmLabel={t('common.delete')}
                                   busy={remove.isPending} onConfirm={() => remove.mutate(m.materialId)} />
                  </span>
                </div>
                {m.description && <p className="muted">{m.description}</p>}
                <FileList files={m.files} />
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
  const [files, setFiles] = useState<File[]>([])
  const [removed, setRemoved] = useState<number[]>([])
  const attached = (initial?.files ?? []).filter((f) => !removed.includes(f.id))
  const problemId = useId()
  const badLink = fileUrl.trim() !== '' && !/^https?:\/\/\S+$/i.test(fileUrl.trim())

  function submit(e: FormEvent) {
    e.preventDefault()
    // Only files that are still there: after a reload, a colleague may have removed one too.
    const removeFiles = (initial?.files ?? []).map((f) => f.id).filter((id) => removed.includes(id))
    onSubmit({ title, fileUrl, materialType, description, files, removeFiles })
  }

  return (
    <form className="card form-grid" onSubmit={submit} aria-label={initial ? t('mat.edit') : t('mat.newTitle')}>
      <label className="span-2">{t('field.title')}<input value={title} maxLength={200} onChange={(e) => setTitle(e.target.value)} /></label>
      <label>{t('field.link')}<input type="url" placeholder="https://…" value={fileUrl} aria-invalid={badLink}
                                   aria-describedby={badLink ? problemId : undefined} onChange={(e) => setFileUrl(e.target.value)} /></label>
      <label>{t('mat.kind')}<input placeholder={t('mat.kindPlaceholder')} value={materialType} maxLength={50}
                                   onChange={(e) => setMaterialType(e.target.value)} /></label>
      <label className="span-2">{t('field.descriptionOpt')}
        <textarea rows={2} maxLength={10_000} value={description} onChange={(e) => setDescription(e.target.value)} />
      </label>
      <div className="span-2">
        {attached.length > 0 && (
          <>
            <strong>{t('files.attached')}</strong>
            <ul className="files" aria-label={t('files.attached')}>
              {attached.map((f) => (
                <li key={f.id}>
                  {f.name} <span className="muted small">{fileSize(f.size)}</span>{' '}
                  <button type="button" className="link" disabled={busy} aria-label={t('files.removeName', { name: f.name })}
                          onClick={() => setRemoved([...removed, f.id])}>{t('files.remove')}</button>
                </li>
              ))}
            </ul>
          </>
        )}
        {removed.length > 0 && <p className="notice small" role="status">{t('files.removedOnSave')}</p>}
        <FilePicker files={files} onChange={setFiles} taken={attached.length} disabled={busy} />
      </div>
      {badLink && <p id={problemId} className="error span-2" role="alert">{t('course.linkInvalid')}</p>}
      <FormError error={error} onReload={onReload} className="span-2" />
      <div className="row span-2">
        <button type="submit" disabled={busy || !title.trim() || badLink}>{busy ? t('form.saving') : initial ? t('common.saveChanges') : t('mat.postShort')}</button>
        <button type="button" className="link" onClick={onCancel}>{t('common.cancel')}</button>
      </div>
    </form>
  )
}
