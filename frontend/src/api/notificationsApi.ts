import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { language } from '../i18n'
import { api } from './client'
import type { Page } from './types'

export interface Notification {
  id: number
  kind: string
  title: string
  text: string
  /** The page it is about, e.g. /courses/5. */
  path: string
  createdAt: string
  read: boolean
}

const KEY = ['notifications']

/** The bell's number, checked every 30 seconds. */
export const useUnreadNotifications = () =>
  useQuery({ queryKey: [...KEY, 'unread'], queryFn: () => api<{ count: number }>('/api/notifications/unread'), refetchInterval: 30_000 })

/** Newest first; page counts from 0. The server writes them in the chosen language. */
export const useNotifications = (page: number) =>
  useQuery({
    queryKey: [...KEY, 'list', language(), page],
    queryFn: () => api<Page<Notification>>(`/api/notifications${page > 0 ? `?page=${page}` : ''}`),
    refetchInterval: 30_000,
  })

/** Marks one read, or with upTo all up to that one, so one that has just arrived stays unread. */
export function useMarkRead() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (v: { id: number } | { upTo: number }) =>
      'id' in v ? api<void>(`/api/notifications/${v.id}/read`, { method: 'POST' })
        : api<void>('/api/notifications/read', { method: 'POST', body: v }),
    onSettled: () => queryClient.invalidateQueries({ queryKey: KEY }),
  })
}
