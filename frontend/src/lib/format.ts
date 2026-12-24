// Display helpers. Server dates have no time zone: they are shown as given. Names, dates and numbers follow the
// chosen language (see i18n).

import { hasText, locale, tAny } from '../i18n'

const DAYS = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY']

/** 0 for Monday … 6 for Sunday; unknown days sort last. */
export function dayIndex(day: string): number {
  const i = DAYS.indexOf(day.toUpperCase())
  return i === -1 ? 7 : i
}

/** The weekday name the API uses for a date, e.g. "MONDAY". */
export function apiDay(date: Date): string {
  return DAYS[(date.getDay() + 6) % 7]
}

/** "MONDAY" -> "Monday" (in the chosen language) */
export function dayName(day: string): string {
  const key = `day.${day.toUpperCase()}`
  return hasText(key) ? tAny(key) : day.charAt(0) + day.slice(1).toLowerCase()
}

/** "09:00:00" -> "09:00" */
export function time(value: string | null | undefined): string {
  return value ? value.slice(0, 5) : ''
}

/** A local Date from "2026-09-07" or "2026-10-15T23:59:00" without time-zone shifts. */
export function parseLocal(value: string): Date {
  const [d, t = '00:00:00'] = value.split('T')
  const [y, m, day] = d.split('-').map(Number)
  const [h, min, s] = t.split(':').map(Number)
  return new Date(y, m - 1, day, h || 0, min || 0, Math.floor(s || 0))
}

const AZ_MONTHS = ['yan', 'fev', 'mar', 'apr', 'may', 'iyn', 'iyl', 'avq', 'sen', 'okt', 'noy', 'dek']

/** "Dec 24, 2026". Written here for Azerbaijani, as Chrome does not know its months and would show "2026 M12 24". */
export function shortDate(d: Date): string {
  return locale().startsWith('az')
    ? `${d.getDate()} ${AZ_MONTHS[d.getMonth()]} ${d.getFullYear()}`
    : d.toLocaleDateString(locale(), { day: 'numeric', month: 'short', year: 'numeric' })
}

/** "11:59 PM" or "23:59", as the language writes it. */
export function clockTime(d: Date): string {
  return d.toLocaleTimeString(locale(), { hour: '2-digit', minute: '2-digit' })
}

export function date(value: string | null | undefined): string {
  return value ? shortDate(parseLocal(value)) : ''
}

export function dateTime(value: string | null | undefined): string {
  if (!value) return ''
  const d = parseLocal(value)
  if (locale().startsWith('az')) return `${shortDate(d)}, ${clockTime(d)}`
  return d.toLocaleString(locale(), {
    day: 'numeric', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit',
  })
}

/** Numbers like 87.00 -> "87", 26.10 -> "26.1". */
export function num(value: number | null | undefined): string {
  if (value === null || value === undefined) return '–'
  return String(Number(value.toFixed(2)))
}

/**
 * A value the server sends, for people: "MIDTERM" -> "Midterm" in the chosen language. Values without a text get
 * "IN_PERSON" -> "In person".
 */
export function label(value: string | null | undefined): string {
  if (!value) return ''
  if (hasText(`enum.${value}`)) return tAny(`enum.${value}`)
  const s = value.replace(/_/g, ' ').toLowerCase()
  return s.charAt(0).toUpperCase() + s.slice(1)
}

/** Minutes since midnight for "09:30:00". */
export function minutes(t: string): number {
  const [h, m] = t.split(':').map(Number)
  return h * 60 + m
}

/** True when two classes on the same day overlap in time (touching end-to-start is fine). */
export function overlaps(a: { dayOfWeek: string; startTime: string; endTime: string },
                         b: { dayOfWeek: string; startTime: string; endTime: string }): boolean {
  return a.dayOfWeek.toUpperCase() === b.dayOfWeek.toUpperCase()
    && minutes(a.startTime) < minutes(b.endTime)
    && minutes(b.startTime) < minutes(a.endTime)
}

/** The student's classes that overlap a section's class times (ignoring that section's own classes). */
export function clashesWith<T extends { courseSectionId: number; dayOfWeek: string; startTime: string; endTime: string }>(
  section: { courseSectionId: number; classes: { dayOfWeek: string; startTime: string; endTime: string }[] },
  schedule: T[],
): T[] {
  return schedule.filter((mine) => mine.courseSectionId !== section.courseSectionId
    && section.classes.some((c) => overlaps(c, mine)))
}

/**
 * How the student is doing on the work graded so far: points earned out of the weight graded,
 * as a percentage. Null when nothing is graded yet, or when everything is (the course grade says it all).
 */
export function gradedSoFar(lines: { score: number | null; weight: number | null; contribution: number | null }[]):
  { earned: number; weight: number; percent: number } | null {
  const graded = lines.filter((l) => l.score !== null && l.weight)
  const total = lines.reduce((sum, l) => sum + (l.weight ?? 0), 0)
  const weight = graded.reduce((sum, l) => sum + (l.weight ?? 0), 0)
  if (weight === 0 || weight >= total) return null
  const earned = graded.reduce((sum, l) => sum + (l.contribution ?? 0), 0)
  return { earned, weight, percent: (earned / weight) * 100 }
}

/** ISO date "2026-09-07" of a local Date. */
export function isoDate(d: Date): string {
  const p = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`
}

/**
 * The dates a weekly class meets: every given weekday from the semester start to the earlier of its end
 * and `until`, newest first. Without semester dates there are none.
 */
export function meetingDates(dayOfWeek: string, start: string | null, end: string | null, until: Date): string[] {
  if (!start || !end) return []
  const last = parseLocal(end) < until ? parseLocal(end) : until
  const d = parseLocal(start)
  while (apiDay(d) !== dayOfWeek.toUpperCase()) d.setDate(d.getDate() + 1)
  const dates: string[] = []
  for (; d <= last; d.setDate(d.getDate() + 7)) dates.push(isoDate(d))
  return dates.reverse()
}
