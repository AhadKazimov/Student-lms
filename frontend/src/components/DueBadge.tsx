import { daysUntil } from '../lib/dashboard'
import { t, tn } from '../i18n'

/** "Today", "Tomorrow" or "In 5 days": the nearer, the stronger the color. */
export function DueBadge({ due, now }: { due: string; now: Date }) {
  const days = daysUntil(due, now)
  const look = days <= 1 ? 'chip bad' : days <= 3 ? 'chip warn' : 'chip'
  return <span className={look}>{days <= 0 ? t('due.today') : days === 1 ? t('due.tomorrow') : tn('due.in', days)}</span>
}
