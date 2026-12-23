import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from './client'

/** An open report, with the reported message as it is now (its text is null once deleted). */
export interface ReportRow {
  reportId: number
  messageId: number
  conversationId: number
  messageText: string | null
  fileUrl: string | null
  linkedTask: string | null
  senderDeleted: boolean
  sentAt: string
  senderId: number
  senderName: string
  senderRole: string
  reportedById: number
  reportedByName: string
  reason: string | null
  reportedAt: string
}
export interface ReportPage { items: ReportRow[]; page: number; size: number; total: number }
export interface BlockedWord { id: number; word: string }

const KEYS = { reports: ['message-reports'] as const, words: ['blocked-words'] as const }

export function useReports(page: number) {
  return useQuery({
    queryKey: [...KEYS.reports, page],
    queryFn: () => api<ReportPage>(`/api/admin/messages/reports${page > 0 ? `?page=${page}` : ''}`),
  })
}

/** Removes a message's content for good; the reason goes into the audit log. */
export function useRemoveMessage() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ messageId, reason }: { messageId: number; reason: string }) =>
      api(`/api/admin/messages/${messageId}/remove`, { method: 'POST', body: { text: reason } }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: KEYS.reports }),
  })
}

/** Closes a message's reports and leaves the message as it is. */
export function useDismissReports() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (messageId: number) => api(`/api/admin/messages/${messageId}/dismiss`, { method: 'POST' }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: KEYS.reports }),
  })
}

export function useBlockedWords() {
  return useQuery({ queryKey: KEYS.words, queryFn: () => api<BlockedWord[]>('/api/admin/messages/blocked-words') })
}

export function useAddBlockedWord() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (word: string) => api<BlockedWord>('/api/admin/messages/blocked-words', { method: 'POST', body: { text: word } }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: KEYS.words }),
  })
}

export function useRemoveBlockedWord() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id: number) => api(`/api/admin/messages/blocked-words/${id}`, { method: 'DELETE' }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: KEYS.words }),
  })
}
