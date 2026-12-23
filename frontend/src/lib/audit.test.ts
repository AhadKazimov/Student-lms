import { afterEach, describe, expect, it } from 'vitest'
import { setLanguage } from '../i18n'
import { auditChanges } from './audit'

const lines = (details: Record<string, unknown>) => auditChanges(details).map((l) => `${l.name}: ${l.text}`)

describe('auditChanges', () => {
  afterEach(() => setLanguage('en'))

  const graded = {
    assessmentId: 754, assessment: 'Midterm Exam',
    before: { score: null, feedback: null, status: 'SUBMITTED' }, after: { score: 99, feedback: null, status: 'GRADED' },
  }

  it('shows what changed in words, without database numbers', () => {
    expect(lines(graded)).toEqual(['Score: – → 99', 'Status: Submitted → Graded', 'Assessment: Midterm Exam'])
    setLanguage('ru')
    expect(lines(graded)[0]).toBe('Балл: – → 99')
  })

  it('shows dates and days as people write them, and names a field it has no text for', () => {
    expect(lines({ before: { dayOfWeek: 'MONDAY', startDate: '2026-09-01', endDate: 'null', gradesSubmittedBy: 3 } }))
      .toEqual(['Day: Monday', 'Start date: Sep 1, 2026', 'End date: –'])
    expect(lines({ someNewThing: 5 })).toEqual(['Some new thing: 5'])
  })

  it('keeps text people wrote as it is', () => {
    expect(lines({ after: { feedback: 'ACTIVE' } })).toEqual(['Feedback: ACTIVE'])
  })
})
