import { ArrowLeft, Check, X } from '@phosphor-icons/react'
import { useState } from 'react'
import { useSearchParams } from 'react-router'
import { ApiError } from '../api/client'
import { useApprovalBox, useApprovalCount, useApprovalDocument, useDecideApproval } from '../api/queries'
import type { AdminReservation, ApprovalBox } from '../api/types'
import { useApp } from '../auth/AppContext'
import { ApprovalDocument } from '../components/ApprovalDocument'
import { Empty, LoadMore, PageHeader, QueryFeedback, Tabs } from '../components/ui'
import { approvalProgress, currentStep, docComments, docEntries, docFields } from '../lib/approval'
import { period, RENTAL_TAG, shortDot } from '../lib/format'

const BOXES: Record<ApprovalBox, { label: string; empty: string }> = {
  PENDING: { label: '결재 대기', empty: '지금 결재할 문서가 없습니다.' },
  UPCOMING: { label: '결재 예정', empty: '앞 단계 결재를 기다리는 문서가 없습니다.' },
  DONE: { label: '결재 완료', empty: '결재한 문서가 없습니다.' },
}

const MY_MARK = { APPROVED: '승인', REJECTED: '반려', SKIPPED: '생략', PENDING: '' }

/** 결재선에 든 문서를 결재하는 화면. 신청자도 ?doc= 로 자기 신청서의 결재 현황을 본다 */
export function ApprovalsPage() {
  const { user, ready, openModal } = useApp()
  const [params, setParams] = useSearchParams()
  const docId = Number(params.get('doc')) || undefined
  if (!ready) return null
  if (!user) {
    return (
      <>
        <PageHeader title="결재함" />
        <div className="flex flex-col items-start gap-3 rounded-2xl bg-surface p-6">
          <span className="text-base">결재할 문서를 보려면 로그인하세요.</span>
          <button className="btn btn-primary" onClick={() => openModal('login')}>로그인</button>
        </div>
      </>
    )
  }
  const box = (params.get('box') as ApprovalBox) in BOXES ? (params.get('box') as ApprovalBox) : 'PENDING'
  const open = (id: number) => setParams({ box, doc: String(id) })
  const close = () => setParams({ box }, { replace: true })
  return (
    <>
      <PageHeader title="결재함" desc="결재선에 지정된 장비 대여 신청서를 차례대로 결재합니다. 마지막 결재 뒤에 방송실이 최종 승인합니다." />
      {docId ? <DocumentView id={docId} userId={user.id} onBack={close} /> : <BoxList box={box} userId={user.id} onBox={(b) => setParams({ box: b }, { replace: true })} onOpen={open} />}
    </>
  )
}

function BoxList({ box, userId, onBox, onOpen }: { box: ApprovalBox; userId: number; onBox: (b: ApprovalBox) => void; onOpen: (id: number) => void }) {
  const query = useApprovalBox(userId, box)
  const { data: count } = useApprovalCount(userId)
  const rows = query.data ?? []
  return (
    <>
      <Tabs tabs={(Object.keys(BOXES) as ApprovalBox[]).map((b) => [b, BOXES[b].label, b === 'PENDING' ? count : undefined])} value={box} onChange={onBox} />
      <QueryFeedback query={query} />
      <div className="flex flex-col gap-2">
        {rows.map((r) => <BoxRow key={r.id} doc={r} userId={userId} done={box === 'DONE'} onOpen={() => onOpen(r.id)} />)}
        {!query.isPending && !query.isError && rows.length === 0 && <Empty>{BOXES[box].empty}</Empty>}
      </div>
      <LoadMore query={query} />
    </>
  )
}

function BoxRow({ doc, userId, done, onOpen }: { doc: AdminReservation; userId: number; done: boolean; onOpen: () => void }) {
  const mine = doc.approvals.find((s) => s.approverId === userId)
  return (
    <button onClick={onOpen} className="flex w-full cursor-pointer flex-wrap items-center gap-3 rounded-2xl border-0 bg-surface px-4 py-3 text-left font-[inherit] text-ink hover:shadow-md" aria-label={`${doc.no} ${doc.user} 신청서 열기`}>
      <div className="flex min-w-0 flex-[1_1_220px] flex-col gap-0.5">
        <span className="flex flex-wrap items-center gap-2 text-[15px]">
          {doc.equipmentName} <span className="text-n-500">×{doc.qty}</span>
        </span>
        <span className="text-[13px] text-n-500">{doc.no} · {doc.user} · {doc.dept}</span>
      </div>
      <div className="flex flex-col items-end gap-0.5 text-[13px] text-n-500">
        <span>대여 {period(doc.start, doc.end)}</span>
        <span>기안 {shortDot(doc.createdAt)}</span>
      </div>
      {done && mine ? (
        <span className={mine.status === 'REJECTED' ? 'tag tag-danger' : 'tag tag-accent'}>내 결재 {MY_MARK[mine.status]}</span>
      ) : (
        <span className={RENTAL_TAG[doc.status]}>{approvalProgress(doc) ?? doc.status}</span>
      )}
    </button>
  )
}

function DocumentView({ id, userId, onBack }: { id: number; userId: number; onBack: () => void }) {
  const query = useApprovalDocument(userId, id)
  const doc = query.data
  return (
    <>
      <button className="btn btn-ghost self-start" onClick={onBack}><ArrowLeft />결재함으로</button>
      <QueryFeedback query={query} />
      {doc && (
        <div className="max-w-[920px]">
          <ApprovalDocument
            no={doc.no}
            status={doc.status}
            entries={docEntries(doc)}
            fields={docFields(doc)}
            comments={docComments(doc)}
            footer={doc.approvals.find((s) => s.step === currentStep(doc))?.approverId === userId && <Decision id={id} onDone={onBack} />}
          />
        </div>
      )}
    </>
  )
}

/** 지금 내 차례일 때만 보인다. 반려는 사유가 필요하다 */
function Decision({ id, onDone }: { id: number; onDone: () => void }) {
  const { showToast } = useApp()
  const decide = useDecideApproval()
  const [comment, setComment] = useState('')
  const [error, setError] = useState('')
  const run = (approve: boolean) => {
    setError('')
    if (!approve && !comment.trim()) return setError('반려 사유를 입력하세요.')
    decide.mutate({ id, approve, comment: comment.trim() || undefined }, {
      onSuccess: () => {
        showToast(approve ? '결재했습니다' : '반려했습니다')
        onDone()
      },
      onError: (err) => setError(err instanceof ApiError ? err.message : '처리하지 못했습니다.'),
    })
  }
  return (
    <section aria-label="결재하기" className="flex flex-col gap-2.5 rounded-[10px] bg-surface p-3">
      <div className="field">
        <label htmlFor="ap-comment">결재 의견 <span className="text-n-500">(반려 시 필수)</span></label>
        <textarea id="ap-comment" className="input" maxLength={200} value={comment} onChange={(e) => setComment(e.target.value)} placeholder="예: 촬영 일정 확인했습니다" />
      </div>
      {error && <div role="alert" className="text-sm text-danger">{error}</div>}
      <div className="flex flex-wrap justify-end gap-2">
        <button className="btn btn-secondary" disabled={decide.isPending} onClick={() => run(false)}><X />반려</button>
        <button className="btn btn-primary" disabled={decide.isPending} onClick={() => run(true)}><Check />승인</button>
      </div>
    </section>
  )
}
