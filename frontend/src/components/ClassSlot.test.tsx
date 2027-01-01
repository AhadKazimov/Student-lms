import { render, screen } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import { daysUntil } from '../lib/dashboard'
import { ClassSlot } from './ClassSlot'
import { DueBadge } from './DueBadge'

const at = (h: number, m = 0) => new Date(2026, 8, 7, h, m)
const slot = (now?: Date) => render(<ClassSlot code="CS101" startTime="09:00:00" endTime="10:30:00" now={now}>Class</ClassSlot>).container.firstChild

describe('ClassSlot', () => {
  it('marks the class running now, from its first minute to its last', () => {
    expect(slot(at(9))).toHaveClass('running')
    expect(screen.getByText('Now')).toBeInTheDocument()
    expect(slot(at(10, 29))).toHaveClass('running')
  })

  it('fades a class that is over, and marks nothing before it or on another day', () => {
    expect(slot(at(10, 30))).toHaveClass('over')
    expect(slot(at(8, 59))).toHaveAttribute('class', 'class-slot')
    expect(slot()).toHaveAttribute('class', 'class-slot')
    expect(screen.queryByText('Now')).not.toBeInTheDocument()
  })
})

describe('DueBadge', () => {
  it('counts calendar days, whatever the hour', () => {
    expect(daysUntil('2026-09-07T23:59:00', at(8))).toBe(0)
    expect(daysUntil('2026-09-08T00:05:00', at(23, 50))).toBe(1)
    render(<><DueBadge due="2026-09-07T23:59:00" now={at(8)} /><DueBadge due="2026-09-08T09:00:00" now={at(8)} /><DueBadge due="2026-09-12T09:00:00" now={at(8)} /></>)
    expect(screen.getByText('Today')).toHaveClass('bad')
    expect(screen.getByText('Tomorrow')).toHaveClass('bad')
    expect(screen.getByText('In 5 days')).toBeInTheDocument()
  })
})
