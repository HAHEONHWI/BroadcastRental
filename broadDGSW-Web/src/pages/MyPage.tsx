import { CalendarCheck, Heart, SignOut } from '@phosphor-icons/react'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { useNavigate, useSearchParams } from 'react-router'
import { ApiError, api, today } from '../api/client'
import { useEquipmentList, useFavorites, useMyRentals, useRentalMutations } from '../api/queries'
import type { RentalStatus, User } from '../api/types'
import { ensureAuthEpoch, getAuthEpoch } from '../api/http'
import { useApp } from '../auth/AppContext'
import { ErrorLine } from '../components/AuthDialogs'
import { CategoryIcon } from '../components/CategoryIcon'
import { Chips, Empty, EquipmentThumb, LoadMore, PageHeader, QueryFeedback, Tabs } from '../components/ui'
import { approvalProgress } from '../lib/approval'
import { EQUIPMENT_TAG, RENTAL_TAG, addDays, dday, isActive, period } from '../lib/format'
import { useFavoriteToggle } from './EquipmentPage'

type Tab = 'info' | 'rent' | 'fav'
const FILTERS: ('전체' | RentalStatus)[] = ['전체', '결재중', '승인', '대여중', '반납신청', '연체', '반납완료', '반려', '취소']

function Info() {
  const { user, logout } = useApp()
  const { data: rentals = [] } = useMyRentals(user?.id)
  const navigate = useNavigate()
  if (!user) return null
  const fields: [string, string][] = [
    ['이름', user.name],
    ['아이디', user.loginId],
    ['소속', user.departmentName ?? '-'],
    ['세부 직위', user.position ?? '-'],
  ]
  return (
    <div className="grid max-w-[980px] grid-cols-[repeat(auto-fit,minmax(min(100%,300px),1fr))] items-start gap-4">
      <section className="flex flex-col gap-3 rounded-[10px] p-5" style={{ background: 'linear-gradient(150deg,var(--color-accent-900),var(--color-surface) 70%)' }}>
        <span className="grid h-16 w-16 place-items-center rounded-full bg-accent-800 text-[22px] text-[var(--color-accent-200)]">{user.name.slice(0, 1)}</span>
        <div className="flex flex-col gap-0.5">
          <span className="text-xl font-medium">{user.name}</span>
          <span className="text-sm text-n-300">{user.departmentName ?? '-'}{user.position ? ` · ${user.position}` : ''}</span>
        </div>
        <span className="tag tag-outline self-start">{user.role === 'ADMIN' ? '관리자' : '유저'}</span>
        <div className="grid grid-cols-3 gap-2 pt-1.5">
          <div><div className="text-xs text-n-400">대여중</div><div className="text-xl">{rentals.filter((r) => r.status === '대여중' || r.status === '연체').length}</div></div>
          <div><div className="text-xs text-n-400">승인 대기</div><div className="text-xl">{rentals.filter((r) => r.status === '결재중').length}</div></div>
          <div><div className="text-xs text-n-400">연체 이력</div><div className="text-xl">{rentals.filter((r) => r.status === '연체').length}</div></div>
        </div>
      </section>
      <section className="flex flex-col gap-3 rounded-2xl bg-surface p-5">
        <div className="grid grid-cols-[repeat(auto-fit,minmax(min(100%,180px),1fr))] gap-3">
          {fields.map(([k, v]) => (
            <div key={k} className="field"><label>{k}</label><input className="input" value={v} readOnly /></div>
          ))}
        </div>
        <EmailForm current={user.email ?? ''} />
        <span className="text-[13px] text-n-500">이름, 소속, 직위를 바꾸려면 관리자에게 요청하세요.</span>
        <button className="btn btn-secondary self-start" onClick={() => { void logout(); navigate('/') }}>
          <SignOut />
          로그아웃
        </button>
      </section>
      <PasswordForm temporary={user.passwordTemporary} />
    </div>
  )
}

/** 알림 메일을 받을 주소. 비우면 메일을 받지 않는다 */
function EmailForm({ current }: { current: string }) {
  const qc = useQueryClient()
  const { showToast } = useApp()
  const [email, setEmail] = useState(current)
  const save = useMutation({
    mutationFn: api.updateMe,
    onMutate: getAuthEpoch,
    onSuccess: (me, _variables, epoch) => {
      ensureAuthEpoch(epoch)
      if (qc.getQueryData<User | null>(['me'])?.id !== me.id) return
      qc.setQueryData(['me'], me)
      showToast(me.email ? '이메일을 저장했습니다' : '이메일을 지웠습니다 · 알림 메일을 받지 않습니다')
    },
  })
  const submit = (e: FormEvent) => {
    e.preventDefault()
    save.mutate(email.trim())
  }
  return (
    <form className="flex flex-col gap-2" onSubmit={submit}>
      <div className="field">
        <label htmlFor="my-email">이메일 (알림 메일 받는 주소)</label>
        <div className="flex gap-2">
          <input id="my-email" className="input min-w-0 flex-1" type="email" value={email} onChange={(e) => setEmail(e.target.value)} placeholder="비우면 메일 알림을 받지 않습니다" autoComplete="email" />
          <button className="btn btn-secondary" disabled={save.isPending || email.trim() === current}>저장</button>
        </div>
      </div>
      {save.error && <ErrorLine message={save.error instanceof ApiError ? save.error.message : '저장하지 못했습니다.'} />}
    </form>
  )
}

function PasswordForm({ temporary }: { temporary: boolean }) {
  const qc = useQueryClient()
  const { showToast } = useApp()
  const empty = { current: '', next: '', confirm: '' }
  const [form, setForm] = useState(empty)
  const [error, setError] = useState('')
  const change = useMutation({
    mutationFn: api.changePassword,
    onMutate: getAuthEpoch,
    onSuccess: (_data, _variables, epoch) => {
      ensureAuthEpoch(epoch)
      setForm(empty)
      void qc.invalidateQueries({ queryKey: ['me'] })
      showToast('비밀번호를 바꿨습니다 · 다른 기기에서는 로그아웃됩니다')
    },
    onError: (err) => setError(err instanceof ApiError ? err.message : '비밀번호를 바꾸지 못했습니다.'),
  })
  const submit = (e: FormEvent) => {
    e.preventDefault()
    if (form.next.length < 8) return setError('새 비밀번호는 8자 이상으로 입력하세요.')
    if (form.next !== form.confirm) return setError('새 비밀번호가 서로 다릅니다.')
    setError('')
    change.mutate({ currentPassword: form.current, newPassword: form.next })
  }
  const set = (key: keyof typeof empty) => (e: React.ChangeEvent<HTMLInputElement>) => setForm({ ...form, [key]: e.target.value })
  return (
    <form className="flex flex-col gap-3 rounded-2xl bg-surface p-5" onSubmit={submit} aria-label="비밀번호 변경">
      <span className="text-base font-medium">비밀번호 변경</span>
      {temporary && <span className="text-sm text-accent">관리자가 초기화한 임시 비밀번호를 쓰고 있습니다. 새 비밀번호로 바꿔 주세요.</span>}
      <div className="field"><label htmlFor="pw-current">{temporary ? '임시 비밀번호' : '현재 비밀번호'}</label><input id="pw-current" className="input" type="password" value={form.current} onChange={set('current')} autoComplete="current-password" required /></div>
      <div className="field"><label htmlFor="pw-next">새 비밀번호 (8자 이상)</label><input id="pw-next" className="input" type="password" value={form.next} onChange={set('next')} autoComplete="new-password" required /></div>
      <div className="field"><label htmlFor="pw-confirm">새 비밀번호 확인</label><input id="pw-confirm" className="input" type="password" value={form.confirm} onChange={set('confirm')} autoComplete="new-password" required /></div>
      {error && <ErrorLine message={error} />}
      <button className="btn btn-primary self-start" disabled={change.isPending}>비밀번호 바꾸기</button>
    </form>
  )
}

function Rentals() {
  const { user, showToast } = useApp()
  const navigate = useNavigate()
  const [params, setParams] = useSearchParams()
  const filter = FILTERS.find((value) => value === params.get('status')) ?? '전체'
  const query = useMyRentals(user?.id, filter === '전체' ? undefined : filter)
  const { data: rentals = [] } = query
  const { cancel, requestReturn } = useRentalMutations()
  const T = today()
  const due = rentals.filter((r) => (r.status === '대여중' || r.status === '연체') && r.end <= addDays(T, 3))
  const rows = rentals.filter((r) => filter === '전체' || r.status === filter)
  const setFilter = (f: string) => {
    const next = new URLSearchParams(params)
    if (f === '전체') next.delete('status')
    else next.set('status', f)
    setParams(next, { replace: true })
  }
  return (
    <>
      {due.length > 0 && (
        <div className="flex flex-col gap-1.5 rounded-[10px] px-4 py-3.5 shadow-[inset_0_0_0_1px_var(--color-accent-700)]">
          <span className="flex items-center gap-1.5 text-sm text-accent"><CalendarCheck />반납 예정 장비</span>
          {due.map((r) => {
            const d = dday(r.end, T)
            return (
              <div key={r.id} className="flex justify-between gap-2.5 text-[15px]">
                <span>{r.equipmentName} ×{r.qty} <span className="text-[13px] text-n-500">{period(r.start, r.end)}</span></span>
                <span className="font-medium" style={{ color: d.color }}>{d.label}</span>
              </div>
            )
          })}
        </div>
      )}
      <Chips items={FILTERS.map((f) => [f, f])} value={filter} onChange={setFilter} />
      <QueryFeedback query={query} />
      {query.total !== undefined && <span className="text-sm text-n-500">전체 {query.total}건 중 {rentals.length}건 표시</span>}
      <div className="flex flex-col gap-2">
        {rows.map((r) => {
          const d = isActive(r.status) ? dday(r.end, T) : null
          const act =
            r.status === '결재중'
              ? { label: '신청 취소', run: () => cancel.mutate(r.id, { onSuccess: () => showToast('신청을 취소했습니다') }) }
              : r.status === '대여중' || r.status === '연체'
                ? { label: '반납 신청', run: () => requestReturn.mutate(r.id, { onSuccess: () => showToast('반납 신청을 보냈습니다 · 방송실에 장비를 반납하세요') }) }
                : null
          const rejected = r.approvals.find((s) => s.status === 'REJECTED')
          const progress = rejected ? `${rejected.approverName} 반려${rejected.comment ? ` · ${rejected.comment}` : ''}` : approvalProgress(r)
          return (
            <div key={r.id} className="flex flex-wrap items-center gap-3 rounded-2xl bg-surface px-3.5 py-3">
              <span className="grid h-10 w-10 flex-none place-items-center rounded-[10px] bg-n-900 text-n-400">
                <CategoryIcon category={r.category} size={19} />
              </span>
              <div className="flex min-w-0 flex-[1_1_200px] flex-col gap-0.5">
                <span className="flex flex-wrap items-center gap-2 text-[15px]">
                  {r.equipmentName} <span className="text-n-500">×{r.qty}</span>
                  {r.urgent && <span className="tag tag-danger">긴급</span>}
                </span>
                <span className="text-[13px] text-n-500">{r.no} · {period(r.start, r.end)}</span>
                {progress && <span className="text-[13px]" style={{ color: rejected ? 'var(--color-danger)' : 'var(--color-accent)' }}>{progress}</span>}
              </div>
              {d && <span className="min-w-[52px] text-sm" style={{ color: d.color }}>{d.label}</span>}
              <span className={RENTAL_TAG[r.status]}>{r.status}</span>
              {r.approvals.length > 0 && <button className="btn btn-ghost text-sm" onClick={() => navigate(`/approvals?doc=${r.id}`)}>결재 문서</button>}
              {act && <button className="btn btn-secondary text-sm" onClick={act.run}>{act.label}</button>}
            </div>
          )
        })}
        {!query.isPending && !query.isError && rows.length === 0 && <Empty>해당 상태의 대여 내역이 없습니다.</Empty>}
      </div>
      <LoadMore query={query} />
    </>
  )
}

function Favorites() {
  const { user } = useApp()
  const navigate = useNavigate()
  const { data: favs = [] } = useFavorites(user?.id)
  const { data: equipment = [] } = useEquipmentList()
  const fav = useFavoriteToggle()
  const list = equipment.filter((e) => favs.includes(e.id))
  if (!list.length) return <Empty>장비 조회에서 하트를 눌러 관심 장비를 추가하세요.</Empty>
  return (
    <div className="grid grid-cols-[repeat(auto-fill,minmax(min(100%,220px),1fr))] gap-3">
      {list.map((e) => (
        <div key={e.id} className="flex flex-col gap-1 rounded-2xl bg-card p-3 hover:shadow-md">
          <button onClick={() => navigate(`/equipment/${e.id}`)} aria-label={`${e.name} 상세 보기`} className="grid aspect-[1.3/1] cursor-pointer place-items-center overflow-hidden rounded-[10px] border-0 bg-white p-0 text-n-600 hover:text-accent">
            <EquipmentThumb eq={e} />
          </button>
          <div className="flex flex-col gap-1.5 px-1 pt-2.5 pb-0.5">
            <div className="flex items-center justify-between">
              <span className={EQUIPMENT_TAG[e.status]}>{e.status}</span>
              <button className="btn btn-ghost px-1 py-0.5 text-danger" onClick={() => fav.toggle(e.id)} aria-label="관심 해제"><Heart size={16} weight="fill" /></button>
            </div>
            <span className="text-[clamp(17px,1.28vw,17px)] font-bold tracking-[-0.02em]">{e.name}</span>
            <span className="text-[13px] text-n-500">가능 {e.avail} / {e.qty} · {e.location}</span>
            <button className="btn btn-primary mt-1" disabled={e.status !== '대여가능' && e.status !== '대여중'} onClick={() => navigate(`/rent?add=${e.id}`)}>대여신청</button>
          </div>
        </div>
      ))}
    </div>
  )
}

export function MyPage() {
  const { user, ready, openModal } = useApp()
  const [params, setParams] = useSearchParams()
  const tab = (params.get('tab') as Tab) ?? 'info'
  if (!ready) return null
  if (!user) {
    return (
      <>
        <PageHeader title="마이페이지" />
        <div className="flex flex-col items-start gap-3 rounded-2xl bg-surface p-6">
          <span className="text-base">로그인하면 내 대여 내역과 관심 장비를 볼 수 있습니다.</span>
          <button className="btn btn-primary" onClick={() => openModal('login')}>로그인</button>
        </div>
      </>
    )
  }
  return (
    <>
      <PageHeader title="마이페이지" desc="내 정보와 대여 내역, 관심 장비를 관리합니다." />
      <Tabs tabs={[['info', '내 정보'], ['rent', '내 대여 내역'], ['fav', '관심 장비']]} value={tab} onChange={(t) => setParams({ tab: t }, { replace: true })} />
      {tab === 'info' && <Info />}
      {tab === 'rent' && <Rentals />}
      {tab === 'fav' && <Favorites />}
    </>
  )
}
