import type { EquipmentStatus, RentalStatus } from '../api/types'

export const EQUIPMENT_TAG: Record<EquipmentStatus, string> = {
  대여가능: 'tag tag-ok',
  대여중: 'tag tag-accent',
  수리중: 'tag tag-warn',
  사용불가: 'tag tag-danger',
  폐기: 'tag tag-neutral',
}

export const RENTAL_TAG: Record<RentalStatus, string> = {
  작성중: 'tag tag-neutral',
  결재중: 'tag tag-warn',
  승인: 'tag tag-accent',
  대여중: 'tag tag-accent',
  반납신청: 'tag tag-warn',
  반납완료: 'tag tag-neutral',
  연체: 'tag tag-danger',
  취소: 'tag tag-neutral',
  반려: 'tag tag-danger',
}

/** 홈 화면 대여 현황 카드의 상태 점 색 */
export const RENTAL_DOT: Partial<Record<RentalStatus, string>> = {
  대여중: 'var(--color-accent)',
  승인: 'var(--color-accent)',
  연체: 'var(--color-danger)',
  반납신청: 'var(--color-warn)',
  결재중: 'var(--color-warn)',
}

const DOW = ['일', '월', '화', '수', '목', '금', '토']

const parse = (iso: string) => new Date(`${iso}T00:00:00`)
const pad = (n: number) => String(n).padStart(2, '0')

/** 서버 시각(ISO, UTC)을 이 기기 시간대의 YYYY-MM-DD 로 바꾼다 */
export const localDate = (instant: string) => {
  const d = new Date(instant)
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
}

export const dot = (iso: string) => `${iso.slice(0, 4)}.${iso.slice(5, 7)}.${iso.slice(8, 10)}`
export const shortDot = (iso: string) => `${iso.slice(5, 7)}.${iso.slice(8, 10)}`
export const period = (start: string, end: string) => `${shortDot(start)} – ${shortDot(end)}`
export const fullPeriod = (start: string, end: string) => `${dot(start)} – ${dot(end)}`
export const dow = (iso: string) => DOW[parse(iso).getDay()]

export function addDays(iso: string, days: number) {
  const d = parse(iso)
  d.setDate(d.getDate() + days)
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
}

export function diffDays(from: string, to: string) {
  return Math.round((parse(to).getTime() - parse(from).getTime()) / 86_400_000)
}

/** 반납 예정일 기준 D-day. 지나면 '연체 N일' */
export function dday(end: string, today: string) {
  const d = diffDays(today, end)
  if (d > 0) return { label: `D-${d}`, color: 'var(--color-neutral-400)' }
  if (d === 0) return { label: 'D-day', color: 'var(--color-accent)' }
  return { label: `연체 ${-d}일`, color: 'var(--color-danger)' }
}

export const isActive = (status: RentalStatus) => ['승인', '대여중', '반납신청', '연체'].includes(status)
