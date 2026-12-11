import { useEffect, useState } from 'react'

/** The current time, refreshed every minute, so "due soon" and "today" stay right on an open page. */
export function useNow(): Date {
  const [now, setNow] = useState(() => new Date())
  useEffect(() => {
    const t = setInterval(() => setNow(new Date()), 60_000)
    return () => clearInterval(t)
  }, [])
  return now
}
