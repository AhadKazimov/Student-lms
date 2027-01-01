/** Deep enough for white letters, and far enough apart to tell subjects from each other. */
const HUES = [330, 22, 196, 268, 164, 246, 350, 226, 300]

/** The subject letters of a course code: "MATH" of MATH101. */
export const subjectOf = (code: string): string => /^\p{L}+/u.exec(code)?.[0] ?? code

/** Each subject's own color (a hue), the same on course cards and in the timetable. */
export const subjectHue = (code: string): number =>
  HUES[[...subjectOf(code)].reduce((sum, c) => sum * 8 + c.charCodeAt(0), 0) % HUES.length]
