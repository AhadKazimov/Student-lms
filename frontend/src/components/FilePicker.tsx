import { useId, useState } from 'react'
import { ACCEPT, fileProblem, fileSize, MAX_FILES } from '../lib/files'
import { t } from '../i18n'

/** Chooses files to send with a form, checks them, and lists them until the form is sent. */
export function FilePicker({ files, onChange, taken = 0, disabled = false }: {
  files: File[]
  onChange: (files: File[]) => void
  /** Files already attached, which count towards the limit. */
  taken?: number
  disabled?: boolean
}) {
  const id = useId()
  const [problems, setProblems] = useState<string[]>([])

  function add(chosen: File[]) {
    const found = chosen.map(fileProblem).filter((p) => p !== null)
    const fresh = chosen.filter((f) => fileProblem(f) === null
      && !files.some((x) => x.name === f.name && x.size === f.size && x.lastModified === f.lastModified))
    const room = Math.max(0, MAX_FILES - taken - files.length)
    if (fresh.length > room) found.push(t('files.tooMany', { max: MAX_FILES }))
    setProblems(found)
    if (fresh.length > 0 && room > 0) onChange([...files, ...fresh.slice(0, room)])
  }

  return (
    <div className="file-picker">
      <label>
        {t('files.attach')}
        <input type="file" multiple accept={ACCEPT} aria-describedby={id} disabled={disabled}
               onChange={(e) => {
                 add([...(e.target.files ?? [])])
                 e.target.value = '' // so the same file can be chosen again after removing it
               }} />
      </label>
      <p id={id} className="muted small">{t('files.hint', { max: MAX_FILES })}</p>
      {files.length > 0 && (
        <ul className="files" aria-label={t('files.chosen')}>
          {files.map((f, i) => (
            <li key={`${f.name}-${f.size}-${f.lastModified}`}>
              {f.name} <span className="muted small">{fileSize(f.size)}</span>{' '}
              <button type="button" className="link" disabled={disabled} aria-label={t('files.removeName', { name: f.name })}
                      onClick={() => { setProblems([]); onChange(files.filter((_, j) => j !== i)) }}>{t('files.remove')}</button>
            </li>
          ))}
        </ul>
      )}
      {problems.map((p) => <p key={p} className="error" role="alert">{p}</p>)}
    </div>
  )
}
