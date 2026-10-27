import { ArrowsClockwise, Barcode, CheckCircle, ClipboardText, Circle, MapPin, PencilSimple, Plus, Printer, QrCode, Trash, Wrench, X } from '@phosphor-icons/react'
import { useState } from 'react'
import { useSearchParams } from 'react-router'
import { today } from '../../api/client'
import { adminApi } from '../../api/client'
import { useAdminAction, useAdminCategories, useAdminEquipmentList, useDisposals, useInspections, useLocationDetails, useRepairs } from '../../api/adminQueries'
import type { AdminEquipment as Equipment, EquipmentStatus, Inspection, RepairStage } from '../../api/types'
import { AdminOnly, ConfirmDialog, Panel, SubTabs, TableBox } from '../../components/admin'
import { CategoryIcon } from '../../components/CategoryIcon'
import { PageHeader, Tabs } from '../../components/ui'
import { EQUIPMENT_TAG, shortDot } from '../../lib/format'

type Tab = 'list' | 'catloc' | 'status' | 'qr' | 'repair'
const STATUSES: EquipmentStatus[] = ['대여가능', '대여중', '수리중', '사용불가', '폐기']
const RESULT_TAG: Record<Inspection['result'], string> = { 정상: 'tag tag-ok', 이상: 'tag tag-danger', 수리필요: 'tag tag-warn' }

const emptyDraft = (cat: string, loc: string): Equipment => ({ id: '', name: '', model: '', maker: '', category: cat, location: loc, qty: 1, avail: 1, status: '대여가능', acquiredAt: today() })

function EquipmentModal({ initial, onClose }: { initial: Equipment; onClose: () => void }) {
  const { data: cats = [] } = useAdminCategories()
  const { data: locs = [] } = useLocationDetails()
  const [d, setD] = useState(initial)
  const [err, setErr] = useState('')
  const save = useAdminAction(adminApi.saveEquipment, initial.id ? '장비 정보를 수정했습니다' : '장비를 등록했습니다')
  const set = (k: keyof Equipment) => (e: React.ChangeEvent<HTMLInputElement | HTMLSelectElement>) =>
    setD({ ...d, [k]: k === 'qty' ? Math.max(1, Number(e.target.value)) : e.target.value })
  const submit = () => {
    if (!d.name.trim()) return setErr('장비명을 입력하세요.')
    const avail = initial.id ? Math.min(d.avail, d.qty) : d.qty
    save.mutate({ ...d, name: d.name.trim(), avail }, { onSuccess: onClose })
  }
  return (
    <div className="dialog-backdrop" onMouseDown={(e) => e.target === e.currentTarget && onClose()}>
      <div className="dialog w-[min(560px,100%)]" role="dialog" aria-modal="true" aria-label="장비 정보">
        <div className="flex items-center justify-between">
          <span className="dialog-title">{initial.id ? '장비 수정' : '장비 등록'}</span>
          <button className="btn btn-icon btn-ghost text-n-400" onClick={onClose} aria-label="닫기"><X size={18} /></button>
        </div>
        <div className="grid grid-cols-[repeat(auto-fit,minmax(min(100%,200px),1fr))] gap-3">
          <div className="field col-span-full"><label htmlFor="eq-name">장비명 *</label><input id="eq-name" className="input" value={d.name} onChange={set('name')} placeholder="예: 소니 FX3" /></div>
          <div className="field"><label htmlFor="eq-model">모델 · 사양</label><input id="eq-model" className="input" value={d.model} onChange={set('model')} /></div>
          <div className="field"><label htmlFor="eq-maker">제조사</label><input id="eq-maker" className="input" value={d.maker} onChange={set('maker')} /></div>
          <div className="field"><label htmlFor="eq-cat">분류</label><select id="eq-cat" className="input" value={d.category} onChange={set('category')}>{cats.map((c) => <option key={c.name}>{c.name}</option>)}</select></div>
          <div className="field"><label htmlFor="eq-loc">보관장소</label><select id="eq-loc" className="input" value={d.location} onChange={set('location')}>{locs.map((l) => <option key={l.name}>{l.name}</option>)}</select></div>
          <div className="field"><label htmlFor="eq-qty">수량</label><input id="eq-qty" className="input" type="number" min={1} value={d.qty} onChange={set('qty')} /></div>
          <div className="field"><label htmlFor="eq-acq">취득일</label><input id="eq-acq" className="input" type="date" value={d.acquiredAt} onChange={set('acquiredAt')} /></div>
          <div className="field col-span-full"><label htmlFor="eq-status">상태</label><select id="eq-status" className="input" value={d.status} onChange={set('status')}>{STATUSES.map((s) => <option key={s}>{s}</option>)}</select></div>
        </div>
        {err && <span className="text-sm text-danger">{err}</span>}
        <div className="mt-1.5 flex justify-end gap-2">
          <button className="btn btn-secondary" onClick={onClose}>취소</button>
          <button className="btn btn-primary" onClick={submit} disabled={save.isPending}>저장</button>
        </div>
      </div>
    </div>
  )
}

function ListTab({ onEdit }: { onEdit: (e: Equipment) => void }) {
  const { data: list = [] } = useAdminEquipmentList()
  const [confirm, setConfirm] = useState<Equipment | null>(null)
  const del = useAdminAction(adminApi.deleteEquipment, '장비를 삭제했습니다')
  return (
    <>
      <TableBox minWidth={860}>
        <thead><tr><th>자산번호</th><th>장비명</th><th>분류</th><th>보관장소</th><th>가능 / 전체</th><th>상태</th><th className="text-right">관리</th></tr></thead>
        <tbody>
          {list.map((e) => (
            <tr key={e.id}>
              <td className="text-sm text-n-400">{e.id}</td>
              <td><span className="flex items-center gap-2"><CategoryIcon category={e.category} color="var(--color-neutral-500)" />{e.name}</span></td>
              <td>{e.category}</td>
              <td>{e.location}</td>
              <td>{e.avail} / {e.qty}</td>
              <td><span className={EQUIPMENT_TAG[e.status]}>{e.status}</span></td>
              <td>
                <div className="flex justify-end gap-0.5">
                  <button className="btn btn-ghost text-n-300" onClick={() => onEdit(e)}><PencilSimple />수정</button>
                  <button className="btn btn-ghost text-n-400" onClick={() => setConfirm(e)}><Trash />삭제</button>
                </div>
              </td>
            </tr>
          ))}
        </tbody>
      </TableBox>
      {confirm && <ConfirmDialog message={`${confirm.name}(${confirm.id})을(를) 삭제합니다. 되돌릴 수 없습니다.`} onConfirm={() => del.mutate(confirm.id)} onClose={() => setConfirm(null)} />}
    </>
  )
}

function CatLocTab() {
  const { data: cats = [] } = useAdminCategories()
  const { data: locs = [] } = useLocationDetails()
  const { data: list = [] } = useAdminEquipmentList()
  const [newCat, setNewCat] = useState('')
  const [newLoc, setNewLoc] = useState({ name: '', building: '', manager: '' })
  const addCat = useAdminAction(adminApi.addCategory, '분류를 추가했습니다')
  const delCat = useAdminAction(adminApi.deleteCategory, '분류를 삭제했습니다')
  const addLoc = useAdminAction(adminApi.addLocation, '보관장소를 추가했습니다')
  const delLoc = useAdminAction(adminApi.deleteLocation, '보관장소를 삭제했습니다')
  return (
    <div className="grid grid-cols-[repeat(auto-fit,minmax(min(100%,340px),1fr))] items-start gap-4">
      <Panel title="장비 분류">
        <form className="flex gap-2" onSubmit={(e) => { e.preventDefault(); if (newCat.trim()) addCat.mutate({ name: newCat.trim(), icon: 'package' }, { onSuccess: () => setNewCat('') }) }}>
          <input className="input" value={newCat} onChange={(e) => setNewCat(e.target.value)} placeholder="새 분류명" aria-label="새 분류명" />
          <button className="btn btn-primary flex-none"><Plus />추가</button>
        </form>
        {cats.map((c) => (
          <div key={c.name} className="flex items-center gap-2.5 py-2 shadow-[inset_0_-1px_0_var(--color-divider)]">
            <CategoryIcon category={c.name} size={18} color="var(--color-accent)" />
            <span className="flex-1 text-[15px]">{c.name}</span>
            <span className="text-[13px] text-n-500">{list.filter((e) => e.category === c.name).length}개 품목</span>
            <button className="btn btn-ghost text-n-500" onClick={() => delCat.mutate(c.name)} aria-label={`${c.name} 삭제`}><Trash /></button>
          </div>
        ))}
      </Panel>
      <Panel title="보관장소">
        <form className="grid grid-cols-[1fr_1fr_auto] gap-2 max-[600px]:grid-cols-1" onSubmit={(e) => { e.preventDefault(); if (newLoc.name.trim()) addLoc.mutate({ name: newLoc.name.trim(), building: newLoc.building.trim() || '-', manager: newLoc.manager.trim() || '-' }, { onSuccess: () => setNewLoc({ name: '', building: '', manager: '' }) }) }}>
          <input className="input" value={newLoc.name} onChange={(e) => setNewLoc({ ...newLoc, name: e.target.value })} placeholder="예: 스튜디오 2" aria-label="보관장소 이름" />
          <input className="input" value={newLoc.manager} onChange={(e) => setNewLoc({ ...newLoc, manager: e.target.value })} placeholder="담당자" aria-label="담당자" />
          <button className="btn btn-primary flex-none"><Plus />추가</button>
        </form>
        {locs.map((l) => (
          <div key={l.name} className="flex items-center gap-2.5 py-2 shadow-[inset_0_-1px_0_var(--color-divider)]">
            <MapPin size={18} color="var(--color-accent)" />
            <div className="flex min-w-0 flex-1 flex-col"><span className="text-[15px]">{l.name}</span><span className="text-[13px] text-n-500">{l.building} · 담당 {l.manager}</span></div>
            <span className="text-[13px] text-n-500">{list.filter((e) => e.location === l.name).length}개 품목</span>
            <button className="btn btn-ghost text-n-500" onClick={() => delLoc.mutate(l.name)} aria-label={`${l.name} 삭제`}><Trash /></button>
          </div>
        ))}
      </Panel>
    </div>
  )
}

function StatusTab() {
  const { data: list = [] } = useAdminEquipmentList()
  const setStatus = useAdminAction(adminApi.setEquipmentStatus, (a) => `${a.id} 상태를 ${a.status}(으)로 바꿨습니다`)
  return (
    <>
      <div className="grid grid-cols-[repeat(auto-fit,minmax(130px,1fr))] gap-2.5">
        {STATUSES.map((st) => {
          const rows = list.filter((e) => e.status === st)
          return (
            <div key={st} className="flex flex-col gap-2 rounded-2xl bg-surface p-3.5">
              <span className={`${EQUIPMENT_TAG[st]} self-start`}>{st}</span>
              <span className="text-2xl leading-none font-medium">{rows.length}<span className="ml-1 text-[13px] text-n-500">품목 · {rows.reduce((s, e) => s + e.qty, 0)}대</span></span>
            </div>
          )
        })}
      </div>
      <TableBox minWidth={680}>
        <thead><tr><th>장비</th><th>보관장소</th><th>가능 / 전체</th><th>현재 상태</th><th className="w-[170px]">상태 변경</th></tr></thead>
        <tbody>
          {list.map((e) => (
            <tr key={e.id}>
              <td><div className="flex flex-col"><span>{e.name}</span><span className="text-[13px] text-n-500">{e.id}</span></div></td>
              <td>{e.location}</td>
              <td>{e.avail} / {e.qty}</td>
              <td><span className={EQUIPMENT_TAG[e.status]}>{e.status}</span></td>
              <td>
                <select className="input min-h-8 px-2 py-1" value={e.status} onChange={(ev) => setStatus.mutate({ id: e.id, status: ev.target.value as EquipmentStatus })} aria-label={`${e.name} 상태 변경`}>
                  {STATUSES.map((s) => <option key={s}>{s}</option>)}
                </select>
              </td>
            </tr>
          ))}
        </tbody>
      </TableBox>
    </>
  )
}

function QrTab() {
  const { data: list = [] } = useAdminEquipmentList()
  const [sel, setSel] = useState<string[]>([])
  const [confirm, setConfirm] = useState(false)
  const toggle = (id: string) => setSel((s) => (s.includes(id) ? s.filter((x) => x !== id) : [...s, id]))
  const live = list.filter((e) => e.status !== '폐기')
  return (
    <>
      <div className="flex flex-wrap items-center gap-2">
        <span className="mr-auto text-sm text-n-400">{sel.length}개 선택</span>
        <button className="btn btn-ghost" onClick={() => setSel(live.map((e) => e.id))}>전체 선택</button>
        <button className="btn btn-ghost" onClick={() => setSel([])}>선택 해제</button>
        <button className="btn btn-secondary" disabled={!sel.length} onClick={() => setConfirm(true)}><ArrowsClockwise />QR 재발급</button>
        <button className="btn btn-primary" disabled={!sel.length} onClick={() => window.print()}><Printer />라벨 출력</button>
      </div>
      <div className="grid grid-cols-[repeat(auto-fill,minmax(min(100%,230px),1fr))] gap-2.5">
        {live.map((e) => {
          const on = sel.includes(e.id)
          return (
            <button key={e.id} onClick={() => toggle(e.id)} aria-pressed={on} className="flex cursor-pointer items-center gap-3 rounded-2xl border-0 bg-surface p-3 text-left font-[inherit] text-ink hover:bg-n-900" style={{ boxShadow: `inset 0 0 0 1px ${on ? 'var(--color-accent)' : 'transparent'}` }}>
              <span className="grid h-[62px] w-[62px] flex-none place-items-center rounded-md bg-[var(--color-neutral-100)] text-white"><QrCode size={50} /></span>
              <span className="flex min-w-0 flex-1 flex-col gap-[3px]">
                <span className="text-[15px]">{e.name}</span>
                <span className="text-[13px] text-n-400 tabular-nums">{e.id}</span>
                <span className="flex items-center gap-1 text-xs text-n-500"><Barcode size={16} />{e.location}</span>
              </span>
              {on ? <CheckCircle size={20} weight="fill" color="var(--color-accent)" /> : <Circle size={20} color="var(--color-neutral-600)" />}
            </button>
          )
        })}
      </div>
      {confirm && <ConfirmDialog message={`선택한 ${sel.length}개 장비의 QR을 다시 발급합니다. 이전 라벨은 더 이상 인식되지 않습니다.`} onConfirm={() => setSel([])} onClose={() => setConfirm(false)} />}
    </>
  )
}

function RepairTab() {
  const [sub, setSub] = useState<'insp' | 'repair' | 'dispose'>('insp')
  const { data: list = [] } = useAdminEquipmentList()
  const { data: insp = [] } = useInspections()
  const { data: repairs = [] } = useRepairs()
  const { data: disposals = [] } = useDisposals()
  const first = list[0]?.id ?? ''
  const [inspForm, setInspForm] = useState({ eq: '', type: '정기점검' as Inspection['type'], date: today(), result: '정상' as Inspection['result'], memo: '' })
  const [repForm, setRepForm] = useState({ eq: '', issue: '', vendor: '', due: today() })
  const [dispForm, setDispForm] = useState({ eq: '', reason: '' })
  const addInsp = useAdminAction(adminApi.addInspection, '점검을 등록했습니다')
  const addRep = useAdminAction(adminApi.addRepair, '수리를 접수했습니다 · 장비 상태가 수리중으로 바뀝니다')
  const advance = useAdminAction(adminApi.advanceRepair, '수리 단계를 바꿨습니다')
  const addDisp = useAdminAction(adminApi.addDisposal, '폐기를 요청했습니다')
  const confirmDisp = useAdminAction(adminApi.confirmDisposal, '폐기를 확정했습니다')
  const eqOptions = list.filter((e) => e.status !== '폐기').map((e) => <option key={e.id} value={e.id}>{e.name} ({e.id})</option>)
  const nameOf = (id: string) => list.find((e) => e.id === id)?.name ?? id

  return (
    <>
      <SubTabs items={[['insp', '점검 등록 · 이력'], ['repair', '수리 접수 · 진행 현황'], ['dispose', '폐기 처리']]} value={sub} onChange={setSub} />
      {sub === 'insp' && (
        <div className="grid grid-cols-[repeat(auto-fit,minmax(min(100%,320px),1fr))] items-start gap-4">
          <Panel title="점검 등록">
            <div className="field"><label htmlFor="in-eq">대상 장비</label><select id="in-eq" className="input" value={inspForm.eq || first} onChange={(e) => setInspForm({ ...inspForm, eq: e.target.value })}>{eqOptions}</select></div>
            <div className="grid grid-cols-2 gap-3">
              <div className="field"><label htmlFor="in-type">점검 유형</label><select id="in-type" className="input" value={inspForm.type} onChange={(e) => setInspForm({ ...inspForm, type: e.target.value as Inspection['type'] })}><option>정기점검</option><option>수시점검</option></select></div>
              <div className="field"><label htmlFor="in-date">점검일</label><input id="in-date" className="input" type="date" value={inspForm.date} onChange={(e) => setInspForm({ ...inspForm, date: e.target.value })} /></div>
            </div>
            <div className="field"><label htmlFor="in-result">점검 결과</label><select id="in-result" className="input" value={inspForm.result} onChange={(e) => setInspForm({ ...inspForm, result: e.target.value as Inspection['result'] })}><option>정상</option><option>이상</option><option>수리필요</option></select></div>
            <div className="field"><label htmlFor="in-memo">점검 내용</label><textarea id="in-memo" className="input" value={inspForm.memo} onChange={(e) => setInspForm({ ...inspForm, memo: e.target.value })} placeholder="외관, 동작, 소모품 상태 등" /></div>
            <button className="btn btn-primary self-start" onClick={() => addInsp.mutate({ equipment: nameOf(inspForm.eq || first), type: inspForm.type, date: inspForm.date, result: inspForm.result, memo: inspForm.memo.trim() || '-' }, { onSuccess: () => setInspForm({ ...inspForm, memo: '' }) })}>
              <ClipboardText />점검 등록
            </button>
          </Panel>
          <Panel title="점검 이력">
            {insp.map((x) => (
              <div key={x.id} className="flex gap-3 py-2.5 shadow-[inset_0_-1px_0_var(--color-divider)]">
                <span className="w-10 flex-none pt-0.5 text-[13px] text-n-500">{shortDot(x.date)}</span>
                <div className="flex min-w-0 flex-1 flex-col gap-0.5"><span className="text-[15px]">{x.equipment}</span><span className="text-[13px] text-n-400">{x.type} · {x.by} · {x.memo}</span></div>
                <span className={`${RESULT_TAG[x.result]} self-start`}>{x.result}</span>
              </div>
            ))}
          </Panel>
        </div>
      )}
      {sub === 'repair' && (
        <>
          <section className="grid grid-cols-[repeat(auto-fit,minmax(min(100%,200px),1fr))] items-end gap-3 rounded-2xl bg-surface p-[18px]">
            <h4 className="col-span-full m-0 text-[clamp(18px,1.7vw,22px)] font-bold">수리 접수</h4>
            <div className="field"><label htmlFor="rp-eq">대상 장비</label><select id="rp-eq" className="input" value={repForm.eq || first} onChange={(e) => setRepForm({ ...repForm, eq: e.target.value })}>{eqOptions}</select></div>
            <div className="field"><label htmlFor="rp-issue">고장 증상 *</label><input id="rp-issue" className="input" value={repForm.issue} onChange={(e) => setRepForm({ ...repForm, issue: e.target.value })} placeholder="예: 전원 불량" /></div>
            <div className="field"><label htmlFor="rp-vendor">수리 업체</label><input id="rp-vendor" className="input" value={repForm.vendor} onChange={(e) => setRepForm({ ...repForm, vendor: e.target.value })} placeholder="업체명" /></div>
            <div className="field"><label htmlFor="rp-due">완료 예정일</label><input id="rp-due" className="input" type="date" value={repForm.due} onChange={(e) => setRepForm({ ...repForm, due: e.target.value })} /></div>
            <button className="btn btn-primary min-h-9" disabled={!repForm.issue.trim()} onClick={() => addRep.mutate({ equipmentId: repForm.eq || first, issue: repForm.issue.trim(), vendor: repForm.vendor.trim() || '-', due: repForm.due }, { onSuccess: () => setRepForm({ ...repForm, issue: '', vendor: '' }) })}>
              <Wrench />수리 접수
            </button>
          </section>
          <div className="grid grid-cols-[repeat(auto-fit,minmax(min(100%,260px),1fr))] items-start gap-3">
            {(['접수', '진행중', '완료'] as RepairStage[]).map((stage) => {
              const items = repairs.filter((r) => r.stage === stage)
              return (
                <section key={stage} className="flex flex-col gap-2 rounded-[10px] p-3" style={{ background: 'linear-gradient(180deg,var(--color-surface),transparent)' }}>
                  <div className="flex items-center justify-between px-1 py-0.5"><span className="text-[15px] font-medium">{stage}</span><span className="text-[13px] text-n-500">{items.length}건</span></div>
                  {items.map((r) => (
                    <div key={r.id} className="flex flex-col gap-1.5 rounded-[10px] bg-white p-3 shadow-[0_0_0_1px_#eceef2]">
                      <span className="text-xs text-n-500">{r.id} · 접수 {shortDot(r.date)}</span>
                      <span className="text-[15px]">{r.equipment}</span>
                      <span className="text-sm text-n-300">{r.issue}</span>
                      <div className="flex items-center justify-between gap-2 text-[13px] text-n-400">
                        <span>{r.vendor} · ~{shortDot(r.due)}</span>
                        {stage !== '완료' && <button className="btn btn-primary px-2.5 py-1 text-[13px]" onClick={() => advance.mutate(r.id)}>{stage === '접수' ? '수리 시작' : '수리 완료'}</button>}
                      </div>
                    </div>
                  ))}
                </section>
              )
            })}
          </div>
        </>
      )}
      {sub === 'dispose' && (
        <>
          <section className="grid grid-cols-[repeat(auto-fit,minmax(min(100%,220px),1fr))] items-end gap-3 rounded-2xl bg-surface p-[18px]">
            <h4 className="col-span-full m-0 text-[clamp(18px,1.7vw,22px)] font-bold">폐기 요청</h4>
            <div className="field"><label htmlFor="dp-eq">대상 장비</label><select id="dp-eq" className="input" value={dispForm.eq || first} onChange={(e) => setDispForm({ ...dispForm, eq: e.target.value })}>{eqOptions}</select></div>
            <div className="field col-span-2 max-[600px]:col-span-1"><label htmlFor="dp-reason">폐기 사유 *</label><input id="dp-reason" className="input" value={dispForm.reason} onChange={(e) => setDispForm({ ...dispForm, reason: e.target.value })} placeholder="예: 내구연한 경과, 수리 불가" /></div>
            <button className="btn btn-primary min-h-9" disabled={!dispForm.reason.trim()} onClick={() => addDisp.mutate({ equipmentId: dispForm.eq || first, reason: dispForm.reason.trim() }, { onSuccess: () => setDispForm({ ...dispForm, reason: '' }) })}>
              <Trash />폐기 요청
            </button>
          </section>
          <TableBox minWidth={700}>
            <thead><tr><th>장비</th><th>보관장소</th><th>폐기 사유</th><th>요청일</th><th>상태</th><th /></tr></thead>
            <tbody>
              {disposals.map((x) => {
                const eq = list.find((e) => e.id === x.equipmentId)
                return (
                  <tr key={x.equipmentId + x.date}>
                    <td><div className="flex flex-col"><span>{eq?.name ?? x.equipmentId}</span><span className="text-[13px] text-n-500">{x.equipmentId}</span></div></td>
                    <td>{eq?.location}</td>
                    <td className="text-n-300">{x.reason}</td>
                    <td>{shortDot(x.date)}</td>
                    <td><span className={x.state === '검토중' ? 'tag tag-warn' : 'tag tag-neutral'}>{x.state}</span></td>
                    <td className="text-right">{x.state === '검토중' && <button className="btn btn-primary px-2.5 py-1 text-[13px]" onClick={() => confirmDisp.mutate(x.equipmentId)}>폐기 확정</button>}</td>
                  </tr>
                )
              })}
            </tbody>
          </TableBox>
        </>
      )}
    </>
  )
}

export function AdminEquipmentPage() {
  const [params, setParams] = useSearchParams()
  const tab = (params.get('tab') as Tab) ?? 'list'
  const { data: cats = [] } = useAdminCategories()
  const { data: locs = [] } = useLocationDetails()
  const [editing, setEditing] = useState<Equipment | null>(null)
  return (
    <AdminOnly>
      <PageHeader
        title="장비 관리"
        roleTag="관리자"
        desc="장비 등록·수정·삭제와 분류, 보관장소, 상태, 라벨, 점검·수리를 관리합니다."
        actions={tab === 'list' && <button className="btn btn-primary" onClick={() => setEditing(emptyDraft(cats[0]?.name ?? '', locs[0]?.name ?? ''))}><Plus />장비 등록</button>}
      />
      <Tabs tabs={[['list', '장비 목록'], ['catloc', '분류 · 보관장소'], ['status', '장비 상태 관리'], ['qr', 'QR / 바코드'], ['repair', '점검 / 수리']]} value={tab} onChange={(t) => setParams({ tab: t }, { replace: true })} />
      {tab === 'list' && <ListTab onEdit={setEditing} />}
      {tab === 'catloc' && <CatLocTab />}
      {tab === 'status' && <StatusTab />}
      {tab === 'qr' && <QrTab />}
      {tab === 'repair' && <RepairTab />}
      {editing && <EquipmentModal initial={editing} onClose={() => setEditing(null)} />}
    </AdminOnly>
  )
}
