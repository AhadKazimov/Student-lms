import type { MyAssessment, TimetableEntry } from '../api/types'
import { apiDay, minutes, parseLocal } from './format'

export interface DueItem {
  courseSectionId: number
  courseCode: string
  assessment: MyAssessment
}

/** Today's classes, earliest first. */
export function classesOn(entries: TimetableEntry[], now: Date): TimetableEntry[] {
  const today = apiDay(now)
  return entries
    .filter((e) => e.dayOfWeek.toUpperCase() === today)
    .sort((a, b) => minutes(a.startTime) - minutes(b.startTime))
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

/** Graded work, most recently submitted first. */
export function latestGraded(items: DueItem[], limit = 5): DueItem[] {
  return items
    .filter((i) => i.assessment.submission?.status === 'GRADED')
    .sort((a, b) => (b.assessment.submission!.submittedAt ?? '').localeCompare(a.assessment.submission!.submittedAt ?? ''))
    .slice(0, limit)
}
