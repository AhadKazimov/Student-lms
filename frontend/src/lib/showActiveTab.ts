/** Ref for the chosen tab: on a narrow screen the row of tabs scrolls sideways, so bring the chosen one into view. */
export function showActiveTab(el: HTMLElement | null) {
  const row = el?.parentElement
  if (!el || !row) return
  // Only the row moves, never the page.
  row.scrollLeft = el.offsetLeft - row.offsetLeft - (row.clientWidth - el.offsetWidth) / 2
}
