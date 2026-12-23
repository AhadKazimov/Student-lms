import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { createAnnouncement, deleteAnnouncement, tkeys, updateAnnouncement, useSectionAnnouncements } from '../../api/teacherApi'
import type { Announcement } from '../../api/types'
import { AnnouncementText } from '../../components/AnnouncementText'
import { ConfirmButton } from '../../components/ConfirmButton'
import { FormError } from '../../components/FormError'
import { QueryState } from '../../components/QueryState'
import { useDraft } from '../../lib/useDraft'
import { named } from '../../lib/named'
import { t } from '../../i18n'

type Input = { title: string; text: string }

export function AnnouncementsTab({ sectionId }: { sectionId: number }) {
  const queryClient = useQueryClient()
  const query = useSectionAnnouncements(sectionId)
  const [draft, keepDraft] = useDraft<Input>(`announce.${sectionId}`)
  const [unsent, setUnsent] = useState(draft)
  const [editing, setEditing] = useState<Announcement | 'new' | null>(draft ? 'new' : null)
  const refresh = () => queryClient.invalidateQueries({ queryKey: tkeys.announcements(sectionId) })
  const forget = () => { keepDraft(null); setUnsent(null) }
  const save = useMutation({
    mutationFn: (a: Input) => editing && editing !== 'new'
      ? updateAnnouncement(editing.announcementId, a, editing.version) : createAnnouncement(sectionId, a),
    onSuccess: async () => {
      if (editing === 'new') forget()
      await refresh()
      setEditing(null)
    },
    onError: () => refresh(),
  })
  const remove = useMutation({ mutationFn: deleteAnnouncement, onSuccess: refresh })

  return (
    <>
      <div className="row-between">
        <p className="muted small">{t('ann.intro')}</p>
        {editing === null && <button type="button" onClick={() => { save.reset(); setEditing('new') }}>{t('ann.new')}</button>}
      </div>
      {editing !== null && (
        <AnnouncementForm key={editing === 'new' ? 'new' : editing.announcementId}
                          initial={editing === 'new' ? unsent ?? undefined : editing} isNew={editing === 'new'}
                          busy={save.isPending} error={save.error}
                          onChange={editing === 'new' ? (a) => keepDraft(a.title || a.text ? a : null) : undefined}
                          onReload={editing === 'new' ? undefined
                            : () => setEditing(query.data?.find((a) => a.announcementId === editing.announcementId) ?? editing)}
                          onSubmit={(a) => save.mutate(a)}
                          onCancel={() => { if (editing === 'new') forget(); setEditing(null) }} />
      )}
      {remove.isError && <p className="error" role="alert">{remove.error.message}</p>}
      <QueryState query={query} empty={(d) => d.length === 0} emptyText={t('ann.empty')}>
        {(list) => (
          <div className="stack">
            {list.map((a) => (
              <AnnouncementText key={a.announcementId} a={a}>
                <span className="row">
                  {/* Not while a new one is being written: switching would hide it. */}
                  {editing !== 'new' && (
                    <button type="button" className="link" onClick={() => { save.reset(); setEditing(a) }} aria-label={named(t('common.edit'), a.title)}>{t('common.edit')}</button>
                  )}
                  <ConfirmButton label={t('common.delete')} about={a.title} danger question={t('common.deleteQ', { name: a.title })} confirmLabel={t('common.delete')}
                                 busy={remove.isPending} onConfirm={() => remove.mutate(a.announcementId)} />
                </span>
              </AnnouncementText>
            ))}
          </div>
        )}
      </QueryState>
    </>
  )
}

function AnnouncementForm({ initial, isNew, busy, error, onChange, onSubmit, onCancel, onReload }: {
  initial?: Input
  isNew: boolean
  busy: boolean
  error: string | Error | null
  onChange?: (a: Input) => void
  onReload?: () => void
  onSubmit: (a: Input) => void
  onCancel: () => void
}) {
  const [title, setTitle] = useState(initial?.title ?? '')
  const [text, setText] = useState(initial?.text ?? '')

  function submit(e: FormEvent) {
    e.preventDefault()
    onSubmit({ title, text })
  }

  return (
    <form className="card form-grid" onSubmit={submit} aria-label={isNew ? t('ann.newTitle') : t('ann.edit')}>
      <label className="span-2">{t('field.title')}
        <input value={title} maxLength={200} onChange={(e) => { setTitle(e.target.value); onChange?.({ title: e.target.value, text }) }} />
      </label>
      <label className="span-2">{t('ann.text')}
        <textarea rows={5} value={text} maxLength={5000}
                  onChange={(e) => { setText(e.target.value); onChange?.({ title, text: e.target.value }) }} />
      </label>
      {!isNew && <p className="muted small span-2">{t('ann.editNote')}</p>}
      <FormError error={error} onReload={onReload} className="span-2" />
      <div className="row span-2">
        <button type="submit" disabled={busy || !title.trim() || !text.trim()}>
          {busy ? t('form.saving') : isNew ? t('mat.postShort') : t('common.saveChanges')}
        </button>
        <button type="button" className="link" onClick={onCancel}>{t('common.cancel')}</button>
      </div>
    </form>
  )
}
