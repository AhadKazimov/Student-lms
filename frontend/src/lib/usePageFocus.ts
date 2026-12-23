import { useEffect, useRef, type RefObject } from 'react'
import { useLocation } from 'react-router'

/**
 * Moves the focus to the heading of a screen when it opens, so a screen reader says where the user is now and Tab goes
 * on from there. The heading may appear only once its data has loaded; until then the page itself has the focus, and a
 * user who has moved on in the meantime is left alone. Opening another conversation is not another screen.
 */
export function usePageFocus(page: RefObject<HTMLElement | null>) {
  const { pathname } = useLocation()
  const screen = pathname.startsWith('/messages/') ? '/messages' : pathname
  const shown = useRef(screen)
  useEffect(() => {
    const main = page.current
    if (!main || shown.current === screen) return
    shown.current = screen
    main.focus({ preventScroll: true })
    const toHeading = () => {
      if (document.activeElement !== main) return true
      const heading = main.querySelector('h1')
      if (!heading) return false
      heading.tabIndex = -1
      heading.focus({ preventScroll: true })
      return true
    }
    if (toHeading()) return
    const observer = new MutationObserver(() => { if (toHeading()) observer.disconnect() })
    observer.observe(main, { childList: true, subtree: true })
    return () => observer.disconnect()
  }, [page, screen])
}
