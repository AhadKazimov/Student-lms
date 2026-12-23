// The rules for files handed in with work. The server checks the same ones (SubmissionFileService).

import { locale, t } from '../i18n'

export const MAX_FILES = 5
const MB = 1024 * 1024
export const MAX_FILE_BYTES = 10 * MB

const TYPES = ['pdf', 'doc', 'docx', 'odt', 'rtf', 'txt', 'md', 'tex', 'xls', 'xlsx', 'ods', 'csv', 'ppt', 'pptx', 'odp',
  'jpg', 'jpeg', 'png', 'gif', 'webp', 'heic', 'zip', 'java', 'py', 'ipynb', 'c', 'h', 'cpp', 'cs', 'sql', 'json', 'xml']

/** For the file picker, so it offers only what is accepted. */
export const ACCEPT = TYPES.map((x) => `.${x}`).join(',')

/** Why this file cannot be handed in, or null when it can. */
export function fileProblem(file: File): string | null {
  const dot = file.name.lastIndexOf('.')
  if (dot < 1 || !TYPES.includes(file.name.slice(dot + 1).toLowerCase())) return t('files.badType', { name: file.name })
  if (file.size === 0) return t('files.empty', { name: file.name })
  if (file.size > MAX_FILE_BYTES) return t('files.tooLarge', { name: file.name })
  return null
}

/** 2411724 -> "2.3 MB" */
export function fileSize(bytes: number): string {
  const mb = bytes >= MB
  const value = mb ? bytes / MB : Math.max(1, Math.round(bytes / 1024))
  return `${value.toLocaleString(locale(), { maximumFractionDigits: 1 })} ${t(mb ? 'files.mb' : 'files.kb')}`
}
