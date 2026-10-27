import { MicrosoftExcelLogo } from '@phosphor-icons/react'
import { today } from '../../api/client'
import { useAdminCategories, useAdminEquipmentList } from '../../api/adminQueries'
import { useAllRentals } from '../../api/queries'
import { AdminOnly, Panel } from '../../components/admin'
import { PageHeader } from '../../components/ui'
import { dday, dot, period } from '../../lib/format'
import { DEPT_USAGE, TOP_EQUIPMENT } from '../../mocks/admin'

function downloadCsv(filename: string, rows: (string | number)[][]) {
  const csv = rows.map((r) => r.map((c) => `"${String(c).replaceAll('"', '""')}"`).join(',')).join('\n')
  // 엑셀에서 한글이 깨지지 않도록 BOM을 붙인다
  const url = URL.createObjectURL(new Blob(['﻿' + csv], { type: 'text/csv;charset=utf-8' }))
  const a = document.createElement('a')
  a.href = url
  a.download = filename
  a.click()
  URL.revokeObjectURL(url)
}

export function AdminStatsPage() {
  const { data: equipment = [] } = useAdminEquipmentList()
  const { data: rentals = [] } = useAllRentals()
  const { data: cats = [] } = useAdminCategories()
  const T = today()
  const live = equipment.filter((e) => e.status !== '폐기')
  const totalQty = live.reduce((s, e) => s + e.qty, 0)
  const rentedQty = rentals.filter((r) => r.status === '대여중' || r.status === '연체').reduce((s, r) => s + r.qty, 0)
  const overdue = rentals.filter((r) => r.status === '연체')
  const monthCount = rentals.filter((r) => r.start.slice(0, 7) === T.slice(0, 7)).length

  const kpis = [
    { label: '보유 장비', value: totalQty, unit: '대', sub: `${live.length}개 품목` },
    { label: '현재 대여율', value: totalQty ? Math.round((rentedQty / totalQty) * 100) : 0, unit: '%', sub: `${rentedQty}대 대여중` },
    { label: `${Number(T.slice(5, 7))}월 대여 건수`, value: monthCount, unit: '건', sub: '이번 달 시작 기준' },
    { label: '연체', value: overdue.length, unit: '건', sub: `${overdue.reduce((s, r) => s + r.qty, 0)}대 미반납` },
  ]
  const catBars = cats
    .map((c) => {
      const es = live.filter((e) => e.category === c.name)
      const qty = es.reduce((s, e) => s + e.qty, 0)
      const rented = es.filter((e) => e.status === '대여가능' || e.status === '대여중').reduce((s, e) => s + e.qty - e.avail, 0)
      return { name: c.name, qty, rate: qty ? Math.round((rented / qty) * 100) : 0 }
    })
    .filter((c) => c.qty)
  const maxQty = Math.max(...catBars.map((c) => c.qty), 1)

  const exportCsv = () =>
    downloadCsv(`대여현황_${T}.csv`, [
      ['신청번호', '신청자', '소속', '장비', '수량', '시작일', '반납 예정일', '상태'],
      ...rentals.map((r) => [r.id, r.user, r.dept, r.equipmentName, r.qty, r.start, r.end, r.status]),
    ])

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
          {TOP_EQUIPMENT.map(([name, n], i) => (
            <div key={name} className="grid grid-cols-[18px_minmax(0,140px)_1fr_40px] items-center gap-2.5 text-sm">
              <span className="text-accent">{i + 1}</span>
              <span className="truncate">{name}</span>
              <div className="h-2 rounded bg-n-900"><div className="h-2 rounded" style={{ width: `${(n / TOP_EQUIPMENT[0][1]) * 100}%`, background: 'linear-gradient(90deg,var(--color-accent-700),var(--color-accent))' }} /></div>
              <span className="text-right">{n}회</span>
            </div>
          ))}
        </Panel>
        <Panel title="부서별 대여 현황">
          {DEPT_USAGE.map(([name, n, late]) => (
            <div key={name} className="grid grid-cols-[minmax(0,130px)_1fr_84px] items-center gap-2.5 text-sm">
              <span className="text-n-300">{name}</span>
              <div className="h-2 rounded bg-n-900"><div className="h-2 rounded bg-n-600" style={{ width: `${(n / DEPT_USAGE[0][1]) * 100}%` }} /></div>
              <span className="text-right">{n}건 · 연체 {late}</span>
            </div>
          ))}
        </Panel>
        <Panel title="연체 현황">
          {overdue.map((r) => (
            <div key={r.id} className="flex items-center gap-3 py-2.5 shadow-[inset_0_-1px_0_var(--color-divider)]">
              <div className="flex min-w-0 flex-1 flex-col">
                <span className="text-[15px]">{r.equipmentName} ×{r.qty}</span>
                <span className="text-[13px] text-n-500">{r.user} · {r.dept} · 반납 예정 {period(r.start, r.end)}</span>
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
