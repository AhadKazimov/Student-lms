import { useState, type FormEvent, type ReactNode } from 'react'
import { isStudentClash } from '../api/client'
import { FormError } from './FormError'
import { t } from '../i18n'

export interface Field {
  name: string
  label: string
  type?: 'text' | 'number' | 'select' | 'date' | 'time' | 'password' | 'email' | 'textarea' | 'custom'
  options?: { value: string; label: string }[]
  required?: boolean
  /** Takes the whole row. */
  wide?: boolean
  placeholder?: string
  /** A short explanation under the field. */
  hint?: string
  maxLength?: number
  min?: number
  max?: number
  /** For type 'custom': draws the field itself (with its own label), e.g. a search picker. */
  render?: (value: string, set: (v: string) => void) => ReactNode
}

export type Values = Record<string, string>

/**
 * A form built from a field list. Values are strings; required fields must be filled before it can be sent.
 * `check` may return a message that explains why the values cannot be sent yet.
 * After a warning about students' classes, `onSubmit` gets `anyway` when the user saves the same values regardless.
 * When someone else saved the record first (a stale version), `onReload` takes their version: what was typed stays.
 */
export function SimpleForm({ title, fields, initial = {}, submitLabel, busy, error, check, onSubmit, onCancel, onReload }: {
  title: string
  fields: Field[]
  initial?: Values
  submitLabel: string
  busy: boolean
  error: string | Error | null
  check?: (v: Values) => string | null
  onSubmit: (v: Values, anyway?: boolean) => void
  onCancel?: () => void
  onReload?: () => void
}) {
  const [values, setValues] = useState<Values>(() =>
    Object.fromEntries(fields.map((f) => [f.name, initial[f.name] ?? ''])))
  // What was sent last: a warning is about those values, not about what was typed since.
  const [sent, setSent] = useState<Values | null>(null)
  const missing = fields.some((f) => f.required && values[f.name].trim() === '')
  const problem = check?.(values) ?? null

  function submit(e: FormEvent) {
    e.preventDefault()
    setSent(values)
    onSubmit(values)
  }

  return (
    <form className="card form-grid" onSubmit={submit} aria-label={title}>
      <h2 className="sub span-2">{title}</h2>
      {fields.map((f) => {
        const set = (v: string) => setValues((prev) => ({ ...prev, [f.name]: v }))
        const common = { value: values[f.name], required: f.required }
        if (f.type === 'custom') {
          return <div key={f.name} className={f.wide ? 'span-2' : undefined}>{f.render?.(values[f.name], set)}</div>
        }
        return (
          <label key={f.name} className={f.wide || f.type === 'textarea' ? 'span-2' : undefined}>
            {f.label}{!f.required && f.type !== 'select' && <span className="muted small"> {t('form.optional')}</span>}
            {f.type === 'select' ? (
              <select {...common} onChange={(e) => set(e.target.value)}>
                <option value="">{f.required ? t('form.choose') : '—'}</option>
                {f.options?.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
              </select>
            ) : f.type === 'textarea' ? (
              <textarea {...common} rows={2} maxLength={f.maxLength} onChange={(e) => set(e.target.value)} />
            ) : (
              <input {...common} type={f.type ?? 'text'} placeholder={f.placeholder} maxLength={f.maxLength}
                     min={f.min} max={f.max} step={f.type === 'number' ? 'any' : undefined}
                     autoComplete={f.type === 'password' ? 'new-password' : 'off'}
                     onChange={(e) => set(e.target.value)} />
            )}
            {f.hint && <span className="muted small">{f.hint}</span>}
          </label>
        )
      })}
      {problem && <p className="error span-2" role="alert">{problem}</p>}
      <FormError error={isStudentClash(error) && sent !== values ? null : error} onReload={onReload}
                 onAnyway={busy ? undefined : () => onSubmit(values, true)} className="span-2" />
      <div className="row span-2">
        <button type="submit" disabled={busy || missing || problem !== null}>{busy ? t('form.saving') : submitLabel}</button>
        {onCancel && <button type="button" className="link" onClick={onCancel}>{t('common.cancel')}</button>}
      </div>
    </form>
  )
}
