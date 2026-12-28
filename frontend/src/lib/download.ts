/** Saves text as a file in the browser's downloads. */
export function downloadText(fileName: string, text: string, type = 'text/csv;charset=utf-8') {
  const url = URL.createObjectURL(new Blob([text], { type }))
  const a = document.createElement('a')
  a.href = url
  a.download = fileName
  document.body.appendChild(a)
  a.click()
  a.remove()
  URL.revokeObjectURL(url)
}

/**
 * A spreadsheet runs a cell that starts with = + - or @ as a formula, and people type that text themselves. A ' in
 * front makes it plain text. A cell that already looks marked gets one more, so taking one off again (CsvTable on the
 * server, when the file is uploaded) always gives back what was typed.
 */
const FORMULA = /^'*[ \t\r\n]*[=+\-@]/

/** One CSV line: fields with a separator, quote or line break are quoted, and none can run as a formula. */
export function csvLine(fields: (string | null | undefined)[], separator: ',' | ';' = ','): string {
  return fields.map((f) => {
    const v = f && FORMULA.test(f) ? `'${f}` : f ?? ''
    return /[",;\r\n]/.test(v) ? `"${v.replace(/"/g, '""')}"` : v
  }).join(separator)
}

/** Saves a file fetched from the server in the browser's downloads. */
export function downloadBlob(fileName: string, blob: Blob) {
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = fileName
  document.body.append(a)
  a.click()
  a.remove()
  // Not at once: the browser may still be reading it.
  setTimeout(() => URL.revokeObjectURL(url), 10_000)
}
