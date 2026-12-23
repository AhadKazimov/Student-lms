import { Link } from 'react-router'
import { useUnread } from '../api/queries'
import { tn } from '../i18n'

/** On the dashboard: how many messages wait to be read, linking to them. Nothing when there are none. */
export function UnreadNotice() {
  const n = useUnread().data?.count ?? 0
  if (n === 0) return null
  return <p className="notice"><Link to="/messages">{tn('dash.unread', n)}</Link></p>
}
