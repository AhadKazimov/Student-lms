import type { LucideIcon } from 'lucide-react'
import { Link } from 'react-router'

/** One number on a dashboard, with its icon. With `to`, the whole tile opens the page behind the number. */
export function StatTile({ icon: Icon, label, value, note, to }: {
  icon: LucideIcon
  label: string
  value: string | number
  note?: string
  to?: string
}) {
  const inside = (
    <>
      <span className="stat-icon" aria-hidden="true"><Icon size={20} /></span>
      <span className="stat-text">
        <span className="muted">{label}</span>{' '}
        <span className="big">{value}</span>
        {note && <> <span className="muted small">{note}</span></>}
      </span>
    </>
  )
  return to ? <Link to={to} className="card stat">{inside}</Link> : <div className="card stat">{inside}</div>
}
