import { useEffect, type RefObject } from 'react'
import { useLocation } from 'react-router'
import { t } from '../i18n'

const APP = 'Student LMS'

/**
 * Names the browser tab after the screen, so several open tabs can be told apart: its heading, or "Dashboard" for the
 * home page (whose heading is a greeting). Watches the page, as many headings appear only once their data has loaded.
 */
export function usePageTitle(page: RefObject<HTMLElement | null>) {
  const { pathname } = useLocation()
  useEffect(() => {
    const main = page.current
    if (!main) return
    const update = () => {
      const name = pathname === '/' ? t('menu.dashboard') : main.querySelector('h1')?.textContent?.trim()
      const title = name ? `${name} · ${APP}` : APP
      if (document.title !== title) document.title = title
    }
    update()
    const observer = new MutationObserver(update)
    observer.observe(main, { childList: true, subtree: true, characterData: true })
    return () => {
      observer.disconnect()
      document.title = APP
    }
  }, [page, pathname])
}
