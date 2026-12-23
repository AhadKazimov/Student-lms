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

/** One CSV line: fields with a separator, quote or line break are quoted. */
export function csvLine(fields: (string | null | undefined)[], separator: ',' | ';' = ','): string {
  return fields.map((f) => {
    const v = f ?? ''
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
