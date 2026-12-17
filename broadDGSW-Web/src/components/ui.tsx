import type { ReactNode } from 'react'
import { ApiError } from '../api/http'
import { CategoryIcon } from './CategoryIcon'

export function PageHeader({ title, desc, actions, roleTag }: { title: string; desc?: string; actions?: ReactNode; roleTag?: string }) {
  return (
    <div className="flex flex-wrap items-end justify-between gap-3">
      <div className="flex min-w-0 flex-col gap-1">
        <div className="flex items-center gap-2">
          <h2 className="m-0 text-[clamp(28px,2.72vw,35px)] font-bold">{title}</h2>
          {roleTag && <span className="tag tag-outline">{roleTag}</span>}
        </div>
        {desc && <p className="m-0 text-[clamp(14px,1.12vw,14px)] text-pretty text-n-500">{desc}</p>}
      </div>
      {actions && <div className="flex flex-wrap gap-2">{actions}</div>}
    </div>
  )
}

export function Tabs<T extends string>({ tabs, value, onChange }: { tabs: [T, string, number?][]; value: T; onChange: (v: T) => void }) {
  return (
    <div role="tablist" className="-mt-2 flex gap-0.5 overflow-x-auto shadow-[inset_0_-1px_0_var(--color-divider)] [scrollbar-width:none]">
      {tabs.map(([key, label, count]) => {
        const on = key === value
        return (
          <button
            key={key}
            role="tab"
            aria-selected={on}
            onClick={() => onChange(key)}
            className="flex flex-none cursor-pointer items-center gap-1.5 border-0 bg-transparent px-4 py-3 font-[inherit] text-[clamp(14px,1.12vw,14px)] whitespace-nowrap hover:text-ink"
            style={{ borderBottom: `3px solid ${on ? 'var(--color-accent)' : 'transparent'}`, color: on ? 'var(--color-text)' : 'var(--color-neutral-500)', fontWeight: on ? 600 : 400 }}
          >
            {label}
            {count !== undefined && <span className="rounded-lg bg-n-800 px-1.5 text-xs text-n-200">{count}</span>}
          </button>
        )
      })}
    </div>
  )
}

/** 장비 사진이 있으면 사진, 없으면 분류 아이콘 */
export function EquipmentThumb({ eq, iconSize = 46 }: { eq: { name: string; category: string; imageUrl?: string }; iconSize?: number }) {
  // 사진은 감싸는 칸을 꽉 채운다 (칸 쪽에 overflow-hidden 과 둥근 모서리)
  return eq.imageUrl ? (
    <img src={eq.imageUrl} alt={eq.name} loading="lazy" className="block h-full w-full object-cover" />
  ) : (
    <CategoryIcon category={eq.category} size={iconSize} />
  )
}

export function Empty({ children }: { children: ReactNode }) {
  return <div className="py-8 text-center text-[15px] text-n-500">{children}</div>
}

export function QueryFeedback({ query }: { query: { isPending: boolean; error: Error | null; refetch: () => Promise<unknown> } }) {
  if (query.error) return (
    <div role="alert" className="flex flex-wrap items-center gap-3 py-4 text-sm text-danger">
      <span>{query.error instanceof ApiError ? query.error.message : '정보를 불러오지 못했습니다.'}</span>
      <button className="btn btn-secondary min-h-11" onClick={() => void query.refetch()}>다시 시도</button>
    </div>
  )
  if (query.isPending) return <div role="status" className="py-8 text-sm text-n-500">불러오는 중...</div>
  return null
}

export function LoadMore({ query }: { query: { hasNextPage: boolean; isFetching: boolean; isFetchingNextPage: boolean; fetchNextPage: () => Promise<unknown> } }) {
  if (!query.hasNextPage) return null
  return (
    <button className="btn btn-secondary min-h-11 self-center" disabled={query.isFetching} onClick={() => void query.fetchNextPage()}>
      {query.isFetchingNextPage ? '불러오는 중...' : '대여 내역 더 보기'}
    </button>
  )
}

export function Chips<T extends string>({ items, value, onChange }: { items: [T, string, number?][]; value: T; onChange: (v: T) => void }) {
  return (
    <div className="flex flex-wrap gap-1.5">
      {items.map(([key, label, count]) => {
        const on = key === value
        return (
          <button
            key={key}
            onClick={() => onChange(key)}
            className="flex cursor-pointer items-center gap-1.5 rounded-[10px] bg-transparent px-[11px] py-[5px] font-[inherit] text-sm hover:bg-n-900"
            style={{ border: `1px solid ${on ? 'var(--color-accent)' : 'var(--color-neutral-700)'}`, color: on ? 'var(--color-accent-300)' : 'var(--color-neutral-300)' }}
          >
            {label}
            {count !== undefined && <span className="text-xs text-n-500">{count}</span>}
          </button>
        )
      })}
    </div>
  )
}
