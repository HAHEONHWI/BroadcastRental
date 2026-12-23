import { ArrowCounterClockwise, CaretRight, Heart, ListBullets, MagnifyingGlass, MapPin, SquaresFour } from '@phosphor-icons/react'
import { useMemo, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router'
import { today } from '../api/client'
import { useCategories, useEquipmentList, useFavorites, useLocations, useSchedule, useToggleFavorite } from '../api/queries'
import type { Equipment, EquipmentStatus } from '../api/types'
import { useApp } from '../auth/AppContext'
import { CategoryIcon } from '../components/CategoryIcon'
import { Empty, EquipmentThumb, PageHeader, QueryFeedback, Tabs } from '../components/ui'
import { EQUIPMENT_TAG } from '../lib/format'
import { DAY_BG, LEGEND, dayState, nextDays } from '../lib/schedule'
import { useIsMobile } from '../lib/useMediaQuery'

const STATUSES: EquipmentStatus[] = ['대여가능', '대여중', '수리중', '사용불가', '폐기']

/** 하트 버튼: 로그인하지 않았으면 로그인 창을 연다 */
export function useFavoriteToggle() {
  const { user, openModal } = useApp()
  const { data: favs = [] } = useFavorites(user?.id)
  const toggle = useToggleFavorite(user?.id)
  const isFav = (id: number) => !!user && favs.includes(id)
  return {
    isFav,
    toggle: (id: number) => (user ? toggle.mutate({ id, on: isFav(id) }) : openModal('login')),
  }
}

function FavButton({ id, size = 16 }: { id: number; size?: number }) {
  const fav = useFavoriteToggle()
  const on = fav.isFav(id)
  return (
    <button className="btn btn-ghost px-1 py-0.5" onClick={() => fav.toggle(id)} aria-label={on ? '관심 장비 해제' : '관심 장비 추가'} aria-pressed={on} style={{ color: on ? 'var(--color-danger)' : 'var(--color-neutral-500)' }}>
      <Heart size={size} weight={on ? 'fill' : 'regular'} />
    </button>
  )
}

function useFiltered(list: Equipment[]) {
  const [params, setParams] = useSearchParams()
  const f = { q: params.get('q') ?? '', cat: params.get('cat') ?? '전체', loc: params.get('loc') ?? '전체', status: params.get('status') ?? '전체' }
  const set = (key: keyof typeof f, value: string) => {
    const next = new URLSearchParams(params)
    if (!value || value === '전체') next.delete(key)
    else next.set(key, value)
    setParams(next, { replace: true })
  }
  const q = f.q.trim().toLowerCase()
  const rows = list.filter(
    (e) =>
      (!q || e.name.toLowerCase().includes(q) || e.assetNo.toLowerCase().includes(q)) &&
      (f.cat === '전체' || e.category === f.cat) &&
      (f.loc === '전체' || e.location === f.loc) &&
      (f.status === '전체' || e.status === f.status),
  )
  const hasFilter = !!q || f.cat !== '전체' || f.loc !== '전체' || f.status !== '전체'
  return { f, set, rows, hasFilter, reset: () => setParams(new URLSearchParams(), { replace: true }) }
}

function DesktopList({ list }: { list: Equipment[] }) {
  const navigate = useNavigate()
  const { data: cats = [] } = useCategories()
  const { data: locs = [] } = useLocations()
  const { f, set, rows, hasFilter, reset } = useFiltered(list)
  const [view, setView] = useState<'grid' | 'table'>('grid')
  const selectCls = 'input input-soft w-auto'
  return (
    <>
      <div className="flex flex-wrap items-center gap-2">
        <div className="relative flex-[1_1_240px]">
          <MagnifyingGlass size={18} className="pointer-events-none absolute top-1/2 left-3.5 -translate-y-1/2" />
          <input className="input input-soft pl-10 text-base" value={f.q} onChange={(e) => set('q', e.target.value)} placeholder="장비명 또는 자산번호" aria-label="장비 검색" />
        </div>
        <select className={`${selectCls} flex-[0_1_150px]`} value={f.cat} onChange={(e) => set('cat', e.target.value)} aria-label="분류">
          <option value="전체">분류 전체</option>
          {cats.map((c) => <option key={c.name} value={c.name}>{c.name}</option>)}
        </select>
        <select className={`${selectCls} flex-[0_1_200px]`} value={f.loc} onChange={(e) => set('loc', e.target.value)} aria-label="보관장소">
          <option value="전체">보관장소 전체</option>
          {locs.map((l) => <option key={l} value={l}>{l}</option>)}
        </select>
        <select className={`${selectCls} flex-[0_1_140px]`} value={f.status} onChange={(e) => set('status', e.target.value)} aria-label="상태">
          <option value="전체">상태 전체</option>
          {STATUSES.map((s) => <option key={s} value={s}>{s}</option>)}
        </select>
        <div className="flex gap-0.5 rounded-xl bg-field p-1">
          {([['grid', SquaresFour, '카드 보기'], ['table', ListBullets, '목록 보기']] as const).map(([k, Icon, label]) => (
            <button key={k} onClick={() => setView(k)} aria-label={label} aria-pressed={view === k} className="flex cursor-pointer items-center rounded-lg border-0 bg-transparent px-3 py-2" style={{ color: view === k ? 'var(--color-accent)' : 'var(--color-neutral-500)' }}>
              <Icon size={18} />
            </button>
          ))}
        </div>
      </div>
      <div className="-mt-2.5 flex items-center justify-between">
        <span className="text-sm text-n-400">{rows.length}개 장비</span>
        {hasFilter && (
          <button className="btn btn-ghost text-[13px]" onClick={reset}>
            <ArrowCounterClockwise />
            필터 초기화
          </button>
        )}
      </div>
      {view === 'grid' ? (
        <div className="grid grid-cols-[repeat(auto-fill,minmax(min(100%,220px),1fr))] gap-3">
          {rows.map((e) => (
            <div key={e.id} className="flex flex-col gap-1 rounded-2xl bg-card p-3 hover:shadow-md">
              <button onClick={() => navigate(`/equipment/${e.id}`)} aria-label={`${e.name} 상세 보기`} className="grid aspect-[1.3/1] cursor-pointer place-items-center overflow-hidden rounded-[10px] border-0 bg-white p-0 text-n-600 hover:text-accent">
                <EquipmentThumb eq={e} />
              </button>
              <div className="flex flex-1 flex-col gap-[5px] px-1 pt-2.5 pb-0.5">
                <div className="flex items-center justify-between">
                  <span className={EQUIPMENT_TAG[e.status]}>{e.status}</span>
                  <FavButton id={e.id} />
                </div>
                <button onClick={() => navigate(`/equipment/${e.id}`)} className="cursor-pointer border-0 bg-transparent p-0 text-left font-[inherit] text-[clamp(17px,1.28vw,17px)] font-bold tracking-[-0.02em] text-ink hover:text-accent">
                  {e.name}
                </button>
                <span className="text-[13px] text-n-500">{e.assetNo} · {e.category}</span>
                <div className="mt-auto flex justify-between gap-2 pt-1 text-[13px] text-n-400">
                  <span className="flex min-w-0 items-center gap-1"><MapPin />{e.location}</span>
                  <span className="flex-none whitespace-nowrap">가능 <b className="font-medium text-ink">{e.avail}</b> / {e.qty}</span>
                </div>
              </div>
            </div>
          ))}
        </div>
      ) : (
        <div className="overflow-x-auto">
          <table className="table min-w-[760px]">
            <thead>
              <tr><th>자산번호</th><th>장비명</th><th>분류</th><th>보관장소</th><th>수량</th><th>상태</th><th /></tr>
            </thead>
            <tbody>
              {rows.map((e) => (
                <tr key={e.id}>
                  <td className="text-sm text-n-400">{e.assetNo}</td>
                  <td>
                    <button onClick={() => navigate(`/equipment/${e.id}`)} className="flex cursor-pointer items-center gap-2 border-0 bg-transparent p-0 font-[inherit] text-ink hover:text-accent">
                      <CategoryIcon category={e.category} color="var(--color-neutral-500)" />
                      {e.name}
                    </button>
                  </td>
                  <td>{e.category}</td>
                  <td>{e.location}</td>
                  <td>{e.avail} / {e.qty}</td>
                  <td><span className={EQUIPMENT_TAG[e.status]}>{e.status}</span></td>
                  <td className="text-right"><FavButton id={e.id} /></td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {rows.length === 0 && <Empty>조건에 맞는 장비가 없습니다.</Empty>}
    </>
  )
}

function MobileList({ list }: { list: Equipment[] }) {
  const navigate = useNavigate()
  const { data: cats = [] } = useCategories()
  const { f, set, rows } = useFiltered(list)
  const [availFirst, setAvailFirst] = useState(true)
  const sorted = useMemo(() => (availFirst ? [...rows].sort((a, b) => Number(b.avail > 0) - Number(a.avail > 0)) : rows), [rows, availFirst])
  return (
    <>
      <div className="relative">
        <MagnifyingGlass size={18} className="pointer-events-none absolute top-1/2 left-3.5 -translate-y-1/2 text-n-500" />
        <input className="input input-soft pl-10" value={f.q} onChange={(e) => set('q', e.target.value)} placeholder="장비명 또는 자산번호" aria-label="장비 검색" />
      </div>
      <div className="-mx-4 -mt-4 flex gap-1.5 overflow-x-auto px-4 [scrollbar-width:none]">
        {['전체', ...cats.map((c) => c.name)].map((c) => {
          const on = f.cat === c
          return (
            <button key={c} onClick={() => set('cat', c)} className="flex-none cursor-pointer rounded-full px-3.5 py-1.5 font-[inherit] text-sm" style={{ background: on ? 'var(--color-text)' : '#fff', color: on ? '#fff' : 'var(--color-neutral-300)', border: `1px solid ${on ? 'var(--color-text)' : 'var(--color-neutral-700)'}` }}>
              {c}
            </button>
          )
        })}
      </div>
      <div className="-mt-4 flex items-center justify-between text-[13px] text-n-500">
        <span>{sorted.length}개 장비</span>
        <button className="cursor-pointer border-0 bg-transparent p-0 font-[inherit] text-n-500" onClick={() => setAvailFirst(!availFirst)}>
          {availFirst ? '대여가능 먼저' : '등록순'}
        </button>
      </div>
      <div className="-mt-4 flex flex-col">
        {sorted.map((e) => (
          <button key={e.id} onClick={() => navigate(`/equipment/${e.id}`)} className="flex cursor-pointer items-center gap-3.5 border-0 border-b border-solid border-n-900 bg-transparent py-3.5 text-left font-[inherit] text-ink">
            <span className="grid h-14 w-14 flex-none place-items-center overflow-hidden rounded-xl bg-surface text-n-500">
              <EquipmentThumb eq={e} iconSize={24} />
            </span>
            <span className="flex min-w-0 flex-1 flex-col gap-0.5">
              <span className="truncate text-base font-semibold">{e.name}</span>
              <span className="text-xs text-n-500">{e.category} · {e.location}</span>
              <span className="flex items-center gap-2 text-xs text-n-500">
                <span className={EQUIPMENT_TAG[e.status]} style={{ fontSize: 11, padding: '1px 7px' }}>{e.status}</span>
                가능 <b className="font-semibold text-ink">{e.avail}</b> / {e.qty}
              </span>
            </span>
            <CaretRight size={16} className="text-n-600" />
          </button>
        ))}
        {sorted.length === 0 && <Empty>조건에 맞는 장비가 없습니다.</Empty>}
      </div>
    </>
  )
}

function Schedule({ list }: { list: Equipment[] }) {
  const navigate = useNavigate()
  const days = nextDays(today(), 21)
  const query = useSchedule(days[0].date, days.length)
  const { data: schedule } = query
  if (query.isPending || query.isError) return <QueryFeedback query={query} />
  return (
    <>
      <div className="flex flex-wrap gap-3.5 text-[13px] text-n-400">
        {LEGEND.map(([k, label]) => (
          <span key={k} className="flex items-center gap-1.5">
            <span className="h-3.5 w-3.5 rounded-[3px]" style={{ background: DAY_BG[k], boxShadow: 'inset 0 0 0 1px var(--color-neutral-800)' }} />
            {label}
          </span>
        ))}
      </div>
      <div className="overflow-x-auto rounded-2xl bg-surface p-3.5">
        <table className="w-full min-w-[760px] border-separate border-spacing-[3px] text-[13px]">
          <thead>
            <tr>
              <th className="sticky left-0 min-w-[150px] bg-surface pr-2.5 text-left font-normal text-n-500">장비</th>
              {days.map((d) => (
                <th key={d.date} className="min-w-[30px] leading-tight font-normal" style={{ color: d.weekend ? 'var(--color-neutral-600)' : 'var(--color-neutral-400)' }}>
                  {d.dow}
                  <br />
                  {d.d}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {list.filter((e) => e.status !== '폐기').map((e) => (
              <tr key={e.id}>
                <td className="sticky left-0 bg-surface pr-2.5 whitespace-nowrap">
                  <button onClick={() => navigate(`/equipment/${e.id}`)} className="cursor-pointer border-0 bg-transparent p-0 font-[inherit] text-ink hover:text-accent">{e.name}</button>
                </td>
                {days.map((d, i) => {
                  const { state, booked } = dayState(e, schedule?.booked.get(e.id)?.[i] ?? 0, d)
                  return <td key={d.date} title={`${d.date} · 예약 ${booked}/${e.qty}`} className="h-[26px] rounded" style={{ background: DAY_BG[state] }} />
                })}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </>
  )
}

export function EquipmentPage() {
  const isMobile = useIsMobile()
  const query = useEquipmentList()
  const { data: list = [] } = query
  const [tab, setTab] = useState<'all' | 'schedule'>('all')
  if (isMobile) {
    return (
      <>
        <h2 className="m-0 text-[28px] font-bold">장비조회</h2>
        <QueryFeedback query={query} />
        {!query.isPending && !query.isError && <MobileList list={list} />}
      </>
    )
  }
  return (
    <>
      <PageHeader title="장비조회" desc="보유 장비를 검색하고 상세 정보와 대여 가능 일정을 확인합니다." />
      <Tabs tabs={[['all', '전체 장비'], ['schedule', '대여 가능 일정']]} value={tab} onChange={setTab} />
      <QueryFeedback query={query} />
      {!query.isPending && !query.isError && (tab === 'all' ? <DesktopList list={list} /> : <Schedule list={list} />)}
    </>
  )
}
