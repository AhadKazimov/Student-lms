import type { MyAssessment } from '../api/types'
import { apiDay, date, dayIndex, dayName, isoDate, minutes, parseLocal, time } from './format'
import { t } from '../i18n'

export interface DueItem {
  courseSectionId: number
  courseCode: string
  assessment: MyAssessment
}

/** A class that meets every week, within its semester when that has dates. */
export interface WeeklyClass {
  dayOfWeek: string
  startTime: string
  semesterStart?: string | null
  semesterEnd?: string | null
}

/** Today's classes, earliest first. Next term's are not on yet, and last term's are over. */
export function classesOn<T extends WeeklyClass>(entries: T[], now: Date): T[] {
  const today = apiDay(now)
  const iso = isoDate(now)
  return entries
    .filter((e) => e.dayOfWeek.toUpperCase() === today
      && (!e.semesterStart || e.semesterStart <= iso) && (!e.semesterEnd || e.semesterEnd >= iso))
    .sort((a, b) => minutes(a.startTime) - minutes(b.startTime))
}

/** The first class after today and its date; null when no semester has any left. */
export function nextClass<T extends WeeklyClass>(entries: T[], now: Date): { entry: T; date: string } | null {
  const tomorrow = new Date(now.getFullYear(), now.getMonth(), now.getDate() + 1)
  return entries
    .filter((e) => dayIndex(e.dayOfWeek) < 7)
    .map((entry) => {
      const start = entry.semesterStart ? parseLocal(entry.semesterStart) : tomorrow
      const d = start > tomorrow ? start : new Date(tomorrow)
      while (apiDay(d) !== entry.dayOfWeek.toUpperCase()) d.setDate(d.getDate() + 1)
      return { entry, date: isoDate(d) }
    })
    .filter(({ entry, date }) => !entry.semesterEnd || date <= entry.semesterEnd)
    .sort((a, b) => a.date.localeCompare(b.date) || minutes(a.entry.startTime) - minutes(b.entry.startTime))[0] ?? null
}

/** "No classes today. Next: Monday Sep 14, 2026 09:00, CS101 Section A", or only the first part. */
export function noClassesText(entries: (WeeklyClass & { courseCode: string; sectionCode: string })[], now: Date): string {
  const next = nextClass(entries, now)
  if (!next) return t('dash.noClassesToday')
  return `${t('dash.noClassesToday')} ${t('dash.nextClass', {
    day: dayName(next.entry.dayOfWeek), date: date(next.date), time: time(next.entry.startTime),
    name: `${next.entry.courseCode} ${t('common.sectionCode', { code: next.entry.sectionCode })}`,
  })}`
}

/** Whole days from today to a date: 0 is today, 1 tomorrow, whatever the hour. */
export function daysUntil(value: string, now: Date): number {
  const day = (d: Date) => Date.UTC(d.getFullYear(), d.getMonth(), d.getDate())
  return Math.round((day(parseLocal(value)) - day(now)) / 86_400_000)
}

/** Work not yet submitted whose due date has not passed, soonest first. */
export function upcomingDue(items: DueItem[], now: Date, limit = 5): DueItem[] {
  return items
    .filter((i) => !i.assessment.submission && i.assessment.dueDate && parseLocal(i.assessment.dueDate) >= now)
    .sort((a, b) => parseLocal(a.assessment.dueDate!).getTime() - parseLocal(b.assessment.dueDate!).getTime())
    .slice(0, limit)
}

/** Unsubmitted work whose due date has passed: late submission is still possible. */
export function overdue(items: DueItem[], now: Date): DueItem[] {
  return items.filter((i) => !i.assessment.submission && i.assessment.dueDate && parseLocal(i.assessment.dueDate) < now)
}

const when = (i: DueItem) => i.assessment.submission!.submittedAt ?? i.assessment.dueDate ?? ''

/** Graded work, most recently submitted first (by due date when nothing was handed in, as for an exam on paper). */
export function latestGraded(items: DueItem[], limit = 5): DueItem[] {
  return items
    .filter((i) => i.assessment.submission?.status === 'GRADED')
    .sort((a, b) => when(b).localeCompare(when(a)))
    .slice(0, limit)
}
