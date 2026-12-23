import type { AdminReservation, ApprovalStep, Approver } from '../api/types'
import { diffDays, dot, fullPeriod, localDate, shortDot } from './format'

/* 전자결재 문서를 화면에 그리기 위한 도우미 */

export type StampMark = '기안' | '승인' | '반려'

/** 결재란의 한 칸 */
export interface StampEntry {
  key: string
  /** 칸 머리글: 기안, 결재, 최종 승인 */
  role: string
  name: string
  /** 직위나 부서 */
  sub?: string
  stamp?: StampMark
  /** 결재한 날 (MM.DD) */
  date?: string
  /** 지금 결재할 차례 */
  current?: boolean
  /** 관리자 전결·취소·반려로 건너뛴 단계 */
  skipped?: boolean
}

const STEP_STAMP: Partial<Record<ApprovalStep['status'], StampMark>> = { APPROVED: '승인', REJECTED: '반려' }
/** 관리자가 최종 승인한 뒤의 상태 */
const FINAL_APPROVED: AdminReservation['status'][] = ['승인', '대여중', '반납신청', '연체', '반납완료']

const decidedOn = (step: ApprovalStep) => (step.decidedAt ? shortDot(localDate(step.decidedAt)) : undefined)

/** 지금 결재할 차례인 단계 번호 (없으면 undefined) */
export function currentStep(doc: Pick<AdminReservation, 'status' | 'approvals'>) {
  if (doc.status !== '결재중') return undefined
  return doc.approvals.find((s) => s.status === 'PENDING')?.step
}

/** 결재 진행 상황 한 줄. 예: "결재 1/2 · 다음 박팀장", "최종 승인 대기" */
export function approvalProgress(doc: Pick<AdminReservation, 'status' | 'approvals'>) {
  if (doc.status !== '결재중') return undefined
  const done = doc.approvals.filter((s) => s.status === 'APPROVED').length
  const next = doc.approvals.find((s) => s.status === 'PENDING')
  return next ? `결재 ${done}/${doc.approvals.length} · ${next.approverName} 차례` : '방송실 최종 승인 대기'
}

/** 저장된 신청서의 결재란 */
export function docEntries(doc: AdminReservation): StampEntry[] {
  const turn = currentStep(doc)
  const lineDone = doc.status === '결재중' && turn === undefined
  const rejectedInLine = doc.approvals.some((s) => s.status === 'REJECTED')
  return [
    { key: 'draft', role: '기안', name: doc.user, sub: doc.position ?? doc.departmentName, stamp: '기안', date: shortDot(doc.createdAt) },
    ...doc.approvals.map((s): StampEntry => ({
      key: `step-${s.step}`,
      role: '결재',
      name: s.approverName,
      sub: s.position ?? s.departmentName ?? undefined,
      stamp: STEP_STAMP[s.status],
      date: decidedOn(s),
      current: s.step === turn,
      skipped: s.status === 'SKIPPED',
    })),
    {
      key: 'final',
      role: '최종 승인',
      name: '방송실',
      sub: '관리자',
      stamp: FINAL_APPROVED.includes(doc.status) ? '승인' : doc.status === '반려' && !rejectedInLine ? '반려' : undefined,
      current: lineDone,
    },
  ]
}

export function docFields(doc: AdminReservation): [string, string][] {
  return [
    ['문서번호', doc.no],
    ['기안일', dot(doc.createdAt)],
    ['신청자', `${doc.user} (${doc.loginId})`],
    ['소속', doc.dept],
    ['대여 구분', doc.urgent ? '긴급대여' : '일반대여'],
    ['대여 기간', `${fullPeriod(doc.start, doc.end)} (${diffDays(doc.start, doc.end) + 1}일)`],
    ['장비 · 수량', doc.items.map((i) => `${i.name} ×${i.qty}`).join(', ')],
    ['사용 목적', doc.purpose],
    ...(doc.urgentReason ? ([['긴급 사유', doc.urgentReason]] as [string, string][]) : []),
    ...(doc.note ? ([['비고', doc.note]] as [string, string][]) : []),
  ]
}

export function docComments(doc: AdminReservation) {
  return doc.approvals
    .filter((s) => s.comment)
    .map((s) => ({ key: `c-${s.step}`, name: s.approverName, mark: STEP_STAMP[s.status] ?? '', text: s.comment! }))
}

/** "방송부 2학년부 · 부장" */
export const approverLabel = (a: Approver) => [a.departmentName, a.position].filter(Boolean).join(' · ')
