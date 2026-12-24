import type { CSSProperties } from 'react'

/** Deep enough for white letters, and far enough apart to tell subjects from each other. */
const HUES = [330, 22, 196, 268, 164, 246, 350, 226, 300]

/**
 * The colored band on top of a course card: the subject letters of the code ("MATH" of MATH101) on a color of their
 * own, the same everywhere. Decoration only, as the card says the code again.
 */
export function CourseCover({ code }: { code: string }) {
  const subject = /^\p{L}+/u.exec(code)?.[0] ?? code
  const hue = HUES[[...subject].reduce((sum, c) => sum * 8 + c.charCodeAt(0), 0) % HUES.length]
  return <span className="course-cover" style={{ '--hue': hue } as CSSProperties} aria-hidden="true" data-subject={subject} />
}
