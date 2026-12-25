import { hasText, tAny } from '../i18n'
import { date, dateTime, dayName, label } from './format'

/** Values that are codes, shown in words: "GRADED" -> "Graded". Other text is shown as it was written. */
const CODES = new Set(['status', 'role', 'type', 'examType', 'kind', 'season'])
/** Database numbers (assessmentId, gradesSubmittedBy): of no use to a reader, and the entry names the thing itself. */
const INTERNAL = /(Id|By)$/

export interface AuditLine { key: string; name: string; text: string; fact: boolean }

/** What an audit entry changed, in words: each value that differs, before and after, then any other facts. */
export function auditChanges(details: Record<string, unknown> | null): AuditLine[] {
  if (!details) return []
  const { before, after, ...facts } = details as { before?: Record<string, unknown>; after?: Record<string, unknown> }
  const keys = [...new Set([...Object.keys(before ?? {}), ...Object.keys(after ?? {})])]
  const changes = keys
    .filter((k) => !INTERNAL.test(k))
    .map((k) => ({ key: k, was: show(k, before?.[k]), is: show(k, after?.[k]) }))
    .filter((c) => !before || !after || c.was !== c.is)
    .map((c) => ({ key: c.key, name: name(c.key), text: before && after ? `${c.was} → ${c.is}` : before ? c.was : c.is, fact: false }))
  const others = Object.entries(facts)
    .filter(([k]) => !INTERNAL.test(k))
    .map(([k, v]) => ({ key: `+${k}`, name: name(k), text: show(k, v), fact: true }))
  return [...changes, ...others]
}

/** "maxPoints" -> "Max points", in the chosen language where there is a text for it. */
function name(key: string): string {
  return hasText(`audit.f.${key}`) ? tAny(`audit.f.${key}`) : label(key.replace(/([a-z])([A-Z])/g, '$1_$2'))
}

function show(key: string, v: unknown): string {
  // Java wrote a missing date as the word "null".
  if (v === null || v === undefined || v === '' || v === 'null') return '–'
  if (typeof v === 'object') return JSON.stringify(v)
  const s = String(v)
  if (key === 'dayOfWeek') return dayName(s)
  if (CODES.has(key)) return label(s)
  if (/^\d{4}-\d\d-\d\dT\d\d:\d\d/.test(s)) return dateTime(s)
  if (/^\d{4}-\d\d-\d\d$/.test(s)) return date(s)
  return s
}
