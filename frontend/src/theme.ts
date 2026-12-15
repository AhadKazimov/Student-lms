/**
 * Light or dark colors. Until someone picks one with the theme button, the page follows the system setting;
 * a pick is kept in this browser (localStorage) and set as data-theme on <html>, which index.css reads.
 */
export type Theme = 'light' | 'dark'

const KEY = 'lms.theme'

export function storedTheme(): Theme | null {
  try {
    const value = localStorage.getItem(KEY)
    return value === 'light' || value === 'dark' ? value : null
  } catch {
    return null
  }
}

/** The theme the page shows now: the one picked, else the system's. */
export function currentTheme(): Theme {
  const picked = storedTheme()
  if (picked) return picked
  return typeof window.matchMedia === 'function' && window.matchMedia('(prefers-color-scheme: dark)').matches
    ? 'dark'
    : 'light'
}

export function applyTheme(theme: Theme | null) {
  if (theme) document.documentElement.dataset.theme = theme
  else delete document.documentElement.dataset.theme
}

export function setTheme(theme: Theme) {
  try {
    localStorage.setItem(KEY, theme)
  } catch {
    // Private browsing may refuse storage; the theme still changes for this visit.
  }
  applyTheme(theme)
}
