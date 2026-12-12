import { useState, type FormEvent } from 'react'
import type { AssessmentInput, AssessmentSummary } from '../../api/teacherTypes'
import { FormError } from '../../components/FormError'
import { num } from '../../lib/format'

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
    : !(points > 0) ? 'Max points must be above 0.'
    : weight !== '' && !(w > 0) ? 'Weight must be above 0.'
    : w > maxWeight ? `Only ${num(maxWeight)}% of the weight is left.`
    : null

  function submit(e: FormEvent) {
    e.preventDefault()
    onSubmit({ title, description, type, maxPoints: points, weight: w, dueDate })
  }

  return (
    <form className="card form-grid" onSubmit={submit} aria-label={initial ? 'Edit assessment' : 'New assessment'}>
      <label className="span-2">Title<input value={title} maxLength={150} onChange={(e) => setTitle(e.target.value)} /></label>
      <label>
        Type
        <select value={type} onChange={(e) => setType(e.target.value)}>
          {ASSESSMENT_TYPES.map((t) => <option key={t} value={t}>{t.charAt(0) + t.slice(1).toLowerCase()}</option>)}
        </select>
      </label>
      <label>Due (optional)<input type="datetime-local" value={dueDate} onChange={(e) => setDueDate(e.target.value)} /></label>
      <label>Max points<input type="number" min="0" step="any" value={maxPoints} onChange={(e) => setMaxPoints(e.target.value)} /></label>
      <label>
        Weight (%) <span className="muted small">up to {num(maxWeight)}</span>
        <input type="number" min="0" step="any" value={weight} onChange={(e) => setWeight(e.target.value)} />
      </label>
      <label className="span-2">Description (optional)
        <textarea rows={2} value={description} onChange={(e) => setDescription(e.target.value)} />
      </label>
      {problem && <p className="error span-2">{problem}</p>}
      <FormError error={error} onReload={onReload} className="span-2" />
      <div className="row span-2">
        <button type="submit" disabled={busy || !title.trim() || weight === '' || problem !== null}>
          {busy ? 'Saving…' : initial ? 'Save changes' : 'Create assessment'}
        </button>
        <button type="button" className="link" onClick={onCancel}>Cancel</button>
      </div>
    </form>
  )
}
