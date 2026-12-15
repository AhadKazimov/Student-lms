/**
 * The screens' texts in English, Azerbaijani and Russian. Each language is one file (en.json, az.json, ru.json)
 * with the same keys; en.json is the reference. The chosen language is kept in this browser and sent to the server
 * (Accept-Language), so its messages come back in the same language.
 *
 * Texts use {name} placeholders. Counted texts have one key per plural form (key_one, key_few, key_many, key_other),
 * picked by tn() with the language's own plural rules.
 */
import { useSyncExternalStore } from 'react'
import az from './az.json'
import en from './en.json'
import ru from './ru.json'

export type Lang = 'en' | 'az' | 'ru'
export type Key = keyof typeof en

export const LANGUAGES: { code: Lang; name: string; short: string }[] = [
  { code: 'en', name: 'English', short: 'EN' },
  { code: 'az', name: 'Azərbaycanca', short: 'AZ' },
  { code: 'ru', name: 'Русский', short: 'RU' },
]

const DICTIONARIES: Record<Lang, Record<string, string>> = { en, az, ru }
/** For dates and numbers. English keeps the US style the app always had. */
const LOCALES: Record<Lang, string> = { en: 'en-US', az: 'az-Latn-AZ', ru: 'ru-RU' }
const KEY = 'lms.lang'

export function isLanguage(value: unknown): value is Lang {
  return value === 'en' || value === 'az' || value === 'ru'
}

/** Whether someone picked a language in this browser (rather than it coming from the browser's own setting). */
export function hasChosenLanguage(): boolean {
  try {
    return isLanguage(localStorage.getItem(KEY))
  } catch {
    return false
  }
}

/** The pick kept in this browser; else the browser's own language when it is one of ours; else English. */
function initial(): Lang {
  try {
    const stored = localStorage.getItem(KEY)
    if (isLanguage(stored)) return stored
  } catch {
    // storage refused
  }
  const browser = typeof navigator === 'undefined' ? '' : (navigator.language ?? '').slice(0, 2).toLowerCase()
  return isLanguage(browser) ? browser : 'en'
}

let current: Lang = initial()
const listeners = new Set<() => void>()

export function language(): Lang {
  return current
}

export function locale(): string {
  return LOCALES[current]
}

export function setLanguage(lang: Lang) {
  if (lang === current) return
  current = lang
  try {
    localStorage.setItem(KEY, lang)
  } catch {
    // storage refused: the language still changes for this visit
  }
  applyLanguage()
  listeners.forEach((l) => l())
}

/** Sets <html lang>, for screen readers and spelling. */
export function applyLanguage() {
  if (typeof document !== 'undefined') document.documentElement.lang = current
}

/** The current language; the component re-renders when it changes. */
export function useLanguage(): Lang {
  return useSyncExternalStore(
    (listener) => { listeners.add(listener); return () => listeners.delete(listener) },
    () => current,
    () => current,
  )
}

function fill(text: string, params?: Record<string, string | number>): string {
  if (!params) return text
  return text.replace(/\{(\w+)\}/g, (all, name: string) => (name in params ? String(params[name]) : all))
}

function lookup(key: string): string | undefined {
  return DICTIONARIES[current][key] ?? DICTIONARIES.en[key]
}

/** The text for this key in the current language (English if missing there). */
export function t(key: Key, params?: Record<string, string | number>): string {
  return fill(lookup(key) ?? key, params)
}

/** Whether a text exists for this key, e.g. for values the server sends ("enum.ACTIVE"). */
export function hasText(key: string): boolean {
  return lookup(key) !== undefined
}

/** A text by a key built at run time (checked with hasText first, or falling back to the key). */
export function tAny(key: string, params?: Record<string, string | number>): string {
  return fill(lookup(key) ?? key, params)
}

/** A counted text: picks key_one, key_few, key_many or key_other for n, and fills {n} with the number. */
export function tn(key: string, n: number, params?: Record<string, string | number>): string {
  const form = new Intl.PluralRules(LOCALES[current]).select(n)
  const text = lookup(`${key}_${form}`) ?? lookup(`${key}_other`) ?? key
  return fill(text, { n: n.toLocaleString(LOCALES[current]), ...params })
}
