import { ArrowLeft, ArrowRight, Check, CheckCircle, Circle, Lightning, MagnifyingGlass, Minus, NotePencil, PaperPlaneTilt, Plus, RadioButton, WarningCircle, X } from '@phosphor-icons/react'
import { useEffect, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router'
import { ApiError, today } from '../api/client'
import { useEquipmentList, useRentalMutations } from '../api/queries'
import type { Rental, RentType } from '../api/types'
import { useApp } from '../auth/AppContext'
import { CategoryIcon } from '../components/CategoryIcon'
import { PageHeader } from '../components/ui'
import { addDays, diffDays, dot, shortDot } from '../lib/format'

const RENT_TYPES: Record<RentType, { label: string; desc: string; max: number; startOffset: number; lastStartOffset: number; icon: typeof NotePencil; color: string }> = {
  일반: { label: '일반대여', desc: '내일부터 최대 14일 · 관리자 승인 후 수령', max: 14, startOffset: 1, lastStartOffset: 60, icon: NotePencil, color: 'var(--color-accent)' },
  긴급: { label: '긴급대여', desc: '오늘·내일, 최대 3일 · 바로 수령하고 사후 승인', max: 3, startOffset: 0, lastStartOffset: 1, icon: Lightning, color: 'var(--color-danger)' },
}

const STEPS = ['장비 선택', '신청서 작성', '신청서 확인', '완료']

interface CartItem {
  id: number
  qty: number
}

export function RentPage() {
  const { user, ready, openModal } = useApp()
  const navigate = useNavigate()
  const [params, setParams] = useSearchParams()
  const { data: equipment = [] } = useEquipmentList()
  const { create } = useRentalMutations()
  const T = today()

  const [type, setType] = useState<RentType>('일반')
  const [step, setStep] = useState(1)
  const [cart, setCart] = useState<CartItem[]>([])
  const [q, setQ] = useState('')
  const [form, setForm] = useState({ start: addDays(T, 1), end: addDays(T, 3), purpose: '', urgent: '', note: '' })
  const [error, setError] = useState('')
  const [done, setDone] = useState<Rental | null>(null)

  // 장비 상세에서 "이 장비 대여신청"으로 들어오면 장바구니에 담아 둔다
  useEffect(() => {
    const add = Number(params.get('add'))
    if (!add || !equipment.length) return
    const eq = equipment.find((e) => e.id === add)
    if (eq && eq.avail > 0) setCart((c) => (c.some((x) => x.id === add) ? c : [...c, { id: add, qty: 1 }]))
    params.delete('add')
    setParams(params, { replace: true })
  }, [params, setParams, equipment])

  if (!ready) return null
  if (!user) {
    return (
      <>
        <PageHeader title="대여요청" desc="장비를 선택하고 신청서를 작성해 관리자 승인을 요청합니다." />
        <div className="flex flex-col items-start gap-3 rounded-2xl bg-surface p-6">
          <span className="text-base">대여를 신청하려면 로그인하세요.</span>
          <button className="btn btn-primary" onClick={() => openModal('login')}>로그인</button>
        </div>
      </>
    )
  }

  const RT = RENT_TYPES[type]
  const minStart = addDays(T, RT.startOffset)
  const maxStart = addDays(T, RT.lastStartOffset)
  const days = diffDays(form.start, form.end) + 1
  const cartV = cart.map((c) => ({ ...c, eq: equipment.find((e) => e.id === c.id)! })).filter((c) => c.eq)
  const cartQty = cart.reduce((s, c) => s + c.qty, 0)
  const avail = equipment.filter((e) => e.status === '대여가능' && e.avail > 0 && (!q.trim() || e.name.toLowerCase().includes(q.trim().toLowerCase())))

  const chooseType = (t: RentType) => {
    setType(t)
    const start = addDays(T, RENT_TYPES[t].startOffset)
    setForm((f) => ({ ...f, start, end: addDays(start, Math.min(2, RENT_TYPES[t].max - 1)) }))
  }
  const toggle = (id: number) => setCart((c) => (c.some((x) => x.id === id) ? c.filter((x) => x.id !== id) : [...c, { id, qty: 1 }]))
  const changeQty = (id: number, delta: number, max: number) =>
    setCart((c) => c.map((x) => (x.id === id ? { ...x, qty: Math.min(max, Math.max(1, x.qty + delta)) } : x)))
  const set = (key: keyof typeof form) => (e: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement>) => setForm({ ...form, [key]: e.target.value })

  const validate = () => {
    if (form.start < minStart || form.start > maxStart) return `${RT.label} 시작일은 ${dot(minStart)}부터 ${dot(maxStart)} 사이여야 합니다.`
    if (form.end < form.start) return '반납 예정일이 시작일보다 빠릅니다.'
    if (days > RT.max) return `${RT.label}는 최대 ${RT.max}일까지 빌릴 수 있습니다.`
    if (!form.purpose.trim()) return '사용 목적을 입력하세요.'
    if (type === '긴급' && !form.urgent.trim()) return '긴급 사유를 입력하세요.'
    return ''
  }

  const next = async () => {
    setError('')
    if (step === 2) {
      const msg = validate()
      if (msg) return setError(msg)
    }
    if (step === 3) {
      try {
        const created = await create.mutateAsync({
          type,
          items: cart.map((c) => ({ equipmentId: c.id, qty: c.qty })),
          start: form.start,
          end: form.end,
          purpose: form.purpose.trim(),
          urgentReason: type === '긴급' ? form.urgent.trim() : undefined,
          note: form.note.trim() || undefined,
        })
        setDone(created)
      } catch (err) {
        return setError(err instanceof ApiError ? err.message : '신청에 실패했습니다.')
      }
    }
    setStep(step + 1)
    window.scrollTo(0, 0)
  }
  const back = () => {
    setError('')
    setStep(step - 1)
  }
  const restart = () => {
    setCart([])
    setForm({ start: addDays(T, 1), end: addDays(T, 3), purpose: '', urgent: '', note: '' })
    setType('일반')
    setDone(null)
    setStep(1)
  }

  const summary: [string, string][] = [
    ['신청자', `${user.name} (${user.loginId})`],
    ['소속', `${user.departmentName ?? '-'}${user.position ? ` · ${user.position}` : ''}`],
    ['대여 구분', RT.label],
    ['장비 · 수량', cartV.map((c) => `${c.eq.name} ×${c.qty}`).join(', ')],
    ['대여 기간', `${dot(form.start)} – ${dot(form.end)} (${days}일)`],
    ['사용 목적', form.purpose],
    ...(type === '긴급' ? ([['긴급 사유', form.urgent]] as [string, string][]) : []),
    ...(form.note.trim() ? ([['비고', form.note]] as [string, string][]) : []),
  ]

  return (
    <>
      <PageHeader title="대여요청" desc="장비를 선택하고 신청서를 작성해 관리자 승인을 요청합니다." />

      {step === 1 && (
        <div role="radiogroup" aria-label="대여 구분" className="grid max-w-[880px] grid-cols-[repeat(auto-fit,minmax(min(100%,280px),1fr))] gap-3">
          {(Object.keys(RENT_TYPES) as RentType[]).map((k) => {
            const t = RENT_TYPES[k]
            const on = k === type
            return (
              <button key={k} role="radio" aria-checked={on} onClick={() => chooseType(k)} className="flex cursor-pointer items-start gap-3.5 rounded-2xl px-5 py-[18px] text-left font-[inherit] text-ink hover:shadow-md" style={{ border: `1.5px solid ${on ? t.color : 'var(--color-neutral-800)'}`, background: on ? (k === '일반' ? 'var(--color-accent-900)' : '#fdf3f3') : '#fff' }}>
                <span className="grid h-11 w-11 flex-none place-items-center rounded-xl bg-white shadow-[inset_0_0_0_1px_var(--color-neutral-800)]" style={{ color: t.color }}>
                  <t.icon size={22} />
                </span>
                <span className="flex flex-1 flex-col gap-1">
                  <span className="text-[clamp(17px,1.28vw,17px)] font-bold tracking-[-0.02em]">{t.label}</span>
                  <span className="text-sm text-n-400">{t.desc}</span>
                </span>
                {on ? <RadioButton size={22} weight="fill" color={t.color} /> : <Circle size={22} color="var(--color-neutral-600)" />}
              </button>
            )
          })}
        </div>
      )}

      <ol className="-mt-2 m-0 flex list-none flex-wrap items-center gap-1.5 p-0" aria-label="진행 단계">
        {STEPS.map((label, i) => {
          const n = i + 1
          const state = n < step ? 'done' : n === step ? 'current' : 'todo'
          return (
            <li key={label} className="flex items-center gap-2" aria-current={state === 'current' ? 'step' : undefined}>
              <span className="grid h-[26px] w-[26px] place-items-center rounded-full text-[13px]" style={{ border: `1px solid ${state === 'todo' ? 'var(--color-neutral-700)' : 'var(--color-accent)'}`, background: state === 'current' ? 'var(--color-accent)' : '#fff', color: state === 'current' ? '#fff' : state === 'done' ? 'var(--color-accent)' : 'var(--color-neutral-500)' }}>
                {state === 'done' ? <Check /> : n}
              </span>
              <span className="text-sm" style={{ color: state === 'todo' ? 'var(--color-neutral-500)' : 'var(--color-text)' }}>{label}</span>
              {n < STEPS.length && <span className="h-px w-[clamp(12px,2.4vw,32px)] bg-n-700" />}
            </li>
          )
        })}
      </ol>

      {step === 1 && (
        <div className="grid grid-cols-[minmax(0,2fr)_minmax(280px,1fr)] items-start gap-4 max-[899px]:grid-cols-1">
          <section className="flex min-w-0 flex-col gap-2">
            <div className="relative">
              <MagnifyingGlass size={18} className="pointer-events-none absolute top-1/2 left-3.5 -translate-y-1/2" />
              <input className="input input-soft pl-10 text-base" value={q} onChange={(e) => setQ(e.target.value)} placeholder="대여 가능한 장비 검색" aria-label="대여 가능한 장비 검색" />
            </div>
            {avail.map((e) => {
              const sel = cart.some((c) => c.id === e.id)
              return (
                <div key={e.id} className="flex items-center gap-3 rounded-2xl bg-surface px-3 py-2.5" style={{ boxShadow: `inset 0 0 0 1px ${sel ? 'var(--color-accent)' : 'transparent'}` }}>
                  <span className="grid h-10 w-10 flex-none place-items-center rounded-[10px] bg-n-900 text-n-400">
                    <CategoryIcon category={e.category} size={19} />
                  </span>
                  <div className="flex min-w-0 flex-1 flex-col">
                    <span className="text-[15px]">{e.name}</span>
                    <span className="text-[13px] text-n-500">{e.location} · 가능 {e.avail}대</span>
                  </div>
                  <button className={`btn flex-none ${sel ? 'btn-secondary' : 'btn-primary'}`} onClick={() => toggle(e.id)}>
                    {sel ? <Check /> : <Plus />}
                    {sel ? '선택됨' : '담기'}
                  </button>
                </div>
              )
            })}
          </section>
          <aside className="sticky top-[86px] flex flex-col gap-2.5 rounded-2xl bg-surface p-4 shadow-[0_0_0_1px_#eceef2] max-[899px]:static">
            <div className="flex items-center justify-between">
              <h4 className="m-0 text-[clamp(18px,1.36vw,18px)] font-bold">선택한 장비</h4>
              <span className="text-[13px] text-n-500">{cart.length}종 · {cartQty}대</span>
            </div>
            {cartV.map((c) => (
              <div key={c.id} className="flex items-center gap-2 py-2 shadow-[inset_0_-1px_0_var(--color-divider)]">
                <div className="flex min-w-0 flex-1 flex-col">
                  <span className="text-sm">{c.eq.name}</span>
                  <span className="text-xs text-n-500">최대 {c.eq.avail}대</span>
                </div>
                <div className="flex items-center rounded-[10px] border border-solid border-divider">
                  <button className="btn btn-ghost px-1.5 py-1 text-ink" onClick={() => changeQty(c.id, -1, c.eq.avail)} aria-label="감소"><Minus /></button>
                  <span className="min-w-[22px] text-center text-sm">{c.qty}</span>
                  <button className="btn btn-ghost px-1.5 py-1 text-ink" onClick={() => changeQty(c.id, 1, c.eq.avail)} aria-label="증가"><Plus /></button>
                </div>
                <button className="btn btn-ghost text-n-500" onClick={() => toggle(c.id)} aria-label="삭제"><X /></button>
              </div>
            ))}
            {cart.length === 0 && <p className="m-0 py-[18px] text-center text-sm text-n-500">왼쪽 목록에서 대여할 장비를 선택하세요.</p>}
            <button className="btn btn-primary mt-2 w-full p-2.5" onClick={next} disabled={!cart.length}>
              신청서 작성
              <ArrowRight />
            </button>
          </aside>
        </div>
      )}

      {step === 2 && (
        <section className="flex max-w-[880px] flex-col gap-4 rounded-2xl bg-surface p-[clamp(16px,1.92vw,19px)]">
          <h4 className="m-0 text-[clamp(19px,1.6vw,19px)] font-bold">대여신청서 작성</h4>
          <div className="grid grid-cols-[repeat(auto-fit,minmax(min(100%,220px),1fr))] gap-3">
            <div className="field"><label>신청자</label><input className="input" value={`${user.name} (${user.loginId})`} readOnly /></div>
            <div className="field"><label>소속</label><input className="input" value={user.departmentName ?? '-'} readOnly /></div>
          </div>
          <div className="field">
            <label>장비 · 수량</label>
            <div className="flex flex-col rounded-[10px] border border-solid border-divider px-3 py-1">
              {cartV.map((c) => (
                <div key={c.id} className="flex justify-between gap-2.5 py-[7px] text-[15px]">
                  <span className="flex items-center gap-2"><CategoryIcon category={c.eq.category} color="var(--color-neutral-500)" />{c.eq.name}</span>
                  <span className="text-n-300">{c.qty}대</span>
                </div>
              ))}
            </div>
          </div>
          <div className="grid grid-cols-[repeat(auto-fit,minmax(min(100%,220px),1fr))] gap-3">
            <div className="field"><label htmlFor="rf-start">대여 시작일</label><input id="rf-start" className="input" type="date" value={form.start} min={minStart} max={maxStart} onChange={set('start')} /></div>
            <div className="field"><label htmlFor="rf-end">반납 예정일</label><input id="rf-end" className="input" type="date" value={form.end} min={form.start} onChange={set('end')} /></div>
          </div>
          <span className="-mt-2 text-[13px] text-accent">{RT.label} · 대여 기간 {Math.max(days, 0)}일 / 최대 {RT.max}일</span>
          {type === '긴급' && (
            <div className="field"><label htmlFor="rf-urgent">긴급 사유 *</label><input id="rf-urgent" className="input" value={form.urgent} onChange={set('urgent')} placeholder="예: 아침 방송 카메라 고장으로 오늘 촬영 대체 장비 필요" /></div>
          )}
          <div className="field"><label htmlFor="rf-purpose">사용 목적 *</label><input id="rf-purpose" className="input" value={form.purpose} onChange={set('purpose')} placeholder="예: 10월 학교 홍보 영상 야외 촬영" /></div>
          <div className="field"><label htmlFor="rf-note">비고</label><textarea id="rf-note" className="input" value={form.note} onChange={set('note')} placeholder="수령 희망 시간, 배터리·메모리카드 추가 요청 등" /></div>
          {error && <div className="flex items-center gap-2 text-sm text-accent"><WarningCircle />{error}</div>}
          <div className="flex flex-wrap justify-end gap-2">
            <button className="btn btn-ghost mr-auto" onClick={back}><ArrowLeft />장비 선택</button>
            <button className="btn btn-primary" onClick={next}>신청서 확인<ArrowRight /></button>
          </div>
        </section>
      )}

      {step === 3 && (
        <section className="flex max-w-[880px] flex-col gap-[18px] rounded-2xl bg-surface p-[clamp(16px,2.08vw,22px)] shadow-[0_0_0_1px_#eceef2]">
          <div className="flex flex-col gap-1">
            <span className="text-xs tracking-[0.06em]" style={{ color: RT.color }}>{type === '긴급' ? '긴급대여 · 사용 후 승인' : '대여 신청 · 관리자 승인 필요'}</span>
            <h3 className="m-0 text-[22px]">장비 대여 신청서</h3>
            <span className="text-[13px] text-n-500">작성일 {dot(T)}</span>
          </div>
          <div className="grid grid-cols-[repeat(auto-fit,minmax(min(100%,300px),1fr))] border-t border-solid border-n-700">
            {summary.map(([k, v]) => (
              <div key={k} className="grid grid-cols-[100px_1fr] border-b border-solid border-n-800 text-[15px]">
                <span className="bg-n-900 px-3 py-2.5 text-sm text-n-400">{k}</span>
                <span className="px-3 py-2.5">{v}</span>
              </div>
            ))}
          </div>
          {type === '긴급' && (
            <div className="flex items-center gap-2.5 rounded-xl bg-[#fdf3f3] px-3.5 py-3 text-sm text-[#8f2a2a]">
              <Lightning size={18} color="var(--color-danger)" />
              긴급대여는 방송실에서 바로 수령하고, 관리자 승인은 사용 후에 진행됩니다.
            </div>
          )}
          {error && <div className="flex items-center gap-2 text-sm text-accent"><WarningCircle />{error}</div>}
          <div className="flex flex-wrap justify-end gap-2">
            <button className="btn btn-ghost mr-auto" onClick={back}><ArrowLeft />신청서 수정</button>
            <button className="btn btn-primary px-4 py-2.5" onClick={next} disabled={create.isPending}>
              {type === '긴급' ? <Lightning /> : <PaperPlaneTilt />}
              {type === '긴급' ? '긴급대여 신청' : '대여 신청'}
            </button>
          </div>
        </section>
      )}

      {step === 4 && done && (
        <section className="flex max-w-[640px] flex-col gap-3.5 rounded-[10px] p-[clamp(20px,2.4vw,26px)]" style={{ background: 'linear-gradient(140deg,var(--color-accent-900),var(--color-surface) 65%)' }}>
          <span className="grid h-11 w-11 place-items-center rounded-full border border-solid border-accent text-accent"><CheckCircle size={22} /></span>
          <h3 className="m-0 text-2xl">{done.urgent ? '긴급대여가 접수되었습니다' : '대여신청이 접수되었습니다'}</h3>
          <p className="m-0 text-[15px] text-n-300">
            {done.urgent ? '방송실에서 바로 장비를 수령할 수 있습니다. 관리자 승인은 사용 후에 진행됩니다.' : '관리자가 승인하면 알림을 보내 드립니다. 승인 후 방송실에서 장비를 수령하세요.'}
          </p>
          <div className="flex flex-col text-[15px]">
            <div className="grid grid-cols-[96px_1fr] py-2"><span className="text-sm text-n-500">신청번호</span><span>{done.no}</span></div>
            <div className="grid grid-cols-[96px_1fr] py-2"><span className="text-sm text-n-500">대여 기간</span><span>{shortDot(done.start)} – {shortDot(done.end)}</span></div>
            <div className="grid grid-cols-[96px_1fr] py-2"><span className="text-sm text-n-500">상태</span><span>{done.status}</span></div>
          </div>
          <div className="flex flex-wrap gap-2">
            <button className="btn btn-primary" onClick={() => navigate('/my?tab=rent')}>나의 대여로 이동</button>
            <button className="btn btn-secondary" onClick={restart}>새 신청서</button>
          </div>
        </section>
      )}
    </>
  )
}
