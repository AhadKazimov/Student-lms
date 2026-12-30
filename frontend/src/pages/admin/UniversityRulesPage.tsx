import { useState, type FormEvent } from 'react'
import { admin, useUniversityRules, useWrite, type UniversityRules } from '../../api/adminApi'
import { FormError } from '../../components/FormError'
import { QueryState } from '../../components/QueryState'
import { t } from '../../i18n'
import { dateTime } from '../../lib/format'

/** The office writes the university's rules here; students read them and ask the assistant about them. */
export function UniversityRulesPage() {
  const rules = useUniversityRules()
  return (
    <section>
      <h1>{t('menu.rules')}</h1>
      <p className="muted small">{t('rules.about')}</p>
      <QueryState query={rules}>{(r) => <RulesForm rules={r} />}</QueryState>
    </section>
  )
}

function RulesForm({ rules }: { rules: UniversityRules }) {
  // The version stays the one the typing started from, so someone else's change is noticed.
  const [edit, setEdit] = useState<{ text: string; version: number } | null>(null)
  const text = edit?.text ?? rules.text
  const save = useWrite((v: { text: string; version: number }) => ({ method: 'PUT', path: admin('/university-rules'), body: v }))
  return (
    <form className="card stack" onSubmit={(e: FormEvent) => {
      e.preventDefault()
      if (edit && !save.isPending) save.mutate(edit, { onSuccess: () => setEdit(null) })
    }}>
      <label>
        {t('rules.text')}
        <textarea rows={22} maxLength={20000} value={text}
                  onChange={(e) => { if (save.isSuccess) save.reset(); setEdit({ text: e.target.value, version: edit?.version ?? rules.version }) }} />
      </label>
      {rules.updatedAt && <p className="muted small">{t('assist.updated', { date: dateTime(rules.updatedAt) })}</p>}
      <FormError error={save.error} onReload={() => { if (edit) setEdit({ ...edit, version: rules.version }) }} />
      {save.isSuccess && !edit && <p className="notice" role="status">{t('common.saved')}</p>}
      <div className="row">
        <button type="submit" disabled={!edit || save.isPending}>{t('common.save')}</button>
        {edit && <button type="button" className="secondary" onClick={() => { save.reset(); setEdit(null) }}>{t('common.cancel')}</button>}
      </div>
    </form>
  )
}
