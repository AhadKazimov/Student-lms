import { useState, type FormEvent } from 'react'
import type { AssessmentInput, AssessmentSummary } from '../../api/teacherTypes'
import { FormError } from '../../components/FormError'
import { label, num } from '../../lib/format'
import { t } from '../../i18n'

const ASSESSMENT_TYPES = ['HOMEWORK', 'QUIZ', 'MIDTERM', 'FINAL', 'PROJECT', 'PRESENTATION']

/** Create or edit an assessment. maxWeight is the most this assessment may weigh (100 minus the others). */
export function AssessmentForm({ initial, maxWeight, busy, error, onSubmit, onCancel, onReload }: {
  initial?: AssessmentSummary
  maxWeight: number
  busy: boolean
  error: string | Error | null
  onReload?: () => void
  onSubmit: (a: AssessmentInput) => void
  onCancel: () => void
}) {
  const [title, setTitle] = useState(initial?.title ?? '')
  const [description, setDescription] = useState(initial?.description ?? '')
  const [type, setType] = useState(initial?.type ?? 'HOMEWORK')
  const [maxPoints, setMaxPoints] = useState(initial ? String(initial.maxPoints) : '100')
  const [weight, setWeight] = useState(initial ? String(initial.weight) : '')
  const [dueDate, setDueDate] = useState(initial?.dueDate?.slice(0, 16) ?? '')

  const points = Number(maxPoints)
  const w = Number(weight)
  const problem = !title.trim() ? null
    : !(points > 0) ? t('af.pointsPositive')
    : weight !== '' && !(w > 0) ? t('af.weightPositive')
    : w > maxWeight ? t('af.weightLeftOnly', { w: num(maxWeight) })
    : null

  function submit(e: FormEvent) {
    e.preventDefault()
    onSubmit({ title, description, type, maxPoints: points, weight: w, dueDate })
  }

  return (
    <form className="card form-grid" onSubmit={submit} aria-label={initial ? t('af.edit') : t('tasks.new')}>
      <label className="span-2">{t('field.title')}<input value={title} maxLength={150} onChange={(e) => setTitle(e.target.value)} /></label>
      <label>
        {t('field.type')}
        <select value={type} onChange={(e) => setType(e.target.value)}>
          {ASSESSMENT_TYPES.map((x) => <option key={x} value={x}>{label(x)}</option>)}
        </select>
      </label>
      <label>{t('af.due')}<input type="datetime-local" value={dueDate} onChange={(e) => setDueDate(e.target.value)} /></label>
      <label>{t('af.maxPoints')}<input type="number" min="0" step="any" value={maxPoints} onChange={(e) => setMaxPoints(e.target.value)} /></label>
      <label>
        {t('af.weight')} <span className="muted small">{t('af.upTo', { w: num(maxWeight) })}</span>
        <input type="number" min="0" step="any" value={weight} onChange={(e) => setWeight(e.target.value)} />
      </label>
      <label className="span-2">{t('field.descriptionOpt')}
        <textarea rows={2} maxLength={10_000} value={description} onChange={(e) => setDescription(e.target.value)} />
      </label>
      {problem && <p className="error span-2" role="alert">{problem}</p>}
      <FormError error={error} onReload={onReload} className="span-2" />
      <div className="row span-2">
        <button type="submit" disabled={busy || !title.trim() || weight === '' || problem !== null}>
          {busy ? t('form.saving') : initial ? t('common.saveChanges') : t('af.create')}
        </button>
        <button type="button" className="link" onClick={onCancel}>{t('common.cancel')}</button>
      </div>
    </form>
  )
}
