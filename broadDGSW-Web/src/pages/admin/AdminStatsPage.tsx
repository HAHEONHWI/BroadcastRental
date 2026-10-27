import { MicrosoftExcelLogo } from '@phosphor-icons/react'
import { ApiError, adminApi, today } from '../../api/client'
import { useAdminReservations, useStats } from '../../api/adminQueries'
import { useCategories, useEquipmentList, useHomeSummary } from '../../api/queries'
import { useApp } from '../../auth/AppContext'
import { AdminOnly, Panel } from '../../components/admin'
import { PageHeader } from '../../components/ui'
import { dday, dot, period } from '../../lib/format'

const OVERDUE: ['연체'] = ['연체']

export function AdminStatsPage() {
  const { showToast } = useApp()
  const { data: summary } = useHomeSummary()
  const { data: stats } = useStats()
  const { data: equipment = [] } = useEquipmentList()
  const { data: cats = [] } = useCategories()
  const { data: overdue = [] } = useAdminReservations(OVERDUE)
  const T = today()
  const totalQty = summary?.totalUnits ?? 0
  const rentedQty = summary?.rentedUnits ?? 0
  const top = stats?.topEquipment ?? []
  const depts = stats?.departments ?? []

  const kpis = [
    { label: '보유 장비', value: totalQty, unit: '대', sub: `${summary?.itemCount ?? 0}개 품목` },
    { label: '현재 대여율', value: totalQty ? Math.round((rentedQty / totalQty) * 100) : 0, unit: '%', sub: `${rentedQty}대 대여·예약중` },
    { label: `${Number(T.slice(5, 7))}월 대여 건수`, value: stats?.monthCount ?? 0, unit: '건', sub: '이번 달 시작 기준' },
    { label: '연체', value: overdue.length, unit: '건', sub: `${overdue.reduce((s, r) => s + r.qty, 0)}대 미반납` },
  ]
  const live = equipment.filter((e) => e.status !== '폐기')
  const catBars = cats
    .map((c) => {
      const es = live.filter((e) => e.categoryId === c.id)
      const qty = es.reduce((s, e) => s + e.qty, 0)
      const rented = es.reduce((s, e) => s + e.rented, 0)
      return { name: c.name, qty, rate: qty ? Math.round((rented / qty) * 100) : 0 }
    })
    .filter((c) => c.qty)
  const maxQty = Math.max(...catBars.map((c) => c.qty), 1)

  const exportCsv = () => adminApi.downloadStatsCsv().catch((e) => showToast(e instanceof ApiError ? e.message : 'CSV를 받지 못했습니다'))

  return (
    <AdminOnly>
      <PageHeader
        title="통계"
        roleTag="관리자"
        desc={`${dot(T)} 기준 장비 보유·대여·연체 현황입니다.`}
        actions={<button className="btn btn-primary" onClick={exportCsv}><MicrosoftExcelLogo />엑셀 다운로드</button>}
      />
      <div className="grid grid-cols-[repeat(auto-fit,minmax(160px,1fr))] gap-2.5">
        {kpis.map((k) => (
          <div key={k.label} className="flex flex-col gap-1.5 rounded-2xl bg-surface p-4 shadow-[0_0_0_1px_#eceef2]">
            <span className="text-[13px] text-n-400">{k.label}</span>
            <span className="text-[30px] leading-none font-medium tracking-[-0.02em]">{k.value}<span className="ml-[3px] text-sm text-n-500">{k.unit}</span></span>
            <span className="text-xs text-n-500">{k.sub}</span>
          </div>
        ))}
      </div>
      <div className="grid grid-cols-[repeat(auto-fit,minmax(min(100%,360px),1fr))] items-start gap-4">
        <Panel title="장비 보유 현황 · 대여율">
          <div className="flex gap-3.5 text-xs text-n-400">
            <span className="flex items-center gap-[5px]"><span className="h-2.5 w-2.5 rounded-sm bg-n-700" />보유 수량</span>
            <span className="flex items-center gap-[5px]"><span className="h-2.5 w-2.5 rounded-sm bg-accent" />대여율</span>
          </div>
          {catBars.map((c) => (
            <div key={c.name} className="grid grid-cols-[72px_1fr_76px] items-center gap-2.5 text-sm">
              <span className="text-n-300">{c.name}</span>
              <div className="flex flex-col gap-[3px]">
                <div className="h-2 rounded bg-n-700" style={{ width: `${(c.qty / maxQty) * 100}%` }} />
                <div className="h-1 rounded-sm bg-n-900"><div className="h-1 rounded-sm bg-accent" style={{ width: `${c.rate}%` }} /></div>
              </div>
              <span className="text-right text-n-300">{c.qty}대 · {c.rate}%</span>
            </div>
          ))}
        </Panel>
        <Panel title={<>장비별 대여 횟수 <span className="text-[13px] font-normal text-n-500">최근 6개월</span></>}>
          {top.map(({ name, count }, i) => (
            <div key={name} className="grid grid-cols-[18px_minmax(0,140px)_1fr_40px] items-center gap-2.5 text-sm">
              <span className="text-accent">{i + 1}</span>
              <span className="truncate">{name}</span>
              <div className="h-2 rounded bg-n-900"><div className="h-2 rounded" style={{ width: `${(count / top[0].count) * 100}%`, background: 'linear-gradient(90deg,var(--color-accent-700),var(--color-accent))' }} /></div>
              <span className="text-right">{count}회</span>
            </div>
          ))}
          {stats && top.length === 0 && <span className="py-2 text-sm text-n-500">최근 6개월 대여가 없습니다.</span>}
        </Panel>
        <Panel title={<>부서별 대여 현황 <span className="text-[13px] font-normal text-n-500">최근 6개월</span></>}>
          {depts.map(({ name, count, overdue: late }) => (
            <div key={name} className="grid grid-cols-[minmax(0,130px)_1fr_84px] items-center gap-2.5 text-sm">
              <span className="text-n-300">{name}</span>
              <div className="h-2 rounded bg-n-900"><div className="h-2 rounded bg-n-600" style={{ width: `${(count / depts[0].count) * 100}%` }} /></div>
              <span className="text-right">{count}건 · 연체 {late}</span>
            </div>
          ))}
          {stats && depts.length === 0 && <span className="py-2 text-sm text-n-500">최근 6개월 대여가 없습니다.</span>}
        </Panel>
        <Panel title="연체 현황">
          {overdue.map((r) => (
            <div key={r.id} className="flex items-center gap-3 py-2.5 shadow-[inset_0_-1px_0_var(--color-divider)]">
              <div className="flex min-w-0 flex-1 flex-col">
                <span className="text-[15px]">{r.equipmentName} ×{r.qty}</span>
                <span className="text-[13px] text-n-500">{r.user} · {r.dept} · 대여 기간 {period(r.start, r.end)}</span>
              </div>
              <span className="text-sm font-medium text-accent">{dday(r.end, T).label}</span>
            </div>
          ))}
          {overdue.length === 0 && <span className="py-2 text-sm text-n-500">연체된 대여가 없습니다.</span>}
        </Panel>
      </div>
    </AdminOnly>
  )
}
