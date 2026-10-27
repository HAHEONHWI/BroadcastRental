import type { Equipment } from '../api/types'
import { addDays, dow } from './format'

export type DayState = 'free' | 'partial' | 'full' | 'blocked'

export const DAY_BG: Record<DayState, string> = {
  free: 'var(--color-bg)',
  partial: 'var(--color-accent-800)',
  full: 'var(--color-accent)',
  blocked: 'var(--color-neutral-800)',
}

export const LEGEND: [DayState, string][] = [
  ['free', '여유'],
  ['partial', '일부 예약'],
  ['full', '전체 예약'],
  ['blocked', '대여 불가'],
]

export interface Day {
  date: string
  d: number
  dow: string
  weekend: boolean
}

export function nextDays(from: string, count: number): Day[] {
  return Array.from({ length: count }, (_, i) => {
    const date = addDays(from, i)
    const w = dow(date)
    return { date, d: Number(date.slice(8)), dow: w, weekend: w === '토' || w === '일' }
  })
}

/** 그날의 상태. booked 는 그날 예약된 수량(GET /api/equipments/schedule). 대여 불가 장비와 주말은 막는다. */
export function dayState(eq: Equipment, booked: number, day: Day): { state: DayState; booked: number } {
  if (eq.status === '수리중' || eq.status === '사용불가' || eq.status === '폐기' || day.weekend) return { state: 'blocked', booked: 0 }
  if (booked === 0) return { state: 'free', booked }
  return { state: booked >= eq.qty ? 'full' : 'partial', booked }
}
