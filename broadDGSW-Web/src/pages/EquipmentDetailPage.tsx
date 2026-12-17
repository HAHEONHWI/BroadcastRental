import { ArrowLeft, CheckCircle, Heart, NotePencil, ShareNetwork, WarningCircle } from '@phosphor-icons/react'
import { useNavigate, useParams } from 'react-router'
import { today } from '../api/client'
import { useEquipment, useSchedule } from '../api/queries'
import { useApp } from '../auth/AppContext'
import { EquipmentThumb, QueryFeedback } from '../components/ui'
import { EQUIPMENT_TAG, dot } from '../lib/format'
import { DAY_BG, LEGEND, dayState, nextDays } from '../lib/schedule'
import { useIsMobile } from '../lib/useMediaQuery'
import { useFavoriteToggle } from './EquipmentPage'

export function EquipmentDetailPage() {
  const id = Number(useParams().id)
  const navigate = useNavigate()
  const isMobile = useIsMobile()
  const { user, openModal, showToast } = useApp()
  const fav = useFavoriteToggle()
  const query = useEquipment(id)
  const { data: eq } = query
  const days = nextDays(today(), 14)
  const scheduleQuery = useSchedule(days[0].date, days.length, id)
  const { data: schedule } = scheduleQuery

  if (!Number.isInteger(id)) return <p className="text-n-500">장비를 찾을 수 없습니다.</p>
  if (!eq || query.isError) return <QueryFeedback query={query} />

  const booked = schedule?.booked.get(eq.id) ?? []
  const rentable = eq.status === '대여가능' || eq.status === '대여중'
  const on = fav.isFav(eq.id)
  const info: [string, string][] = [
    ['자산번호', eq.assetNo],
    ['제조사', eq.maker],
    ['모델 · 사양', eq.model],
    ['분류', eq.category],
    ['보관장소', eq.location],
    ['취득일', eq.acquiredAt ? dot(eq.acquiredAt) : '-'],
  ]
  const rent = () => (user ? navigate(`/rent?add=${eq.id}`) : openModal('login'))

  return (
    <>
      <button className="btn btn-ghost -mt-2 self-start" onClick={() => navigate(-1)}>
        <ArrowLeft />
        목록으로
      </button>
      <div className="grid grid-cols-[repeat(auto-fit,minmax(min(100%,340px),1fr))] items-start gap-5">
        <div className="flex flex-col gap-2.5">
          <div className="grid aspect-[4/3] place-items-center overflow-hidden rounded-[20px] bg-white text-n-600 shadow-[inset_0_0_0_1px_var(--color-neutral-800)]">
            <EquipmentThumb eq={eq} iconSize={96} />
          </div>
          <span className="text-xs text-n-500">장비 사진 · {eq.assetNo}</span>
        </div>
        <div className="flex flex-col gap-4">
          <div className="flex flex-col gap-1.5">
            <div className="flex items-center gap-1.5">
              <span className={EQUIPMENT_TAG[eq.status]}>{eq.status}</span>
              <span className="tag tag-neutral">{eq.category}</span>
            </div>
            <h2 className="m-0 text-[clamp(26px,2.88vw,37px)] font-bold">{eq.name}</h2>
            <span className="text-sm text-n-400">{eq.model} · {eq.assetNo}</span>
          </div>
          <div className="grid grid-cols-3 gap-2">
            {[['총 수량', eq.qty, 'var(--color-text)'], ['대여 가능', eq.avail, 'var(--color-accent)'], ['대여중', eq.rented, 'var(--color-text)']].map(([k, v, c]) => (
              <div key={k as string} className="rounded-2xl bg-surface p-3">
                <div className="text-xs text-n-500">{k}</div>
                <div className="text-[22px] font-medium" style={{ color: c as string }}>{v}</div>
              </div>
            ))}
          </div>
          <div className="flex items-center gap-2.5 rounded-[10px] px-3.5 py-3" style={{ boxShadow: `inset 0 0 0 1px ${rentable ? 'var(--color-accent-700)' : 'var(--color-neutral-700)'}` }}>
            {rentable ? <CheckCircle size={20} color="var(--color-accent)" /> : <WarningCircle size={20} color="var(--color-neutral-500)" />}
            <div className="flex flex-1 flex-col">
              <span className="text-[15px]">{eq.avail > 0 ? `지금 ${eq.avail}대 대여 가능` : rentable ? '현재 모두 대여 중입니다' : '지금은 대여할 수 없습니다'}</span>
              <span className="text-[13px] text-n-400">{rentable ? '대여신청에서 기간을 선택하고 가능한 수량을 확인하세요.' : `현재 상태: ${eq.status}`}</span>
            </div>
          </div>
          <div className="flex flex-col">
            {info.map(([k, v]) => (
              <div key={k} className="grid grid-cols-[96px_1fr] gap-3 py-2 text-[15px] shadow-[inset_0_-1px_0_var(--color-divider)]">
                <span className="text-sm text-n-500">{k}</span>
                <span>{v}</span>
              </div>
            ))}
          </div>
          {!isMobile && (
            <div className="flex flex-wrap gap-2">
              <button className="btn btn-primary px-4 py-2.5" onClick={rent} disabled={!rentable}>
                <NotePencil />
                이 장비 대여신청
              </button>
              <button className="btn btn-secondary px-3.5 py-2.5" onClick={() => fav.toggle(eq.id)} aria-pressed={on}>
                <Heart weight={on ? 'fill' : 'regular'} color={on ? 'var(--color-danger)' : undefined} />
                관심 장비
              </button>
            </div>
          )}
        </div>
      </div>
      <section className="flex flex-col gap-2.5 rounded-2xl bg-surface p-[18px]">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h4 className="m-0 text-[clamp(18px,1.36vw,18px)] font-bold">대여 가능 일정</h4>
          <div className="flex flex-wrap gap-3 text-xs text-n-400">
            {LEGEND.map(([k, label]) => (
              <span key={k} className="flex items-center gap-[5px]">
                <span className="h-2.5 w-2.5 rounded-sm" style={{ background: DAY_BG[k], boxShadow: 'inset 0 0 0 1px var(--color-neutral-800)' }} />
                {label}
              </span>
            ))}
          </div>
        </div>
        <QueryFeedback query={scheduleQuery} />
        {!scheduleQuery.isPending && !scheduleQuery.isError && <div className="grid grid-cols-7 gap-1">
          {days.map((d, i) => {
            const { state, booked: count } = dayState(eq, booked[i] ?? 0, d)
            const full = state === 'full'
            return (
              <div key={d.date} title={`${d.date} · 예약 ${count}/${eq.qty}`} className="flex min-h-[54px] flex-col gap-0.5 rounded-md px-1.5 py-2" style={{ background: DAY_BG[state], color: full ? '#fff' : undefined }}>
                <span className="text-xs" style={{ color: full ? '#fff' : d.weekend ? 'var(--color-neutral-600)' : 'var(--color-neutral-500)' }}>{d.dow}</span>
                <span className="text-base">{d.d}</span>
                {count > 0 && <span className="text-[11px]">{count}/{eq.qty}대</span>}
              </div>
            )
          })}
        </div>}
      </section>
      {isMobile && (
        <div className="fixed inset-x-0 bottom-0 z-[46] flex gap-2 bg-white px-4 pt-2.5 pb-[calc(10px+env(safe-area-inset-bottom))] shadow-[0_-1px_0_var(--color-neutral-800)]">
          <button
            className="btn btn-secondary btn-icon h-12 w-12 rounded-xl"
            aria-label="공유"
            onClick={async () => {
              try {
                await navigator.clipboard.writeText(window.location.href)
                showToast('링크를 복사했어요')
              } catch {
                showToast('링크를 복사하지 못했어요')
              }
            }}
          >
            <ShareNetwork size={20} />
          </button>
          <button className="btn btn-primary h-12 flex-1 rounded-xl text-base" onClick={rent} disabled={!rentable}>
            대여신청
          </button>
        </div>
      )}
    </>
  )
}
