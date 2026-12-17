import { Warning } from '@phosphor-icons/react'
import { useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router'
import { adminApi, today } from '../../api/client'
import { useAdminAction, useAdminReservations, useReservationSummary } from '../../api/adminQueries'
import type { RentalStatus } from '../../api/types'
import { useApp } from '../../auth/AppContext'
import { AdminOnly, ConfirmDialog, TableBox } from '../../components/admin'
import { Empty, LoadMore, PageHeader, QueryFeedback, Tabs } from '../../components/ui'
import { approvalProgress, currentStep } from '../../lib/approval'
import { RENTAL_TAG, dday, isActive, period } from '../../lib/format'

type Tab = 'approve' | 'checkout' | 'return' | 'overdue' | 'history' | 'all'

/** 탭마다 보여줄 상태. 빈 배열이면 전체 */
const TAB_STATUSES: Record<Tab, RentalStatus[]> = {
  approve: ['결재중'],
  checkout: ['승인'],
  return: ['대여중', '반납신청', '연체'],
  overdue: ['연체'],
  history: ['반납완료', '취소', '반려'],
  all: [],
}

const ACTION_LABEL = { approve: '승인', reject: '반려', checkout: '출고 처리', return: '반납 처리', cancel: '취소' }

export function AdminRentalsPage() {
  const [params, setParams] = useSearchParams()
  const navigate = useNavigate()
  const tab = (params.get('tab') as Tab) ?? 'approve'
  const query = useAdminReservations(TAB_STATUSES[tab] ?? TAB_STATUSES.approve)
  const { data: rows = [], isPending } = query
  const summaryQuery = useReservationSummary()
  const { data: s } = summaryQuery
  const { showToast } = useApp()
  const [confirm, setConfirm] = useState<{ message: string; run: () => void } | null>(null)
  const act = useAdminAction(adminApi.handleReservation, ({ no, action }) => `${no} ${ACTION_LABEL[action]} 완료`)
  const remind = useAdminAction(adminApi.remind)
  const T = today()
  const summary: [string, number][] = [
    ['승인 대기', s?.requested ?? 0],
    ['출고 대기', s?.approved ?? 0],
    ['대여중', s?.checkedOut ?? 0],
    ['반납 신청', s?.returnRequested ?? 0],
    ['연체', s?.overdue ?? 0],
  ]

  return (
    <AdminOnly>
      <PageHeader title="대여 관리" roleTag="관리자" desc="결재가 끝난 대여 신청을 최종 승인하고 출고·반납, 연체, 취소를 처리합니다." />
      <Tabs
        tabs={[
          ['approve', '승인 대기', s?.requested ?? 0],
          ['checkout', '승인 · 출고 처리'],
          ['return', '반납 처리'],
          ['overdue', '연체 관리'],
          ['history', '대여 이력'],
          ['all', '전체 대여 현황'],
        ]}
        value={tab}
        onChange={(t) => setParams({ tab: t }, { replace: true })}
      />
      <QueryFeedback query={summaryQuery} />
      {!summaryQuery.isPending && !summaryQuery.isError && <div className="grid grid-cols-[repeat(auto-fit,minmax(130px,1fr))] gap-2.5">
        {summary.map(([label, n]) => (
          <div key={label} className="flex items-baseline justify-between rounded-2xl bg-surface px-3.5 py-3">
            <span className="text-sm text-n-400">{label}</span>
            <span className="text-[22px] font-medium">{n}</span>
          </div>
        ))}
      </div>}
      {tab === 'overdue' && (
        <div className="flex items-center gap-2.5 rounded-[10px] px-3.5 py-3 text-sm text-n-200 shadow-[inset_0_0_0_1px_var(--color-accent-700)]">
          <Warning size={18} color="var(--color-accent)" />
          반납 기한이 지난 대여는 매시 정각에 연체로 바뀌고 알림이 발송됩니다. 반납 독촉은 알림 설정의 연체 알림을 따릅니다.
        </div>
      )}
      <QueryFeedback query={query} />
      {query.total !== undefined && <span className="text-sm text-n-500">전체 {query.total}건 중 {rows.length}건 표시</span>}
      <TableBox minWidth={900}>
        <thead><tr><th>신청번호</th><th>신청자</th><th>장비</th><th>대여 기간</th><th>잔여 / 연체</th><th>상태</th><th className="text-right">처리</th></tr></thead>
        <tbody>
          {rows.map((r) => {
            const d = isActive(r.status) ? dday(r.end, T) : null
            return (
              <tr key={r.id}>
                <td className="text-sm text-n-400">
                  <div className="flex flex-col items-start gap-1">{r.no}{r.urgent && <span className="tag tag-danger">{r.needsPostApproval ? '긴급 · 사후승인' : '긴급'}</span>}</div>
                </td>
                <td><div className="flex flex-col"><span>{r.user} <span className="text-[13px] text-n-500">{r.loginId}</span></span><span className="text-[13px] text-n-500">{r.dept}</span></div></td>
                <td>{r.equipmentName} <span className="text-n-500">×{r.qty}</span></td>
                <td>{period(r.start, r.end)}</td>
                <td style={{ color: d?.color }}>{d?.label ?? '-'}</td>
                <td>
                  <div className="flex flex-col items-start gap-1">
                    <span className={RENTAL_TAG[r.status]}>{r.status}</span>
                    {approvalProgress(r) && <span className="text-xs text-n-500">{approvalProgress(r)}</span>}
                  </div>
                </td>
                <td>
                  <div className="flex justify-end gap-1 whitespace-nowrap">
                    {(r.status === '결재중' || r.status === '승인') && (
                      <button className="btn btn-ghost text-[13px] text-n-400" onClick={() => setConfirm({ message: `${r.no} (${r.user}) 대여를 취소합니다.`, run: () => act.mutate({ id: r.id, no: r.no, action: 'cancel' }) })}>취소</button>
                    )}
                    {r.approvals.length > 0 && <button className="btn btn-ghost text-[13px] text-n-400" onClick={() => navigate(`/approvals?doc=${r.id}`)}>문서</button>}
                    {r.status === '결재중' && (
                      <>
                        <button className="btn btn-secondary px-2.5 py-1 text-[13px]" onClick={() => setConfirm({ message: `${r.no} (${r.user}) 신청을 반려합니다.`, run: () => act.mutate({ id: r.id, no: r.no, action: 'reject' }) })}>반려</button>
                        <button
                          className="btn btn-primary px-2.5 py-1 text-[13px]"
                          onClick={() => {
                            const approve = () => act.mutate({ id: r.id, no: r.no, action: 'approve' })
                            // 결재선이 남아 있으면 남은 결재를 생략하는 전결이라 한 번 더 묻는다
                            if (currentStep(r) === undefined) approve()
                            else setConfirm({ message: `${r.no} 결재선이 아직 끝나지 않았습니다. 남은 결재를 생략하고 전결로 승인합니다.`, run: approve })
                          }}
                        >
                          {currentStep(r) === undefined ? '승인' : '전결 승인'}
                        </button>
                      </>
                    )}
                    {r.status === '승인' && tab !== 'history' && <button className="btn btn-primary px-2.5 py-1 text-[13px]" onClick={() => act.mutate({ id: r.id, no: r.no, action: 'checkout' })}>출고 처리</button>}
                    {(r.status === '연체' || (['대여중', '반납신청'].includes(r.status) && r.end < T)) && <button className="btn btn-secondary px-2.5 py-1 text-[13px]" onClick={() => remind.mutate(r.id, { onSuccess: (sent) => showToast(sent ? `${r.user}님에게 반납 독촉 알림을 보냈습니다` : '알림 채널이 설정되지 않아 기록만 남겼습니다') })}>반납 독촉</button>}
                    {['대여중', '반납신청', '연체'].includes(r.status) && <button className="btn btn-primary px-2.5 py-1 text-[13px]" onClick={() => act.mutate({ id: r.id, no: r.no, action: 'return' })}>반납 처리</button>}
                  </div>
                </td>
              </tr>
            )
          })}
        </tbody>
      </TableBox>
      {!isPending && !query.isError && rows.length === 0 && <Empty>처리할 대여가 없습니다.</Empty>}
      <LoadMore query={query} />
      {confirm && <ConfirmDialog message={confirm.message} onConfirm={confirm.run} onClose={() => setConfirm(null)} />}
    </AdminOnly>
  )
}
