import { useMutation, useQuery } from '@tanstack/react-query'
import { api } from './client'

/** enabled: whether questions can be asked; left: how many more today. */
export interface AssistantInfo { enabled: boolean; left: number; rules: string; rulesUpdatedAt: string | null }
export interface Exchange { question: string; answer: string }
/** page: the page the answer is about, if any; open: the student asked to go there. */
export interface Answer { answer: string; page: string | null; open: boolean; left: number }

export const useAssistant = () =>
  useQuery({ queryKey: ['assistant'], queryFn: () => api<AssistantInfo>('/api/student/assistant') })

/** The server keeps no conversation: the earlier questions and answers go along each time. */
export const useAsk = () => useMutation({
  mutationFn: (body: { question: string; earlier: Exchange[] }) =>
    api<Answer>('/api/student/assistant', { method: 'POST', body }),
})
