import { describe, expect, it } from 'vitest'
import { setLanguage } from '../i18n'
import { apiDay, clashesWith, date, dateTime, dayIndex, dayName, gradedSoFar, label, num, overlaps, parseLocal, time } from './format'

describe('format helpers', () => {
  it('orders days Monday first and unknown last', () => {
    expect(['SUNDAY', 'monday', 'FRIDAY', '??'].sort((a, b) => dayIndex(a) - dayIndex(b)))
      .toEqual(['monday', 'FRIDAY', 'SUNDAY', '??'])
  })

  it('names the weekday the way the API does', () => {
    expect(apiDay(new Date(2026, 8, 7))).toBe('MONDAY')
    expect(apiDay(new Date(2026, 8, 13))).toBe('SUNDAY')
    expect(dayName('WEDNESDAY')).toBe('Wednesday')
  })

  it('shortens times and trims numbers', () => {
    expect(time('09:00:00')).toBe('09:00')
    expect(time(null)).toBe('')
    expect(num(87)).toBe('87')
    expect(num(26.1)).toBe('26.1')
    expect(num(3.14159)).toBe('3.14')
    expect(num(null)).toBe('–')
  })

  it('reads server dates as local time without shifting the day', () => {
    const d = parseLocal('2026-10-15T23:59:00')
    expect([d.getFullYear(), d.getMonth(), d.getDate(), d.getHours(), d.getMinutes()]).toEqual([2026, 9, 15, 23, 59])
    expect(parseLocal('2026-09-07').getDate()).toBe(7)
    expect(date('2026-09-07')).toContain('2026')
  })

  it('writes Azerbaijani months by name, which Chrome cannot', () => {
    setLanguage('az')
    try {
      expect(date('2026-12-24')).toBe('24 dek 2026')
      expect(dateTime('2027-01-12T23:59:00')).toBe('12 yan 2027, 23:59')
    } finally {
      setLanguage('en')
      localStorage.removeItem('lms.lang')
    }
  })

  it('turns codes into words', () => {
    expect(label('MIDTERM')).toBe('Midterm')
    expect(label('LECTURE_NOTES')).toBe('Lecture notes')
    expect(label(null)).toBe('')
  })

  it('finds overlapping classes; back-to-back is not a clash', () => {
    const a = { dayOfWeek: 'MONDAY', startTime: '09:00:00', endTime: '10:30:00' }
    expect(overlaps(a, { dayOfWeek: 'MONDAY', startTime: '10:00:00', endTime: '11:00:00' })).toBe(true)
    expect(overlaps(a, { dayOfWeek: 'MONDAY', startTime: '10:30:00', endTime: '12:00:00' })).toBe(false)
    expect(overlaps(a, { dayOfWeek: 'TUESDAY', startTime: '09:00:00', endTime: '10:30:00' })).toBe(false)
    expect(overlaps(a, { dayOfWeek: 'monday', startTime: '08:00:00', endTime: '12:00:00' })).toBe(true)
  })

  it("lists the student's clashing classes, ignoring the section itself", () => {
    const mine = [
      { courseSectionId: 1, courseCode: 'CS101', dayOfWeek: 'MONDAY', startTime: '09:00:00', endTime: '10:30:00' },
      { courseSectionId: 2, courseCode: 'MA201', dayOfWeek: 'FRIDAY', startTime: '13:00:00', endTime: '14:00:00' },
    ]
    const section = { courseSectionId: 5, classes: [{ dayOfWeek: 'MONDAY', startTime: '10:00:00', endTime: '11:00:00' }] }

    expect(clashesWith(section, mine).map((c) => c.courseCode)).toEqual(['CS101'])
    expect(clashesWith({ ...section, courseSectionId: 1 }, mine)).toEqual([])
  })

  it('works out the grade on graded work so far', () => {
    const line = (score: number | null, weight: number, contribution: number | null) => ({ score, weight, contribution })
    expect(gradedSoFar([line(87, 30, 26.1), line(null, 40, 0), line(null, 30, 0)]))
      .toEqual({ earned: 26.1, weight: 30, percent: expect.closeTo(87, 5) })
    expect(gradedSoFar([line(null, 50, 0), line(null, 50, 0)])).toBeNull()
    expect(gradedSoFar([line(80, 50, 40), line(90, 50, 45)])).toBeNull()
  })
})

describe('meetingDates', () => {
  it('lists the weekday from the semester start up to today, newest first', async () => {
    const { meetingDates } = await import('./format')
    expect(meetingDates('MONDAY', '2026-09-01', '2027-01-15', new Date(2026, 8, 16, 12)))
      .toEqual(['2026-09-14', '2026-09-07'])
    expect(meetingDates('MONDAY', '2026-09-01', '2026-09-10', new Date(2026, 11, 1))).toEqual(['2026-09-07'])
    expect(meetingDates('MONDAY', '2026-09-01', '2027-01-15', new Date(2026, 8, 6))).toEqual([])
    expect(meetingDates('MONDAY', null, null, new Date())).toEqual([])
  })
})
