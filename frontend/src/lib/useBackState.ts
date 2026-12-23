import { useLocation } from 'react-router'

/** For links from a list to one of its items: pass as the link's state, so the item's BackLink returns to the same list. */
export function useBackState(): { back: string } {
  const { pathname, search } = useLocation()
  return { back: pathname + search }
}
