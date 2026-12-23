import type { ReactNode } from 'react'
import { Link, useLocation } from 'react-router'

/** "← Users": back to the list with the search and filters it had, or to `to` when opened from elsewhere. */
export function BackLink({ to, children }: { to: string; children: ReactNode }) {
  const state = useLocation().state as { back?: unknown } | null
  const list = to.split('?')[0]
  const back = typeof state?.back === 'string' && state.back.split('?')[0] === list ? state.back : to
  return <p><Link to={back}>← {children}</Link></p>
}
