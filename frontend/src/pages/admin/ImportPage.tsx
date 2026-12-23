import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useEmailCounts } from '../../api/emailApi'
import { checkImport, fetchTemplate, runImport, type ImportKind, type ImportResult } from '../../api/importApi'
import { ConfirmButton } from '../../components/ConfirmButton'
import { csvLine, downloadText } from '../../lib/download'
import { locale, t, tAny, tn } from '../../i18n'
import { Rich } from '../../i18n/rich'

/** The columns of each kind, as the backend expects them (required ones first). */
/** Texts: import.kind.<kind> (its name), import.note.<kind>, and the counted import.n.<kind>. */
const KINDS: Record<ImportKind, { required: string[]; optional: string[] }> = {
  students: {
    required: ['firstName', 'lastName', 'email', 'universityNumber', 'specialization', 'admissionYear'], optional: [],
  },
  teachers: {
    required: ['firstName', 'lastName', 'email', 'department'], optional: ['specialization', 'academicTitle', 'officeNumber'],
  },
  courses: {
    required: ['courseCode', 'courseName', 'department', 'credits'], optional: ['description'],
  },
  sections: {
    required: ['courseCode', 'semester', 'sectionCode'], optional: ['capacity'],
  },
}
const SHOWN_PROBLEMS = 200

export function ImportPage() {
  const queryClient = useQueryClient()
  const [kind, setKind] = useState<ImportKind>('students')
  const [file, setFile] = useState<File | null>(null)
  const [inputKey, setInputKey] = useState(0)
  const [emailCodes, setEmailCodes] = useState(false)
  const emailOn = useEmailCounts().data?.emailEnabled === true
  const accountsKind = kind === 'students' || kind === 'teachers'
  const check = useMutation({ mutationFn: (f: File) => checkImport(kind, f) })
  const run = useMutation({
    mutationFn: (f: File) => runImport(kind, f, emailOn && accountsKind && emailCodes),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['a'] }),
  })
  const template = useMutation({
    mutationFn: () => fetchTemplate(kind),
    onSuccess: (text) => downloadText(`${kind}-template.csv`, text),
  })
  const k = KINDS[kind]

  function reset() {
    setFile(null)
    setInputKey((n) => n + 1)
    check.reset()
    run.reset()
  }

  function choose(f: File | null) {
    run.reset()
    setFile(f)
    if (f) check.mutate(f)
    else check.reset()
  }

  const report = check.data
  const plural = (n: number) => tn(`import.n.${kind}`, n, { n: n.toLocaleString(locale()) })

  return (
    <section>
      <h1>{t('menu.import')}</h1>
      <p className="muted">
        <Rich k="import.intro" values={{ excel: <em>{t('import.excel')}</em> }} />
      </p>

      <div className="card stack">
        <label>
          {t('import.what')}
          <select value={kind} disabled={run.isPending}
                  onChange={(e) => { setKind(e.target.value as ImportKind); reset() }}>
            {(Object.keys(KINDS) as ImportKind[]).map((key) => <option key={key} value={key}>{tAny(`import.kind.${key}`)}</option>)}
          </select>
        </label>
        <p className="small">
          {t('import.columns')} <code>{k.required.join(', ')}</code>
          {k.optional.length > 0 && <> · {t('import.optional')} {k.optional.join(', ')}</>}
          <br /><span className="muted">{tAny(`import.note.${kind}`)}</span>
        </p>
        <div className="row">
          <button type="button" className="link" onClick={() => template.mutate()} disabled={template.isPending}>
            {t('import.template')}
          </button>
        </div>
        {template.isError && <p className="error" role="alert">{template.error.message}</p>}
        <label>
          {t('import.file')}
          <input key={inputKey} type="file" accept=".csv,text/csv" disabled={run.isPending}
                 onChange={(e) => choose(e.target.files?.[0] ?? null)} />
        </label>
      </div>

      {check.isPending && <p className="muted" role="status">{t('import.checking')}</p>}
      {check.isError && <p className="error" role="alert">{check.error.message}</p>}

      {report && !run.isSuccess && (
        <div className="card stack" role="group" aria-label={t('import.check')}>
          <h2>{t('import.checkOf', { file: report.fileName })}</h2>
          {report.fileProblems.length > 0 ? (
            <>
              <p className="error" role="alert">{t('import.cannot')}</p>
              <ul>{report.fileProblems.map((p) => <li key={p}>{p}</li>)}</ul>
            </>
          ) : report.rows === 0 ? (
            <p className="error" role="alert">{t('import.noRows')}</p>
          ) : (
            <p role="status">
              {tn('import.checked', report.rows, { n: report.rows.toLocaleString(locale()) })}{' '}
              {t('import.ok', { n: report.okRows.toLocaleString(locale()) })}
              {report.problems.length > 0 && <>, <strong>{t('import.withProblems', { n: (report.rows - report.okRows).toLocaleString(locale()) })}</strong></>}.
            </p>
          )}
          {report.problems.length > 0 && (
            <>
              <table aria-label={t('import.checkOf', { file: report.fileName })}>
                <thead><tr><th>{t('import.row')}</th><th>{t('import.problem')}</th></tr></thead>
                <tbody>
                  {report.problems.slice(0, SHOWN_PROBLEMS).map((p, i) => (
                    <tr key={i}><td>{p.row}</td><td>{p.message}</td></tr>
                  ))}
                </tbody>
              </table>
              {report.problems.length > SHOWN_PROBLEMS && (
                <p className="muted small">{t('import.moreProblems', { n: (report.problems.length - SHOWN_PROBLEMS).toLocaleString(locale()) })}</p>
              )}
              <p className="muted">{t('import.fix')}</p>
            </>
          )}
          {report.canImport && file && emailOn && accountsKind && (
            <label className="inline">
              <input type="checkbox" checked={emailCodes} onChange={(e) => setEmailCodes(e.target.checked)} />
              {t('import.emailCodes')}
            </label>
          )}
          {report.canImport && file && (
            <div className="row">
              <ConfirmButton label={t('import.importN', { what: plural(report.rows) })} busy={run.isPending}
                             question={t('import.importQ', { what: plural(report.rows), file: report.fileName })} confirmLabel={t('import.import')}
                             onConfirm={() => run.mutate(file)} />
            </div>
          )}
          {run.isError && <p className="error" role="alert">{run.error.message}</p>}
        </div>
      )}

      {run.isSuccess && <Imported result={run.data} what={plural(run.data.imported)} onAnother={reset} />}
    </section>
  )
}

function Imported({ result, what, onAnother }: { result: ImportResult; what: string; onAnother: () => void }) {
  const [saved, setSaved] = useState(false)
  const accounts = result.accounts

  function saveCodes() {
    const lines = [csvLine(['firstName', 'lastName', 'email', 'universityNumber', 'loginCode', 'validUntil']),
      ...accounts.map((a) => csvLine([a.firstName, a.lastName, a.email, a.universityNumber, a.code, a.expiresAt]))]
    downloadText(`login-codes-${result.kind}.csv`, lines.join('\r\n') + '\r\n')
    setSaved(true)
  }

  return (
    <div className="card stack" role="group" aria-label={t('import.imported')}>
      <p className="ok-text" role="status">{t('import.importedWhat', { what, file: result.fileName })}</p>
      {accounts.length > 0 && (
        <div className="notice stack">
          <p>
            <strong>{t('import.codesNow')}</strong> {t('import.codesHow')}
          </p>
          {result.emailed > 0 && (
            <p>{t('import.emailed', { n: result.emailed.toLocaleString(locale()) })}</p>
          )}
          <p>{t('import.handOut')}</p>
          <div className="row">
            <button type="button" onClick={saveCodes}>{tn('import.downloadCodes', accounts.length, { n: accounts.length.toLocaleString(locale()) })}</button>
            {saved && <span className="muted small">{t('import.downloaded')}</span>}
          </div>
        </div>
      )}
      <div className="row">
        {accounts.length > 0 && !saved ? (
          <ConfirmButton label={t('import.another')} confirmLabel={t('import.leave')} onConfirm={onAnother}
                         question={t('import.leaveQ')} />
        ) : (
          <button type="button" className="link" onClick={onAnother}>{t('import.another')}</button>
        )}
      </div>
    </div>
  )
}
