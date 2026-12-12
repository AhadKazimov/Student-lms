import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from './client'

export interface EmailKindSetting { kind: string; label: string; on: boolean; canTurnOff: boolean }
/** emailEnabled false: the LMS sends no email yet (no mail server set up). */
export interface EmailSettings { emailEnabled: boolean; kinds: EmailKindSetting[] }

export interface OutboxRow {
  id: number
  createdAt: string
  toAddress: string
  kind: string
  subject: string
  status: 'WAITING' | 'SENT' | 'FAILED'
  attempts: number
  lastError: string | null
  sendAfter: string
  sentAt: string | null
  failedAt: string | null
}
export interface OutboxPage { items: OutboxRow[]; page: number; size: number; total: number }
export interface OutboxCounts { emailEnabled: boolean; waiting: number; failed: number; sentLastDay: number }

export function useEmailSettings() {
  return useQuery({ queryKey: ['email-settings'], queryFn: () => api<EmailSettings>('/api/account/email-settings') })
}

/** Turns off the kinds listed and every other kind back on. */
export function useSaveEmailSettings() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (off: string[]) => api<EmailSettings>('/api/account/email-settings', { method: 'PUT', body: { off } }),
    onSuccess: (data) => queryClient.setQueryData(['email-settings'], data),
  })
}

/** Admin: whether email is on, and how the outbox stands. */
export function useEmailCounts() {
  return useQuery({ queryKey: ['a', 'email-counts'], queryFn: () => api<OutboxCounts>('/api/admin/email/counts') })
}

export function useOutbox(status: string, page: number) {
  const q = new URLSearchParams({ page: String(page) })
  if (status) q.set('status', status)
  return useQuery({ queryKey: ['a', 'outbox', status, page], queryFn: () => api<OutboxPage>(`/api/admin/email/outbox?${q}`) })
}
