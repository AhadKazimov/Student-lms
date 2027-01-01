import type { CSSProperties, ReactNode } from 'react'
import { minutes } from '../lib/format'
import { subjectHue } from '../lib/subjectHue'
import { t } from '../i18n'

/** Around a class in a timetable: the color of its subject, and on its day whether it is running now or over. */
export function ClassSlot({ code, startTime, endTime, now, children }: {
  code: string
  startTime: string
  endTime: string
  /** Only for a class that meets today. */
  now?: Date
  children: ReactNode
}) {
  const at = now ? now.getHours() * 60 + now.getMinutes() : null
  const running = at !== null && at >= minutes(startTime) && at < minutes(endTime)
  const over = at !== null && at >= minutes(endTime)
  return (
    <div className={running ? 'class-slot running' : over ? 'class-slot over' : 'class-slot'} style={{ '--hue': subjectHue(code) } as CSSProperties}>
      {children}
      {running && <span className="chip now-chip">{t('timetable.now')}</span>}
    </div>
  )
}
