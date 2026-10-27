import { ArrowsClockwise, Barcode, CheckCircle, ClipboardText, Circle, ImageSquare, MapPin, PencilSimple, Plus, Printer, QrCode, Trash, Wrench, X } from '@phosphor-icons/react'
import QRCode from 'qrcode'
import { useEffect, useState } from 'react'
import { useSearchParams } from 'react-router'
import { ApiError, adminApi, today } from '../../api/client'
import { useAdminAction, useDisposals, useInspections, useLocationDetails, useRepairs, useUnits } from '../../api/adminQueries'
import { useCategories, useEquipmentList } from '../../api/queries'
import type { Equipment, EquipmentDraft, EquipmentStatus, Inspection, Repair, Unit } from '../../api/types'
import { useApp } from '../../auth/AppContext'
import { AdminOnly, ConfirmDialog, Panel, SubTabs, TableBox } from '../../components/admin'
import { CategoryIcon } from '../../components/CategoryIcon'
import { Empty, EquipmentThumb, PageHeader, Tabs } from '../../components/ui'
import { EQUIPMENT_TAG, shortDot } from '../../lib/format'
import { shrinkImage } from '../../lib/image'

type Tab = 'list' | 'catloc' | 'status' | 'qr' | 'repair'
const STATUSES: EquipmentStatus[] = ['대여가능', '대여중', '수리중', '사용불가', '폐기']

const INSPECTION_TYPE: Record<Inspection['type'], string> = { REGULAR: '정기점검', ADHOC: '수시점검' }
const INSPECTION_RESULT: Record<Inspection['result'], [string, string]> = {
  OK: ['정상', 'tag tag-ok'],
  ISSUE: ['이상', 'tag tag-danger'],
  NEEDS_REPAIR: ['수리필요', 'tag tag-warn'],
}
const REPAIR_STAGE: Record<Repair['stage'], string> = { RECEIVED: '접수', IN_PROGRESS: '진행중', DONE: '완료' }
const UNIT_CONDITION: Record<Unit['condition'], string> = { NORMAL: '정상', REPAIR: '수리중', LOST: '분실' }

const emptyDraft = (categoryId: number, locationId: number): EquipmentDraft => ({ name: '', model: '', maker: '', categoryId, locationId, acquiredOn: today(), qty: 1 })

const toDraft = (e: Equipment): EquipmentDraft => ({
  id: e.id,
  name: e.name,
  model: e.model === '-' ? '' : e.model,
  maker: e.maker === '-' ? '' : e.maker,
  categoryId: e.categoryId,
  locationId: e.locationId,
  acquiredOn: e.acquiredAt || undefined,
  qty: e.qty,
})

/** 사진 고르기. 미리보기를 보여주고, 큰 사진은 올리기 전에 줄인다 */
function PhotoPicker({ eq, preview, onPick, busy }: { eq: { name: string; category: string; imageUrl?: string }; preview?: string; onPick: (file: File) => void; busy?: boolean }) {
  const [shrinking, setShrinking] = useState(false)
  return (
    <div className="field">
      <label>사진</label>
      <div className="flex items-center gap-3">
        <span className="grid h-20 w-20 flex-none place-items-center overflow-hidden rounded-xl bg-surface text-n-500">
          <EquipmentThumb eq={{ ...eq, imageUrl: preview ?? eq.imageUrl }} iconSize={28} />
        </span>
        <label className="btn btn-secondary cursor-pointer" aria-disabled={busy || shrinking}>
          <ImageSquare />
          {busy || shrinking ? '올리는 중…' : preview || eq.imageUrl ? '사진 바꾸기' : '사진 고르기'}
          <input
            type="file"
            accept="image/*"
            className="hidden"
            disabled={busy || shrinking}
            onChange={async (e) => {
              const file = e.target.files?.[0]
              e.target.value = ''
              if (!file) return
              setShrinking(true)
              try {
                onPick(await shrinkImage(file))
              } finally {
                setShrinking(false)
              }
            }}
          />
        </label>
      </div>
      <span className="text-xs text-n-500">휴대폰 사진도 됩니다. 큰 사진은 자동으로 줄여서 올립니다.</span>
    </div>
  )
}

/** 등록한 장비의 유닛 상태와 사진 (수정할 때만) */
function UnitsAndImage({ eq }: { eq: Equipment }) {
  const { data: units = [] } = useUnits(eq.id)
  const setCondition = useAdminAction(adminApi.setUnitCondition, '유닛 상태를 바꿨습니다')
  const upload = useAdminAction(adminApi.uploadEquipmentImage, '사진을 바꿨습니다')
  return (
    <div className="grid grid-cols-[repeat(auto-fit,minmax(min(100%,200px),1fr))] gap-3">
      <PhotoPicker eq={eq} busy={upload.isPending} onPick={(file) => upload.mutate({ id: eq.id, file })} />
      <div className="field">
        <label>유닛 {units.length}대</label>
        <div className="flex max-h-44 flex-col overflow-y-auto">
          {units.map((u) => (
            <div key={u.id} className="flex items-center justify-between gap-2 py-1 text-sm">
              <span className="text-n-300 tabular-nums">{u.serialNo ?? u.qrCode}</span>
              <select className="input min-h-8 w-auto px-2 py-1" value={u.condition} onChange={(e) => setCondition.mutate({ unitId: u.id, condition: e.target.value as Unit['condition'] })} aria-label={`${u.serialNo ?? u.qrCode} 상태`}>
                {Object.entries(UNIT_CONDITION).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
              </select>
            </div>
          ))}
        </div>
        <span className="text-xs text-n-500">수량을 줄이려면 유닛을 분실로 바꾸세요.</span>
      </div>
    </div>
  )
}

function EquipmentModal({ initial, editing, onClose }: { initial: EquipmentDraft; editing?: Equipment; onClose: () => void }) {
  const { data: cats = [] } = useCategories()
  const { data: locs = [] } = useLocationDetails()
  const [d, setD] = useState(initial)
  const [err, setErr] = useState('')
  // 등록할 때 고른 사진. 장비가 만들어진 뒤에 올린다
  const [photo, setPhoto] = useState<{ file: File; url: string } | null>(null)
  useEffect(() => () => { if (photo) URL.revokeObjectURL(photo.url) }, [photo])
  const save = useAdminAction(adminApi.saveEquipment, (_, eq) => (initial.id ? `${eq.assetNo} 정보를 수정했습니다` : `${eq.assetNo}로 등록했습니다`))
  const upload = useAdminAction(adminApi.uploadEquipmentImage)
  const set = (k: keyof EquipmentDraft) => (e: React.ChangeEvent<HTMLInputElement | HTMLSelectElement>) =>
    setD({ ...d, [k]: k === 'qty' || k === 'categoryId' || k === 'locationId' ? Number(e.target.value) : e.target.value })
  const submit = () => {
    if (!d.name.trim()) return setErr('장비명을 입력하세요.')
    setErr('')
    save.mutate(
      { ...d, name: d.name.trim(), acquiredOn: d.acquiredOn || undefined },
      {
        onSuccess: (eq) => {
          if (!photo) return onClose()
          // 사진이 실패해도 장비는 등록됐으니 닫는다 (실패 메시지는 토스트로, 수정에서 다시 올린다)
          upload.mutate({ id: eq.id, file: photo.file }, { onSettled: onClose })
        },
        onError: (e) => setErr(e instanceof ApiError ? e.message : '저장하지 못했습니다.'),
      },
    )
  }
  return (
    <div className="dialog-backdrop" onMouseDown={(e) => e.target === e.currentTarget && onClose()}>
      <div className="dialog w-[min(620px,100%)]" role="dialog" aria-modal="true" aria-label="장비 정보">
        <div className="flex items-center justify-between">
          <span className="dialog-title">{initial.id ? `장비 수정 · ${editing?.assetNo}` : '장비 등록'}</span>
          <button className="btn btn-icon btn-ghost text-n-400" onClick={onClose} aria-label="닫기"><X size={18} /></button>
        </div>
        <div className="grid grid-cols-[repeat(auto-fit,minmax(min(100%,200px),1fr))] gap-3">
          <div className="field col-span-full"><label htmlFor="eq-name">장비명 *</label><input id="eq-name" className="input" value={d.name} onChange={set('name')} placeholder="예: 소니 FX3" /></div>
          <div className="field"><label htmlFor="eq-model">모델 · 사양</label><input id="eq-model" className="input" value={d.model ?? ''} onChange={set('model')} /></div>
          <div className="field"><label htmlFor="eq-maker">제조사</label><input id="eq-maker" className="input" value={d.maker ?? ''} onChange={set('maker')} /></div>
          <div className="field"><label htmlFor="eq-cat">분류</label><select id="eq-cat" className="input" value={d.categoryId} onChange={set('categoryId')}>{cats.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}</select></div>
          <div className="field"><label htmlFor="eq-loc">보관장소</label><select id="eq-loc" className="input" value={d.locationId} onChange={set('locationId')}>{locs.map((l) => <option key={l.id} value={l.id}>{l.name}</option>)}</select></div>
          <div className="field"><label htmlFor="eq-qty">수량</label><input id="eq-qty" className="input" type="number" min={initial.qty} value={d.qty} onChange={set('qty')} /></div>
          <div className="field"><label htmlFor="eq-acq">취득일</label><input id="eq-acq" className="input" type="date" value={d.acquiredOn ?? ''} onChange={set('acquiredOn')} /></div>
        </div>
        {!initial.id && (
          <>
            <PhotoPicker eq={{ name: d.name, category: cats.find((c) => c.id === d.categoryId)?.name ?? '' }} preview={photo?.url} onPick={(file) => setPhoto({ file, url: URL.createObjectURL(file) })} />
            <p className="m-0 text-[13px] text-n-500">자산번호는 자동으로 붙고, 수량만큼 실물 유닛과 QR이 만들어집니다.</p>
          </>
        )}
        {editing && <UnitsAndImage eq={editing} />}
        {err && <span className="text-sm text-danger">{err}</span>}
        <div className="mt-1.5 flex justify-end gap-2">
          <button className="btn btn-secondary" onClick={onClose}>취소</button>
          <button className="btn btn-primary" onClick={submit} disabled={save.isPending || upload.isPending}>{upload.isPending ? '사진 올리는 중…' : '저장'}</button>
        </div>
      </div>
    </div>
  )
}

function ListTab({ onEdit }: { onEdit: (e: Equipment) => void }) {
  const { data: list = [], isPending } = useEquipmentList()
  const [confirm, setConfirm] = useState<Equipment | null>(null)
  const del = useAdminAction(adminApi.deleteEquipment, '장비를 삭제했습니다')
  return (
    <>
      <TableBox minWidth={860}>
        <thead><tr><th>자산번호</th><th>장비명</th><th>분류</th><th>보관장소</th><th>가능 / 전체</th><th>상태</th><th className="text-right">관리</th></tr></thead>
        <tbody>
          {list.map((e) => (
            <tr key={e.id}>
              <td className="text-sm text-n-400">{e.assetNo}</td>
              <td>
                <span className="flex items-center gap-2.5">
                  <span className="grid h-9 w-9 flex-none place-items-center overflow-hidden rounded-lg bg-surface text-n-500"><EquipmentThumb eq={e} iconSize={18} /></span>
                  {e.name}
                </span>
              </td>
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
      {!isPending && list.length === 0 && <Empty>등록된 장비가 없습니다.</Empty>}
      {confirm && <ConfirmDialog message={`${confirm.name}(${confirm.assetNo})을(를) 삭제합니다. 대여 이력이 있는 장비는 삭제할 수 없고 폐기 처리해야 합니다.`} onConfirm={() => del.mutate(confirm.id)} onClose={() => setConfirm(null)} />}
    </>
  )
}

function CatLocTab() {
  const { data: cats = [] } = useCategories()
  const { data: locs = [] } = useLocationDetails()
  const { data: list = [] } = useEquipmentList()
  const [newCat, setNewCat] = useState('')
  const [newLoc, setNewLoc] = useState({ name: '', building: '', manager: '' })
  const addCat = useAdminAction(adminApi.addCategory, '분류를 추가했습니다')
  const delCat = useAdminAction(adminApi.deleteCategory, '분류를 삭제했습니다')
  const addLoc = useAdminAction(adminApi.addLocation, '보관장소를 추가했습니다')
  const delLoc = useAdminAction(adminApi.deleteLocation, '보관장소를 삭제했습니다')
  return (
    <div className="grid grid-cols-[repeat(auto-fit,minmax(min(100%,340px),1fr))] items-start gap-4">
      <Panel title="장비 분류">
        <form className="flex gap-2" onSubmit={(e) => { e.preventDefault(); if (newCat.trim()) addCat.mutate({ name: newCat.trim() }, { onSuccess: () => setNewCat('') }) }}>
          <input className="input" value={newCat} onChange={(e) => setNewCat(e.target.value)} placeholder="새 분류명" aria-label="새 분류명" />
          <button className="btn btn-primary flex-none"><Plus />추가</button>
        </form>
        {cats.map((c) => (
          <div key={c.id} className="flex items-center gap-2.5 py-2 shadow-[inset_0_-1px_0_var(--color-divider)]">
            <CategoryIcon category={c.name} size={18} color="var(--color-accent)" />
            <span className="flex-1 text-[15px]">{c.name}</span>
            <span className="text-[13px] text-n-500">{list.filter((e) => e.categoryId === c.id).length}개 품목</span>
            <button className="btn btn-ghost text-n-500" onClick={() => delCat.mutate(c.id)} aria-label={`${c.name} 삭제`}><Trash /></button>
          </div>
        ))}
      </Panel>
      <Panel title="보관장소">
        <form className="grid grid-cols-[1fr_1fr_1fr_auto] gap-2 max-[600px]:grid-cols-1" onSubmit={(e) => { e.preventDefault(); if (newLoc.name.trim()) addLoc.mutate({ name: newLoc.name.trim(), building: newLoc.building.trim() || undefined, managerName: newLoc.manager.trim() || undefined }, { onSuccess: () => setNewLoc({ name: '', building: '', manager: '' }) }) }}>
          <input className="input" value={newLoc.name} onChange={(e) => setNewLoc({ ...newLoc, name: e.target.value })} placeholder="예: 스튜디오 2" aria-label="보관장소 이름" />
          <input className="input" value={newLoc.building} onChange={(e) => setNewLoc({ ...newLoc, building: e.target.value })} placeholder="위치" aria-label="위치" />
          <input className="input" value={newLoc.manager} onChange={(e) => setNewLoc({ ...newLoc, manager: e.target.value })} placeholder="담당자" aria-label="담당자" />
          <button className="btn btn-primary flex-none"><Plus />추가</button>
        </form>
        {locs.map((l) => (
          <div key={l.id} className="flex items-center gap-2.5 py-2 shadow-[inset_0_-1px_0_var(--color-divider)]">
            <MapPin size={18} color="var(--color-accent)" />
            <div className="flex min-w-0 flex-1 flex-col"><span className="text-[15px]">{l.name}</span><span className="text-[13px] text-n-500">{l.building ?? '-'} · 담당 {l.managerName ?? '-'}</span></div>
            <span className="text-[13px] text-n-500">{list.filter((e) => e.locationId === l.id).length}개 품목</span>
            <button className="btn btn-ghost text-n-500" onClick={() => delLoc.mutate(l.id)} aria-label={`${l.name} 삭제`}><Trash /></button>
          </div>
        ))}
      </Panel>
    </div>
  )
}

function StatusTab() {
  const { data: list = [] } = useEquipmentList()
  const setStatus = useAdminAction(adminApi.setEquipmentStatus, (_, e) => `${e.assetNo}을(를) ${e.status === '사용불가' ? '대여 불가로' : '대여 가능으로'} 바꿨습니다`)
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
      <p className="m-0 text-[13px] text-n-500">대여중·수리중은 예약과 유닛 상태로 자동 계산됩니다. 여기서는 장비 전체의 대여를 막거나 풀 수 있습니다.</p>
      <TableBox minWidth={680}>
        <thead><tr><th>장비</th><th>보관장소</th><th>가능 / 전체</th><th>현재 상태</th><th className="w-[170px]">대여 허용</th></tr></thead>
        <tbody>
          {list.map((e) => (
            <tr key={e.id}>
              <td><div className="flex flex-col"><span>{e.name}</span><span className="text-[13px] text-n-500">{e.assetNo}</span></div></td>
              <td>{e.location}</td>
              <td>{e.avail} / {e.qty}</td>
              <td><span className={EQUIPMENT_TAG[e.status]}>{e.status}</span></td>
              <td>
                {e.status === '폐기' ? (
                  <span className="text-sm text-n-500">폐기됨</span>
                ) : (
                  <select className="input min-h-8 px-2 py-1" value={e.status === '사용불가' ? 'UNAVAILABLE' : 'AVAILABLE'} onChange={(ev) => setStatus.mutate({ id: e.id, status: ev.target.value as 'AVAILABLE' | 'UNAVAILABLE' })} aria-label={`${e.name} 대여 허용`}>
                    <option value="AVAILABLE">대여 가능</option>
                    <option value="UNAVAILABLE">대여 불가</option>
                  </select>
                )}
              </td>
            </tr>
          ))}
        </tbody>
      </TableBox>
    </>
  )
}

/** 유닛마다 QR 라벨 한 장. 새 창에 그려서 인쇄한다 */
async function printLabels(equipmentIds: number[]) {
  const labels = await adminApi.qrLabels(equipmentIds)
  const cards = await Promise.all(
    labels.map(async (l) => {
      const img = await QRCode.toDataURL(l.qrCode, { margin: 1, width: 240 })
      const esc = (s: string) => s.replace(/[&<>"]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' })[c]!)
      return `<div class="l"><img src="${img}" alt=""><div><b>${esc(l.equipmentName)}</b><span>${esc(l.assetNo)}</span><span>${esc(l.location)}</span><small>${esc(l.qrCode)}</small></div></div>`
    }),
  )
  const win = window.open('', '_blank')
  if (!win) throw new ApiError('POPUP', '팝업이 막혀 라벨 창을 열 수 없습니다.')
  win.document.write(`<!doctype html><html lang="ko"><head><meta charset="utf-8"><title>QR 라벨</title><style>
    body{font-family:Pretendard,system-ui,sans-serif;margin:12mm;display:grid;grid-template-columns:repeat(3,1fr);gap:6mm}
    .l{display:flex;gap:3mm;align-items:center;border:1px solid #ccc;border-radius:2mm;padding:3mm;break-inside:avoid}
    .l img{width:24mm;height:24mm}.l div{display:flex;flex-direction:column;font-size:9pt;gap:1mm}.l small{color:#666;font-size:7pt}
  </style></head><body>${cards.join('')}<script>window.onload=()=>window.print()</script></body></html>`)
  win.document.close()
}

function QrTab() {
  const { data: list = [] } = useEquipmentList()
  const { showToast } = useApp()
  const [sel, setSel] = useState<number[]>([])
  const [confirm, setConfirm] = useState(false)
  const reissue = useAdminAction(adminApi.reissueQr, (_, n) => `${n}개 유닛의 QR을 다시 발급했습니다`)
  const toggle = (id: number) => setSel((s) => (s.includes(id) ? s.filter((x) => x !== id) : [...s, id]))
  const live = list.filter((e) => e.status !== '폐기')
  return (
    <>
      <div className="flex flex-wrap items-center gap-2">
        <span className="mr-auto text-sm text-n-400">{sel.length}개 장비 선택 · 유닛마다 라벨 1장</span>
        <button className="btn btn-ghost" onClick={() => setSel(live.map((e) => e.id))}>전체 선택</button>
        <button className="btn btn-ghost" onClick={() => setSel([])}>선택 해제</button>
        <button className="btn btn-secondary" disabled={!sel.length} onClick={() => setConfirm(true)}><ArrowsClockwise />QR 재발급</button>
        <button className="btn btn-primary" disabled={!sel.length} onClick={() => printLabels(sel).catch((e) => showToast(e instanceof ApiError ? e.message : '라벨을 만들지 못했습니다'))}><Printer />라벨 출력</button>
      </div>
      <div className="grid grid-cols-[repeat(auto-fill,minmax(min(100%,230px),1fr))] gap-2.5">
        {live.map((e) => {
          const on = sel.includes(e.id)
          return (
            <button key={e.id} onClick={() => toggle(e.id)} aria-pressed={on} className="flex cursor-pointer items-center gap-3 rounded-2xl border-0 bg-surface p-3 text-left font-[inherit] text-ink hover:bg-n-900" style={{ boxShadow: `inset 0 0 0 1px ${on ? 'var(--color-accent)' : 'transparent'}` }}>
              <span className="grid h-[62px] w-[62px] flex-none place-items-center rounded-md bg-[var(--color-neutral-100)] text-white"><QrCode size={50} /></span>
              <span className="flex min-w-0 flex-1 flex-col gap-[3px]">
                <span className="text-[15px]">{e.name}</span>
                <span className="text-[13px] text-n-400 tabular-nums">{e.assetNo} · {e.qty}대</span>
                <span className="flex items-center gap-1 text-xs text-n-500"><Barcode size={16} />{e.location}</span>
              </span>
              {on ? <CheckCircle size={20} weight="fill" color="var(--color-accent)" /> : <Circle size={20} color="var(--color-neutral-600)" />}
            </button>
          )
        })}
      </div>
      {confirm && <ConfirmDialog message={`선택한 ${sel.length}개 장비의 QR을 다시 발급합니다. 이전 라벨은 더 이상 인식되지 않습니다.`} onConfirm={() => reissue.mutate(sel, { onSuccess: () => setSel([]) })} onClose={() => setConfirm(false)} />}
    </>
  )
}

function RepairTab() {
  const [sub, setSub] = useState<'insp' | 'repair' | 'dispose'>('insp')
  const { data: list = [] } = useEquipmentList()
  const { data: insp = [] } = useInspections()
  const { data: repairs = [] } = useRepairs()
  const { data: disposals = [] } = useDisposals()
  const live = list.filter((e) => e.status !== '폐기')
  const first = live[0]?.id ?? 0
  const [inspForm, setInspForm] = useState({ eq: 0, type: 'REGULAR' as Inspection['type'], date: today(), result: 'OK' as Inspection['result'], memo: '' })
  const [repForm, setRepForm] = useState({ eq: 0, unit: 0, issue: '', vendor: '', due: today() })
  const [dispForm, setDispForm] = useState({ eq: 0, reason: '' })
  const repEq = repForm.eq || first
  const { data: units = [] } = useUnits(repEq || undefined)
  const normalUnits = units.filter((u) => u.condition === 'NORMAL')
  const repUnit = repForm.unit && normalUnits.some((u) => u.id === repForm.unit) ? repForm.unit : (normalUnits[0]?.id ?? 0)
  const addInsp = useAdminAction(adminApi.addInspection, '점검을 등록했습니다')
  const addRep = useAdminAction(adminApi.addRepair, '수리를 접수했습니다 · 유닛이 수리중으로 바뀝니다')
  const advance = useAdminAction(adminApi.advanceRepair, (_, r) => (r.stage === 'DONE' ? '수리를 완료했습니다 · 유닛이 정상으로 돌아왔습니다' : '수리를 시작했습니다'))
  const addDisp = useAdminAction(adminApi.requestDisposal, '폐기를 요청했습니다')
  const confirmDisp = useAdminAction(adminApi.confirmDisposal, '폐기를 확정했습니다')
  const eqOptions = live.map((e) => <option key={e.id} value={e.id}>{e.name} ({e.assetNo})</option>)

  return (
    <>
      <SubTabs items={[['insp', '점검 등록 · 이력'], ['repair', '수리 접수 · 진행 현황'], ['dispose', '폐기 처리']]} value={sub} onChange={setSub} />
      {sub === 'insp' && (
        <div className="grid grid-cols-[repeat(auto-fit,minmax(min(100%,320px),1fr))] items-start gap-4">
          <Panel title="점검 등록">
            <div className="field"><label htmlFor="in-eq">대상 장비</label><select id="in-eq" className="input" value={inspForm.eq || first} onChange={(e) => setInspForm({ ...inspForm, eq: Number(e.target.value) })}>{eqOptions}</select></div>
            <div className="grid grid-cols-2 gap-3">
              <div className="field"><label htmlFor="in-type">점검 유형</label><select id="in-type" className="input" value={inspForm.type} onChange={(e) => setInspForm({ ...inspForm, type: e.target.value as Inspection['type'] })}>{Object.entries(INSPECTION_TYPE).map(([k, v]) => <option key={k} value={k}>{v}</option>)}</select></div>
              <div className="field"><label htmlFor="in-date">점검일</label><input id="in-date" className="input" type="date" value={inspForm.date} onChange={(e) => setInspForm({ ...inspForm, date: e.target.value })} /></div>
            </div>
            <div className="field"><label htmlFor="in-result">점검 결과</label><select id="in-result" className="input" value={inspForm.result} onChange={(e) => setInspForm({ ...inspForm, result: e.target.value as Inspection['result'] })}>{Object.entries(INSPECTION_RESULT).map(([k, [v]]) => <option key={k} value={k}>{v}</option>)}</select></div>
            <div className="field"><label htmlFor="in-memo">점검 내용</label><textarea id="in-memo" className="input" value={inspForm.memo} onChange={(e) => setInspForm({ ...inspForm, memo: e.target.value })} placeholder="외관, 동작, 소모품 상태 등" /></div>
            <button className="btn btn-primary self-start" disabled={!first} onClick={() => addInsp.mutate({ equipmentId: inspForm.eq || first, type: inspForm.type, inspectedOn: inspForm.date, result: inspForm.result, memo: inspForm.memo.trim() || undefined }, { onSuccess: () => setInspForm({ ...inspForm, memo: '' }) })}>
              <ClipboardText />점검 등록
            </button>
          </Panel>
          <Panel title="점검 이력">
            {insp.map((x) => (
              <div key={x.id} className="flex gap-3 py-2.5 shadow-[inset_0_-1px_0_var(--color-divider)]">
                <span className="w-10 flex-none pt-0.5 text-[13px] text-n-500">{shortDot(x.inspectedOn)}</span>
                <div className="flex min-w-0 flex-1 flex-col gap-0.5"><span className="text-[15px]">{x.equipmentName}</span><span className="text-[13px] text-n-400">{INSPECTION_TYPE[x.type]} · {x.inspector ?? '-'} · {x.memo ?? '-'}</span></div>
                <span className={`${INSPECTION_RESULT[x.result][1]} self-start`}>{INSPECTION_RESULT[x.result][0]}</span>
              </div>
            ))}
            {insp.length === 0 && <span className="py-2 text-sm text-n-500">점검 이력이 없습니다.</span>}
          </Panel>
        </div>
      )}
      {sub === 'repair' && (
        <>
          <section className="grid grid-cols-[repeat(auto-fit,minmax(min(100%,180px),1fr))] items-end gap-3 rounded-2xl bg-surface p-[18px]">
            <h4 className="col-span-full m-0 text-[clamp(18px,1.36vw,18px)] font-bold">수리 접수</h4>
            <div className="field"><label htmlFor="rp-eq">대상 장비</label><select id="rp-eq" className="input" value={repEq} onChange={(e) => setRepForm({ ...repForm, eq: Number(e.target.value), unit: 0 })}>{eqOptions}</select></div>
            <div className="field"><label htmlFor="rp-unit">유닛</label><select id="rp-unit" className="input" value={repUnit} onChange={(e) => setRepForm({ ...repForm, unit: Number(e.target.value) })}>{normalUnits.map((u) => <option key={u.id} value={u.id}>{u.serialNo ?? u.qrCode}</option>)}</select></div>
            <div className="field"><label htmlFor="rp-issue">고장 증상 *</label><input id="rp-issue" className="input" value={repForm.issue} onChange={(e) => setRepForm({ ...repForm, issue: e.target.value })} placeholder="예: 전원 불량" /></div>
            <div className="field"><label htmlFor="rp-vendor">수리 업체</label><input id="rp-vendor" className="input" value={repForm.vendor} onChange={(e) => setRepForm({ ...repForm, vendor: e.target.value })} placeholder="업체명" /></div>
            <div className="field"><label htmlFor="rp-due">완료 예정일</label><input id="rp-due" className="input" type="date" value={repForm.due} onChange={(e) => setRepForm({ ...repForm, due: e.target.value })} /></div>
            <button className="btn btn-primary min-h-9" disabled={!repForm.issue.trim() || !repUnit} onClick={() => addRep.mutate({ unitId: repUnit, issue: repForm.issue.trim(), vendor: repForm.vendor.trim() || undefined, dueOn: repForm.due || undefined }, { onSuccess: () => setRepForm({ ...repForm, unit: 0, issue: '', vendor: '' }) })}>
              <Wrench />수리 접수
            </button>
          </section>
          <div className="grid grid-cols-[repeat(auto-fit,minmax(min(100%,260px),1fr))] items-start gap-3">
            {(Object.keys(REPAIR_STAGE) as Repair['stage'][]).map((stage) => {
              const items = repairs.filter((r) => r.stage === stage)
              return (
                <section key={stage} className="flex flex-col gap-2 rounded-[10px] p-3" style={{ background: 'linear-gradient(180deg,var(--color-surface),transparent)' }}>
                  <div className="flex items-center justify-between px-1 py-0.5"><span className="text-[15px] font-medium">{REPAIR_STAGE[stage]}</span><span className="text-[13px] text-n-500">{items.length}건</span></div>
                  {items.map((r) => (
                    <div key={r.id} className="flex flex-col gap-1.5 rounded-[10px] bg-white p-3 shadow-[0_0_0_1px_#eceef2]">
                      <span className="text-xs text-n-500">RP-{String(r.id).padStart(4, '0')} · 접수 {shortDot(r.receivedOn)}</span>
                      <span className="text-[15px]">{r.equipmentName} <span className="text-[13px] text-n-500">{r.unitSerialNo}</span></span>
                      <span className="text-sm text-n-300">{r.issue}</span>
                      <div className="flex items-center justify-between gap-2 text-[13px] text-n-400">
                        <span>{r.vendor ?? '-'}{r.dueOn ? ` · ~${shortDot(r.dueOn)}` : ''}</span>
                        {stage !== 'DONE' && <button className="btn btn-primary px-2.5 py-1 text-[13px]" onClick={() => advance.mutate(r.id)}>{stage === 'RECEIVED' ? '수리 시작' : '수리 완료'}</button>}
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
            <h4 className="col-span-full m-0 text-[clamp(18px,1.36vw,18px)] font-bold">폐기 요청</h4>
            <div className="field"><label htmlFor="dp-eq">대상 장비</label><select id="dp-eq" className="input" value={dispForm.eq || first} onChange={(e) => setDispForm({ ...dispForm, eq: Number(e.target.value) })}>{eqOptions}</select></div>
            <div className="field col-span-2 max-[600px]:col-span-1"><label htmlFor="dp-reason">폐기 사유 *</label><input id="dp-reason" className="input" value={dispForm.reason} onChange={(e) => setDispForm({ ...dispForm, reason: e.target.value })} placeholder="예: 내구연한 경과, 수리 불가" /></div>
            <button className="btn btn-primary min-h-9" disabled={!dispForm.reason.trim() || !first} onClick={() => addDisp.mutate({ equipmentId: dispForm.eq || first, reason: dispForm.reason.trim() }, { onSuccess: () => setDispForm({ ...dispForm, reason: '' }) })}>
              <Trash />폐기 요청
            </button>
          </section>
          <TableBox minWidth={700}>
            <thead><tr><th>장비</th><th>보관장소</th><th>폐기 사유</th><th>요청일</th><th>상태</th><th /></tr></thead>
            <tbody>
              {disposals.map((x) => (
                <tr key={x.id}>
                  <td><div className="flex flex-col"><span>{x.equipmentName}</span><span className="text-[13px] text-n-500">{x.assetNo}</span></div></td>
                  <td>{x.location}</td>
                  <td className="text-n-300">{x.reason}</td>
                  <td>{shortDot(x.requestedOn)}</td>
                  <td><span className={x.state === 'REVIEW' ? 'tag tag-warn' : 'tag tag-neutral'}>{x.state === 'REVIEW' ? '검토중' : '폐기완료'}</span></td>
                  <td className="text-right">{x.state === 'REVIEW' && <button className="btn btn-primary px-2.5 py-1 text-[13px]" onClick={() => confirmDisp.mutate(x.id)}>폐기 확정</button>}</td>
                </tr>
              ))}
            </tbody>
          </TableBox>
          {disposals.length === 0 && <Empty>폐기 요청이 없습니다.</Empty>}
        </>
      )}
    </>
  )
}

export function AdminEquipmentPage() {
  const [params, setParams] = useSearchParams()
  const tab = (params.get('tab') as Tab) ?? 'list'
  const { data: cats = [] } = useCategories()
  const { data: locs = [] } = useLocationDetails()
  const { data: list = [] } = useEquipmentList()
  const [editing, setEditing] = useState<{ draft: EquipmentDraft; id?: number } | null>(null)
  // 목록이 새로 불리면(사진·유닛 변경) 모달도 최신 장비 정보를 보도록 id 로 다시 찾는다
  const editingEq = editing?.id ? list.find((e) => e.id === editing.id) : undefined
  return (
    <AdminOnly>
      <PageHeader
        title="장비 관리"
        roleTag="관리자"
        desc="장비 등록·수정·삭제와 분류, 보관장소, 상태, 라벨, 점검·수리를 관리합니다."
        actions={tab === 'list' && <button className="btn btn-primary" disabled={!cats.length || !locs.length} onClick={() => setEditing({ draft: emptyDraft(cats[0].id, locs[0].id) })}><Plus />장비 등록</button>}
      />
      <Tabs tabs={[['list', '장비 목록'], ['catloc', '분류 · 보관장소'], ['status', '장비 상태 관리'], ['qr', 'QR / 바코드'], ['repair', '점검 / 수리']]} value={tab} onChange={(t) => setParams({ tab: t }, { replace: true })} />
      {tab === 'list' && <ListTab onEdit={(e) => setEditing({ draft: toDraft(e), id: e.id })} />}
      {tab === 'catloc' && <CatLocTab />}
      {tab === 'status' && <StatusTab />}
      {tab === 'qr' && <QrTab />}
      {tab === 'repair' && <RepairTab />}
      {editing && <EquipmentModal initial={editing.draft} editing={editingEq} onClose={() => setEditing(null)} />}
    </AdminOnly>
  )
}
