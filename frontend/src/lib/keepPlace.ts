/**
 * Call just before `el` leaves the page. If the keyboard was on it, the focus goes to the nearest part of the page that
 * is still there (its card, table row or screen) instead of being lost, which would send Tab back to the very start.
 */
export function keepPlace(el: HTMLElement | null) {
  if (!el?.contains(document.activeElement)) return
  const around: HTMLElement[] = []
  for (let p = el.parentElement; p; p = p.parentElement) {
    if (p.matches('article, li, tr, section, main')) around.push(p)
  }
  queueMicrotask(() => {
    if (document.activeElement && document.activeElement !== document.body) return
    const next = around.find((p) => p.isConnected)
    if (!next) return
    if (!next.hasAttribute('tabindex')) next.tabIndex = -1
    next.focus({ preventScroll: true })
  })
}
