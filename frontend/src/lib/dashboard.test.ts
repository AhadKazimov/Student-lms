import { describe, expect, it } from 'vitest'
import type { MyAssessment, MySubmission, TimetableEntry } from '../api/types'
import { classesOn, latestGraded, nextClass, noClassesText, overdue, upcomingDue, type DueItem } from './dashboard'

const entry = (id: number, day: string, start: string): TimetableEntry => ({
  scheduleId: id, dayOfWeek: day, startTime: start, endTime: '23:00:00', courseSectionId: 1, courseCode: 'CS101',
  courseName: 'Intro', sectionCode: 'A', semester: 'Fall', building: 'Main', roomNumber: '101', teachers: [],
})

const sub = (status: string, submittedAt: string): MySubmission => ({
  submissionId: 1, status, submittedAt, late: false, score: 8, feedback: null, fileUrl: null, textAnswer: 'x', files: [], version: 0, canChange: false,
})

const item = (id: number, dueDate: string | null, submission: MySubmission | null = null): DueItem => ({
  courseSectionId: 1, courseCode: 'CS101',
  assessment: { assessmentId: id, title: `A${id}`, description: null, type: 'HOMEWORK', maxPoints: 10, weight: 10, dueDate, submission } as MyAssessment,
})

// Wednesday 7 October 2026, 12:00
const now = new Date(2026, 9, 7, 12, 0)

describe('dashboard', () => {
  it("picks today's classes in time order", () => {
    const list = [entry(1, 'WEDNESDAY', '14:00:00'), entry(2, 'MONDAY', '09:00:00'), entry(3, 'WEDNESDAY', '08:30:00')]
    expect(classesOn(list, now).map((e) => e.scheduleId)).toEqual([3, 1])
  })

  it('leaves out classes of a semester that has not started or is over', () => {
    const fall = { ...entry(1, 'WEDNESDAY', '14:00:00'), semesterStart: '2026-09-01', semesterEnd: '2027-01-15' }
    const spring = { ...entry(2, 'WEDNESDAY', '09:00:00'), semesterStart: '2027-02-01', semesterEnd: '2027-06-01' }
    const last = { ...entry(3, 'WEDNESDAY', '10:00:00'), semesterStart: '2026-02-01', semesterEnd: '2026-06-01' }
    expect(classesOn([fall, spring, last], now).map((e) => e.scheduleId)).toEqual([1])
  })

  it('finds the next class after today, in a later semester if this one has none left', () => {
    const monday = { ...entry(1, 'MONDAY', '09:00:00'), semesterStart: '2026-09-01', semesterEnd: '2027-01-15' }
    const today = { ...entry(2, 'WEDNESDAY', '14:00:00'), semesterStart: '2026-09-01', semesterEnd: '2026-10-08' }
    const spring = { ...entry(3, 'TUESDAY', '08:00:00'), semesterStart: '2027-02-01', semesterEnd: '2027-06-01' }
    expect(nextClass([today, spring, monday], now)).toMatchObject({ entry: { scheduleId: 1 }, date: '2026-10-12' })
    expect(nextClass([today, spring], now)).toMatchObject({ entry: { scheduleId: 3 }, date: '2027-02-02' })
    expect(nextClass([today], now)).toBeNull()
    expect(noClassesText([monday], now)).toBe('No classes today. Next: Monday Oct 12, 2026, 09:00, CS101 Section A.')
    expect(noClassesText([], now)).toBe('No classes today.')
  })

  it('lists unsubmitted work due from now on, soonest first, at most five', () => {
    const items = [
      item(1, '2026-10-20T23:59:00'),
      item(2, '2026-10-08T09:00:00'),
      item(3, '2026-10-01T23:59:00'),
      item(4, '2026-10-09T09:00:00', sub('SUBMITTED', '2026-10-05T10:00:00')),
      item(5, null),
    ]
    expect(upcomingDue(items, now).map((i) => i.assessment.assessmentId)).toEqual([2, 1])
    expect(overdue(items, now).map((i) => i.assessment.assessmentId)).toEqual([3])
    expect(upcomingDue(Array.from({ length: 8 }, (_, k) => item(k, '2026-12-01T00:00:00')), now)).toHaveLength(5)
  })

  it('lists graded work, newest submission first', () => {
    const items = [
      item(1, null, sub('GRADED', '2026-09-10T10:00:00')),
      item(2, null, sub('SUBMITTED', '2026-09-20T10:00:00')),
      item(3, null, sub('GRADED', '2026-09-15T10:00:00')),
    ]
    expect(latestGraded(items).map((i) => i.assessment.assessmentId)).toEqual([3, 1])
  })
})
