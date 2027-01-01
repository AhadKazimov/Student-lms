import type { CSSProperties } from 'react'
import { subjectHue, subjectOf } from '../lib/subjectHue'

/**
 * The colored band on top of a course card: the subject letters of the code ("MATH" of MATH101) on a color of their
 * own, the same everywhere. Decoration only, as the card says the code again.
 */
export function CourseCover({ code }: { code: string }) {
  return <span className="course-cover" style={{ '--hue': subjectHue(code) } as CSSProperties} aria-hidden="true" data-subject={subjectOf(code)} />
}
