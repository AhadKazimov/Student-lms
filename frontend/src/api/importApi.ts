import { api } from './client'

export type ImportKind = 'students' | 'teachers' | 'courses' | 'sections'

export interface RowProblem { row: number; message: string }

/** The check of a file: nothing is saved yet. */
export interface ImportReport {
  kind: ImportKind
  fileName: string
  rows: number
  okRows: number
  /** About the file as a whole; when there are any, no row was checked. */
  fileProblems: string[]
  problems: RowProblem[]
  canImport: boolean
}

export interface ImportedAccount {
  firstName: string
  lastName: string
  email: string
  universityNumber: string | null
  code: string
  expiresAt: string
}

/** emailed: how many of the codes are also being emailed to their users. */
export interface ImportResult { kind: ImportKind; fileName: string; imported: number; accounts: ImportedAccount[]; emailed: number }

const I = '/api/admin/import'

function upload<T>(path: string, file: File) {
  const form = new FormData()
  form.append('file', file)
  return api<T>(path, { method: 'POST', body: form })
}

export const fetchTemplate = (kind: ImportKind) => api<string>(`${I}/${kind}/template`)
export const checkImport = (kind: ImportKind, file: File) => upload<ImportReport>(`${I}/${kind}/check`, file)
export const runImport = (kind: ImportKind, file: File, emailCodes = false) =>
  upload<ImportResult>(`${I}/${kind}${emailCodes ? '?emailCodes=true' : ''}`, file)
