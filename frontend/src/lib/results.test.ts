import { describe, expect, it } from 'vitest'
import { row } from '../test/teacher'
import { classResults } from './results'

const graded = (id: number, score: number, enrollmentStatus = 'ACTIVE') => row(id, `S${id}`, { submissionId: id, status: 'GRADED', score, enrollmentStatus })

describe('classResults', () => {
  it('is empty until someone is graded', () => {
    expect(classResults([row(1, 'A'), row(2, 'B', { submissionId: 2, status: 'SUBMITTED' })], 20)).toBeNull()
  })

  it('sums up the graded students who are still in the section, by percent of the maximum', () => {
    const r = classResults([graded(1, 20), graded(2, 18), graded(3, 17.9), graded(4, 0), graded(5, 1, 'DROPPED'), row(6, 'F')], 20)!
    expect(r).toMatchObject({ graded: 4, average: 13.975, median: 17.95, highest: 20, lowest: 0 })
    expect(r.bands.map((b) => b.count)).toEqual([2, 1, 0, 0, 0, 1])
    expect(classResults([graded(1, 5), graded(2, 9), graded(3, 6)], 10)!.median).toBe(6)
  })
})
