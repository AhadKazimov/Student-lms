import type { SubmissionRow } from '../api/teacherTypes'

/** Bands of the score as a percentage of the maximum, best first: [from, to]. */
const BANDS = [[90, 100], [80, 89], [70, 79], [60, 69], [50, 59], [0, 49]] as const

export interface ClassResults {
  graded: number
  average: number
  median: number
  highest: number
  lowest: number
  bands: { from: number; to: number; count: number }[]
}

/** How the section's active students did on one assessment; null while nobody is graded. */
export function classResults(rows: SubmissionRow[], maxPoints: number): ClassResults | null {
  const scores = rows
    .filter((r) => r.enrollmentStatus === 'ACTIVE' && r.status === 'GRADED' && r.score !== null)
    .map((r) => r.score!)
    .sort((a, b) => a - b)
  if (scores.length === 0) return null
  const mid = Math.floor(scores.length / 2)
  const bandOf = (score: number) => BANDS.findIndex(([from]) => score / maxPoints * 100 >= from)
  return {
    graded: scores.length,
    average: scores.reduce((sum, s) => sum + s, 0) / scores.length,
    median: scores.length % 2 ? scores[mid] : (scores[mid - 1] + scores[mid]) / 2,
    highest: scores[scores.length - 1],
    lowest: scores[0],
    bands: BANDS.map(([from, to], i) => ({ from, to, count: scores.filter((s) => bandOf(s) === i).length })),
  }
}
