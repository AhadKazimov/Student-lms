import { useMutation } from '@tanstack/react-query'
import { fetchFile } from '../api/client'
import type { FileRef } from '../api/types'
import { downloadBlob } from '../lib/download'
import { fileSize } from '../lib/files'
import { t } from '../i18n'

/** The files of some work, a material or an exam paper; each downloads when clicked (a plain link could not send the login). */
export function FileList({ files }: { files: FileRef[] }) {
  const mutation = useMutation({
    mutationFn: async (f: FileRef) => downloadBlob(f.name, await fetchFile(`/api/files/${f.id}`)),
  })
  if (files.length === 0) return null
  return (
    <>
      <ul className="files" aria-label={t('files.title')}>
        {files.map((f) => (
          <li key={f.id}>
            <button type="button" className="link" disabled={mutation.isPending && mutation.variables.id === f.id}
                    aria-label={t('files.download', { name: f.name })} onClick={() => mutation.mutate(f)}>{f.name}</button>
            <span className="muted small"> {fileSize(f.size)}</span>
          </li>
        ))}
      </ul>
      {mutation.isError && <p className="error" role="alert">{mutation.error.message}</p>}
    </>
  )
}
