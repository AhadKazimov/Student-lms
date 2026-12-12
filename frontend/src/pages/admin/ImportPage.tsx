import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useEmailCounts } from '../../api/emailApi'
import { checkImport, fetchTemplate, runImport, type ImportKind, type ImportResult } from '../../api/importApi'
import { ConfirmButton } from '../../components/ConfirmButton'
import { csvLine, downloadText } from '../../lib/download'

/** The columns of each kind, as the backend expects them (required ones first). */
const KINDS: Record<ImportKind, { label: string; one: string; required: string[]; optional: string[]; note: string }> = {
  students: {
    label: 'Students', one: 'student',
    required: ['firstName', 'lastName', 'email', 'universityNumber', 'specialization', 'admissionYear'], optional: [],
    note: 'specialization is its name or code. Each new student gets a one-time login code.',
  },
  teachers: {
    label: 'Teachers', one: 'teacher',
    required: ['firstName', 'lastName', 'email', 'department'], optional: ['specialization', 'academicTitle', 'officeNumber'],
    note: 'department is its code or name. Each new teacher gets a one-time login code.',
  },
  courses: {
    label: 'Courses', one: 'course',
    required: ['courseCode', 'courseName', 'department', 'credits'], optional: ['description'],
    note: 'department is its code or name. Import courses before the sections that use them.',
  },
  sections: {
    label: 'Sections', one: 'section',
    required: ['courseCode', 'semester', 'sectionCode'], optional: ['capacity'],
    note: 'courseCode must be an existing course and semester the name of an existing semester. An empty capacity means no limit.',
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
  const plural = (n: number) => `${n.toLocaleString()} ${n === 1 ? k.one : `${k.one}s`}`

  return (
    <section>
      <h1>Import</h1>
      <p className="muted">
        Add many records at once from a CSV file (from Excel: <em>Save as → CSV UTF-8</em>). First the file is checked
        and nothing is saved; then you import all rows, or none.
      </p>

      <div className="card stack">
        <label>
          What to import
          <select value={kind} disabled={run.isPending}
                  onChange={(e) => { setKind(e.target.value as ImportKind); reset() }}>
            {(Object.keys(KINDS) as ImportKind[]).map((key) => <option key={key} value={key}>{KINDS[key].label}</option>)}
          </select>
        </label>
        <p className="small">
          Columns: <code>{k.required.join(', ')}</code>
          {k.optional.length > 0 && <> · optional: {k.optional.join(', ')}</>}
          <br /><span className="muted">{k.note}</span>
        </p>
        <div className="row">
          <button type="button" className="link" onClick={() => template.mutate()} disabled={template.isPending}>
            Download the template
          </button>
        </div>
        {template.isError && <p className="error" role="alert">{template.error.message}</p>}
        <label>
          CSV file (up to 5 MB and 5,000 rows)
          <input key={inputKey} type="file" accept=".csv,text/csv" disabled={run.isPending}
                 onChange={(e) => choose(e.target.files?.[0] ?? null)} />
        </label>
      </div>

      {check.isPending && <p className="muted" role="status">Checking the file…</p>}
      {check.isError && <p className="error" role="alert">{check.error.message}</p>}

      {report && !run.isSuccess && (
        <div className="card stack" aria-label="Check">
          <h2>Check of {report.fileName}</h2>
          {report.fileProblems.length > 0 ? (
            <>
              <p className="error" role="alert">This file cannot be imported:</p>
              <ul>{report.fileProblems.map((p) => <li key={p}>{p}</li>)}</ul>
            </>
          ) : report.rows === 0 ? (
            <p className="error" role="alert">The file has a header but no rows.</p>
          ) : (
            <p role="status">
              {report.rows.toLocaleString()} {report.rows === 1 ? 'row' : 'rows'} checked:{' '}
              {report.okRows.toLocaleString()} OK
              {report.problems.length > 0 && <>, <strong>{(report.rows - report.okRows).toLocaleString()} with problems</strong></>}.
            </p>
          )}
          {report.problems.length > 0 && (
            <>
              <table>
                <thead><tr><th>Row</th><th>Problem</th></tr></thead>
                <tbody>
                  {report.problems.slice(0, SHOWN_PROBLEMS).map((p, i) => (
                    <tr key={i}><td>{p.row}</td><td>{p.message}</td></tr>
                  ))}
                </tbody>
              </table>
              {report.problems.length > SHOWN_PROBLEMS && (
                <p className="muted small">and {(report.problems.length - SHOWN_PROBLEMS).toLocaleString()} more problems.</p>
              )}
              <p className="muted">Fix the rows in the file and choose it again. Nothing has been saved.</p>
            </>
          )}
          {report.canImport && file && emailOn && accountsKind && (
            <label className="inline">
              <input type="checkbox" checked={emailCodes} onChange={(e) => setEmailCodes(e.target.checked)} />
              Also email each new account its login code
            </label>
          )}
          {report.canImport && file && (
            <div className="row">
              <ConfirmButton label={`Import ${plural(report.rows)}`} busy={run.isPending}
                             question={`Import all ${plural(report.rows)} from ${report.fileName}?`} confirmLabel="Import"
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
    <div className="card stack" aria-label="Imported">
      <p className="ok-text" role="status">Imported {what} from {result.fileName}.</p>
      {accounts.length > 0 && (
        <div className="notice stack">
          <p>
            <strong>Download the login codes now: they are shown only this once.</strong> Each new account logs in
            with its one-time code (valid for 24 hours) and then chooses a password.
          </p>
          {result.emailed > 0 && (
            <p>{result.emailed.toLocaleString()} of them are also being emailed to their users.</p>
          )}
          <p>The file contains login codes: hand them out, then delete it.</p>
          <div className="row">
            <button type="button" onClick={saveCodes}>Download {accounts.length.toLocaleString()} login codes</button>
            {saved && <span className="muted small">Downloaded.</span>}
          </div>
        </div>
      )}
      <div className="row">
        {accounts.length > 0 && !saved ? (
          <ConfirmButton label="Import another file" confirmLabel="Leave without them" onConfirm={onAnother}
                         question="The login codes have not been downloaded, and they cannot be shown again. Leave anyway?" />
        ) : (
          <button type="button" className="link" onClick={onAnother}>Import another file</button>
        )}
      </div>
    </div>
  )
}
