import { useMutation, useQuery } from '@tanstack/react-query'
import { api } from './client'

/** enabled: whether questions can be asked; left: how many more today. */
export interface AssistantInfo { enabled: boolean; left: number; rules: string; rulesUpdatedAt: string | null }
export interface Exchange { question: string; answer: string }

export const useAssistant = () =>
  useQuery({ queryKey: ['assistant'], queryFn: () => api<AssistantInfo>('/api/student/assistant') })

/** The server keeps no conversation: the earlier questions and answers go along each time. */
export const useAsk = () => useMutation({
  mutationFn: (body: { question: string; earlier: Exchange[] }) =>
    api<{ answer: string; left: number }>('/api/student/assistant', { method: 'POST', body }),
})
