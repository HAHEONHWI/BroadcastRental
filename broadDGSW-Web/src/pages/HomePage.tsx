import { CaretRight, CheckCircle, Clock, MagnifyingGlass, MegaphoneSimple, Stack, Wrench, type Icon } from '@phosphor-icons/react'
import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router'
import { useEquipmentList, useHomeRentals, useHomeSummary, useMyRentals, useNotices } from '../api/queries'
import { useApp } from '../auth/AppContext'
import { Empty, EquipmentThumb, QueryFeedback } from '../components/ui'
import { RENTAL_DOT, fullPeriod, isActive } from '../lib/format'
import { useIsMobile } from '../lib/useMediaQuery'

function Notices() {
  const query = useNotices()
  const { data: notices = [] } = query
  const [all, setAll] = useState(false)
  const [open, setOpen] = useState(-1)
  const isMobile = useIsMobile()
  const shown = all ? notices : notices.slice(0, isMobile ? 3 : 5)
  return (
    <section className="flex flex-col gap-[clamp(16px,1.6vw,22px)] min-[900px]:pl-[clamp(0px,1.6vw,22px)]">
      <div className="flex items-center justify-between gap-3">
        <h2 className="m-0 flex items-center gap-3 text-[clamp(22px,2vw,29px)] font-semibold">
          <MegaphoneSimple weight="bold" color="var(--color-accent)" style={{ transform: 'scaleX(-1)' }} />
          공지사항
        </h2>
        <button onClick={() => setAll(!all)} className="flex cursor-pointer items-center gap-1 border-0 bg-transparent py-1 font-[inherit] text-[clamp(14px,1.2vw,16px)] text-n-500 hover:text-accent">
          {all ? '접기' : '더보기'}
          <CaretRight size={14} />
        </button>
      </div>
      <QueryFeedback query={query} />
      {!query.isPending && !query.isError && shown.length === 0 && <Empty>등록된 공지사항이 없습니다.</Empty>}
      <div className="flex flex-col min-[900px]:pl-[clamp(0px,1.6vw,26px)]">
        {shown.map((n, i) => (
          <div key={n.id} className="flex flex-col">
            <button onClick={() => setOpen(open === i ? -1 : i)} aria-expanded={open === i} className="flex min-h-[clamp(44px,3.2vw,47px)] cursor-pointer items-center gap-3.5 border-0 bg-transparent p-0 text-left font-[inherit] text-ink hover:text-accent">
              <span className="h-2.5 w-2.5 flex-none rounded-full bg-accent" />
              <span className="min-w-0 flex-1 truncate text-[clamp(15px,1.2vw,16px)]">{n.title}</span>
              <span className="flex-none text-[clamp(13px,0.96vw,14px)] text-n-500 tabular-nums">{isMobile ? n.date.slice(5) : n.date}</span>
            </button>
            {open === i && <p className="mx-0 mt-0 mb-2.5 ml-6 rounded-md bg-surface px-3.5 py-3 text-[15px] text-pretty text-n-300">{n.body}</p>}
          </div>
        ))}
      </div>
    </section>
  )
}

function Stats() {
  const navigate = useNavigate()
  const query = useHomeSummary()
  const { data: s } = query
  const tiles: { label: string; icon: Icon; color: string; tint: string; value: number; sub: string; to: string }[] = [
    { label: '전체장비', icon: Stack, color: 'var(--color-accent)', tint: '#eff3fe', value: s?.totalUnits ?? 0, sub: `${s?.itemCount ?? 0}개 품목`, to: '/equipment' },
    { label: '대여가능', icon: CheckCircle, color: 'var(--color-ok)', tint: '#eaf6ef', value: s?.availableUnits ?? 0, sub: '즉시 신청 가능', to: '/equipment?status=대여가능' },
    { label: '대여중', icon: Clock, color: 'var(--color-warn)', tint: '#fdf1e7', value: s?.rentedUnits ?? 0, sub: `연체 ${s?.overdueCount ?? 0}건 포함`, to: '/equipment?status=대여중' },
    { label: '수리중', icon: Wrench, color: 'var(--color-danger)', tint: '#fbeaea', value: s?.repairUnits ?? 0, sub: `수리 진행 ${s?.repairItemCount ?? 0}건`, to: '/equipment?status=수리중' },
  ]
  return (
    <section className="flex flex-col gap-[clamp(16px,1.6vw,22px)]">
      <h2 className="m-0 text-[clamp(22px,2vw,29px)] font-semibold">장비 현황</h2>
      <QueryFeedback query={query} />
      {!query.isPending && !query.isError && <div className="grid grid-cols-2 gap-[clamp(10px,1.28vw,18px)]">
        {tiles.map((k) => (
          <button key={k.label} onClick={() => navigate(k.to)} className="flex min-h-[clamp(110px,11.2vw,171px)] cursor-pointer flex-col gap-2.5 rounded-2xl border-0 px-[clamp(16px,2.4vw,35px)] py-[clamp(16px,2.4vw,35px)] text-left font-[inherit] text-ink hover:shadow-md" style={{ background: k.tint }}>
            <span className="flex items-center gap-2.5 text-[clamp(15px,1.52vw,21px)] font-medium">
              <k.icon size="1.25em" color={k.color} />
              {k.label}
            </span>
            <span className="text-[clamp(30px,2.88vw,42px)] leading-none font-bold tracking-[-0.02em]">{k.value}</span>
            <span className="text-sm text-n-500 max-[899px]:hidden">{k.sub}</span>
          </button>
        ))}
      </div>}
    </section>
  )
}

function SearchBar() {
  const navigate = useNavigate()
  const [q, setQ] = useState('')
  const submit = (e: FormEvent) => {
    e.preventDefault()
    navigate(`/equipment${q.trim() ? `?q=${encodeURIComponent(q.trim())}` : ''}`)
  }
  return (
    <form onSubmit={submit} className="relative" role="search">
      <MagnifyingGlass className="pointer-events-none absolute top-1/2 left-[clamp(16px,1.6vw,22px)] -translate-y-1/2 text-[clamp(20px,1.76vw,24px)]" />
      <input value={q} onChange={(e) => setQ(e.target.value)} placeholder="장비를 검색해보세요" aria-label="장비 검색" className="h-[clamp(52px,4.32vw,59px)] w-full rounded-[14px] border border-transparent bg-field pr-5 pl-[clamp(48px,4.32vw,62px)] font-[inherit] text-[clamp(15px,1.36vw,18px)] text-ink" />
    </form>
  )
}

function RentalCards() {
  const { user } = useApp()
  const navigate = useNavigate()
  const mineQuery = useMyRentals(user?.id)
  const ongoingQuery = useHomeRentals(!user)
  const { data: mine = [] } = mineQuery
  const { data: ongoing = [] } = ongoingQuery
  const query = user ? mineQuery : ongoingQuery
  const { data: equipment = [] } = useEquipmentList()
  const rows = (user ? mine.filter((r) => isActive(r.status)) : ongoing).slice(0, 4)
  return (
    <section className="flex flex-col gap-[clamp(16px,1.6vw,19px)]">
      <div className="flex items-center justify-between gap-3">
        <h2 className="m-0 text-[clamp(22px,2.72vw,38px)] font-bold">{user ? '나의 대여 현황' : '대여 현황'}</h2>
        <button onClick={() => navigate(user ? '/my?tab=rent' : '/equipment')} className="flex cursor-pointer items-center gap-1 border-0 bg-transparent py-1 font-[inherit] text-[clamp(14px,1.36vw,19px)] text-n-500 hover:text-accent">
          전체보기
          <CaretRight size={14} />
        </button>
      </div>
      <QueryFeedback query={query} />
      {!query.isPending && !query.isError && rows.length === 0 && <Empty>진행 중인 대여가 없습니다.</Empty>}
      <div className="grid grid-cols-[repeat(auto-fill,minmax(min(100%,250px),1fr))] gap-[clamp(12px,1.76vw,26px)] max-[899px]:grid-cols-2">
        {rows.map((r) => {
          const eq = equipment.find((e) => e.id === r.equipmentId)
          return (
            <button key={r.id} onClick={() => navigate(`/equipment/${r.equipmentId}`)} className="flex cursor-pointer flex-col gap-1.5 rounded-[14px] border-0 bg-card p-[clamp(12px,1.12vw,16px)] pb-[18px] text-left font-[inherit] text-ink hover:shadow-md">
              <span className="flex items-center gap-2 self-end px-[clamp(4px,0.8vw,11px)] pb-2 text-[clamp(13px,1.12vw,15px)] font-medium" style={{ color: RENTAL_DOT[r.status] ?? 'var(--color-neutral-500)' }}>
                <span className="h-[11px] w-[11px] rounded-full bg-current" />
                {r.status}
              </span>
              <span className="grid aspect-[1.25/1] place-items-center overflow-hidden rounded-lg bg-white text-n-600">
                {eq && <EquipmentThumb eq={eq} iconSize={56} />}
              </span>
              <span className="mt-[clamp(8px,1.12vw,16px)] truncate text-[clamp(17px,1.92vw,29px)] font-bold tracking-[-0.02em]">{r.equipmentName}</span>
              <span className="flex flex-col text-[clamp(13px,1.2vw,16px)] leading-snug text-n-500">
                <span>대여기간</span>
                <span className="text-n-400 tabular-nums">{fullPeriod(r.start, r.end)}</span>
              </span>
            </button>
          )
        })}
      </div>
    </section>
  )
}

export function HomePage() {
  const isMobile = useIsMobile()
  if (isMobile) {
    return (
      <>
        <SearchBar />
        <Stats />
        <Notices />
        <RentalCards />
      </>
    )
  }
  return (
    <>
      <div className="grid grid-cols-[repeat(auto-fit,minmax(min(100%,440px),1fr))] items-start gap-x-[clamp(28px,3.2vw,45px)] gap-y-[clamp(28px,3.2vw,38px)]">
        <Notices />
        <Stats />
      </div>
      <SearchBar />
      <RentalCards />
      <p className="mt-[clamp(8px,0.8vw,13px)] mb-0 text-[clamp(18px,1.68vw,24px)]">
        대여를 하고싶다면?{' '}
        <Link to="/rent" className="no-underline">
          대여하러 가기
        </Link>
      </p>
    </>
  )
}
