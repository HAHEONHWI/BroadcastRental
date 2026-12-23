import { MagnifyingGlass, Plus } from '@phosphor-icons/react'
import { useDeferredValue, useId, useState } from 'react'
import { useApproverSearch } from '../api/queries'
import type { Approver } from '../api/types'
import { useApp } from '../auth/AppContext'
import { approverLabel } from '../lib/approval'

/** 이름·직위·부서로 결재자를 찾아 고른다. exclude 에 든 사람은 목록에서 뺀다 */
export function ApproverPicker({ exclude, onPick, disabled, label = '결재자 추가' }: {
  exclude: number[]
  onPick: (approver: Approver) => void
  disabled?: boolean
  label?: string
}) {
  const { user } = useApp()
  const id = useId()
  const [q, setQ] = useState('')
  const deferred = useDeferredValue(q.trim())
  const query = useApproverSearch(user?.id, deferred)
  const results = (query.data ?? []).filter((a) => !exclude.includes(a.id))
  return (
    <div className="flex flex-col gap-1.5">
      <label htmlFor={id} className="text-sm text-n-400">{label}</label>
      <div className="relative">
        <MagnifyingGlass size={17} className="pointer-events-none absolute top-1/2 left-3 -translate-y-1/2 text-n-500" />
        <input id={id} className="input pl-9" value={q} onChange={(e) => setQ(e.target.value)} placeholder="이름, 직위, 부서로 검색" disabled={disabled} autoComplete="off" />
      </div>
      {deferred && (
        <ul className="m-0 flex max-h-[220px] list-none flex-col overflow-y-auto rounded-[10px] border border-solid border-divider bg-white p-1" aria-label="검색 결과">
          {query.isPending && <li className="px-3 py-2 text-sm text-n-500">찾는 중...</li>}
          {query.isError && <li role="alert" className="px-3 py-2 text-sm text-danger">결재자를 불러오지 못했습니다.</li>}
          {!query.isPending && !query.isError && results.length === 0 && <li className="px-3 py-2 text-sm text-n-500">추가할 수 있는 사람이 없습니다.</li>}
          {results.map((a) => (
            <li key={a.id}>
              <button
                type="button"
                className="flex min-h-11 w-full cursor-pointer items-center gap-2 rounded-md border-0 bg-transparent px-3 py-1.5 text-left font-[inherit] text-[15px] text-ink hover:bg-n-900"
                onClick={() => { onPick(a); setQ('') }}
              >
                <span className="flex min-w-0 flex-1 flex-col">
                  <span>{a.name}</span>
                  <span className="text-[13px] text-n-500">{approverLabel(a) || '-'}</span>
                </span>
                <Plus size={16} className="flex-none text-accent" />
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}
