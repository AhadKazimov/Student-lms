import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { checkScores, saveScores, tkeys } from '../../api/teacherApi'
import type { AssessmentSubmissions, SheetRow } from '../../api/teacherTypes'
import { ConfirmButton } from '../../components/ConfirmButton'
import { FormError } from '../../components/FormError'
import { csvLine, downloadText } from '../../lib/download'
import { num } from '../../lib/format'
import { language, t, tn } from '../../i18n'

/** The class as a sheet to fill in, with the grades so far. Excel in Azerbaijani and Russian expects ; and 8,5. */
function classSheet(d: AssessmentSubmissions): string {
  const local = language() !== 'en'
  const line = (cells: (string | null)[]) => csvLine(cells, local ? ';' : ',')
  const score = (n: number | null) => n == null ? null : local ? String(n).replace('.', ',') : String(n)
  // The mark at the start tells Excel that the file is UTF-8.
  return '\uFEFF' + [line(['universityNumber', 'name', 'score', 'feedback']),
    ...d.rows.filter((r) => r.universityNumber)
      .map((r) => line([r.universityNumber, r.studentName, score(r.score), r.feedback]))].join('\r\n') + '\r\n'
}

const RANK = { PROBLEM: 0, CHANGED: 1, NEW: 2, NOT_IN_SECTION: 3, SAME: 4, NO_SCORE: 5 }

/** Grades a whole assessment from a CSV file: choose it, look at what would change, save. */
export function ScoreUpload({ d, onSaved }: { d: AssessmentSubmissions; onSaved: (message: string) => void }) {
  const id = d.assessment.assessmentId
  const queryClient = useQueryClient()
  const [file, setFile] = useState<File | null>(null)
  const check = useMutation({ mutationFn: (f: File) => checkScores(id, f) })
  const save = useMutation({
    mutationFn: (rows: SheetRow[]) => saveScores(id, rows),
    onSuccess: async ({ saved }) => {
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: tkeys.submissions(id) }),
        queryClient.invalidateQueries({ queryKey: ['t-assessments'] }),
        queryClient.invalidateQueries({ queryKey: ['t-students'] }),
      ])
      check.reset()
      setFile(null)
      onSaved(tn('scores.saved', saved))
    },
  })

  function choose(f: File) {
    save.reset()
    setFile(f)
    check.mutate(f)
  }

  const rows = check.data?.rows ?? []
  const count = (...outcomes: SheetRow['outcome'][]) => rows.filter((r) => outcomes.includes(r.outcome)).length
  const problems = count('PROBLEM')
  const toSave = rows.filter((r) => r.outcome === 'NEW' || r.outcome === 'CHANGED')
  const withoutWork = toSave.filter((r) => r.submissionId === null).length
  const untouched = count('SAME', 'NO_SCORE')
  const listed = rows.filter((r) => r.outcome !== 'SAME' && r.outcome !== 'NO_SCORE')
    .sort((a, b) => RANK[a.outcome] - RANK[b.outcome] || a.row - b.row)

  return (
    <details className="card score-upload">
      <summary>{t('scores.title')}</summary>
      <div className="stack">
        <p className="muted small">{t('scores.intro')}</p>
        <div className="row">
          <button type="button" className="link"
                  onClick={() => downloadText(`${d.courseCode}-${d.sectionCode}-${d.assessment.title}.csv`.replace(/[\\/:*?"<>|]/g, '-'), classSheet(d))}>
            {t('scores.download')}
          </button>
        </div>
        <label>{t('scores.file')}
          <input type="file" accept=".csv,text/csv" disabled={save.isPending}
                 onClick={(e) => { e.currentTarget.value = '' /* so the same file can be chosen again once corrected */ }}
                 onChange={(e) => { const f = e.target.files?.[0]; if (f) choose(f) }} />
        </label>
        {check.isPending && <p className="muted" role="status">{t('import.checking')}</p>}
        {check.isError && <p className="error" role="alert">{check.error.message}</p>}
        {check.data && file && (
          <section className="stack" aria-label={t('import.checkOf', { file: file.name })}>
            <h2>{t('import.checkOf', { file: file.name })}</h2>
            <p role="status">
              {t('scores.counts', { fresh: count('NEW'), changed: count('CHANGED') })}
              {untouched > 0 && <> {t('scores.untouched', { n: untouched })}</>}
            </p>
            {problems > 0 && <p className="error" role="alert">{t('scores.fix')}</p>}
            {withoutWork > 0 && <p className="notice">{t('scores.withoutWork', { n: withoutWork })}</p>}
            {listed.length > 0 && (
              <div className="table-wrap">
                <table aria-label={t('import.checkOf', { file: file.name })}>
                  <thead><tr><th>{t('import.row')}</th><th>{t('col.student')}</th><th>{t('col.score')}</th><th>{t('audit.f.feedback')}</th></tr></thead>
                  <tbody>
                    {listed.map((r) => (
                      <tr key={r.row}>
                        <td>{r.row}</td>
                        <td>{r.studentName ?? r.universityNumber ?? '–'}</td>
                        {r.outcome === 'PROBLEM' ? <td colSpan={2} className="error">{r.message}</td>
                          : r.outcome === 'NOT_IN_SECTION' ? <td colSpan={2} className="muted">{t('scores.notInSection')}</td>
                          : (
                            <>
                              <td className="nowrap">{r.outcome === 'CHANGED' && <span className="muted">{num(r.oldScore)} → </span>}<strong>{num(r.score)}</strong></td>
                              <td className="pre">{r.feedback}</td>
                            </>
                          )}
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
            {problems === 0 && toSave.length > 0 && (
              <div className="row">
                <ConfirmButton solid label={tn('scores.save', toSave.length)} busy={save.isPending} confirmLabel={t('common.save')}
                               question={count('CHANGED') > 0 ? t('scores.saveChangedQ', { n: count('CHANGED') }) : t('scores.saveQ')}
                               onConfirm={() => save.mutate(toSave)} />
              </div>
            )}
            {problems === 0 && toSave.length === 0 && <p className="muted">{t('scores.nothing')}</p>}
            {/* Someone graded in between: checking the file again shows their grades too. */}
            <FormError error={save.error} onReload={() => choose(file)} />
          </section>
        )}
      </div>
    </details>
  )
}
