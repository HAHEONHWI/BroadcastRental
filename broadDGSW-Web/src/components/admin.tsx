import type { ReactNode } from 'react'
import { Navigate } from 'react-router'
import { useApp } from '../auth/AppContext'

/** 관리자가 아니면 홈으로 보낸다. 실제 권한 검사는 백엔드가 한다. */
export function AdminOnly({ children }: { children: ReactNode }) {
  const { user, ready } = useApp()
  if (!ready) return null
  if (user?.role !== 'ADMIN') return <Navigate to="/" replace />
  return <>{children}</>
}

export function Panel({ title, children, className = '' }: { title?: ReactNode; children: ReactNode; className?: string }) {
  return (
    <section className={`flex min-w-0 flex-col gap-2 rounded-2xl bg-surface p-[18px] ${className}`}>
      {title && <h4 className="m-0 text-[clamp(18px,1.36vw,18px)] font-bold">{title}</h4>}
      {children}
    </section>
  )
}

/** 표를 감싸는 회색 상자 (가로 스크롤 포함) */
export function TableBox({ children, minWidth }: { children: ReactNode; minWidth: number }) {
  return (
    <div className="overflow-x-auto rounded-2xl bg-surface px-3.5 py-1.5">
      <table className="table" style={{ minWidth }}>
        {children}
      </table>
    </div>
  )
}

export function Switch({ on, onChange, label, disabled }: { on: boolean; onChange: () => void; label: string; disabled?: boolean }) {
  return (
    <button
      onClick={onChange}
      role="switch"
      aria-checked={on}
      aria-label={label}
      disabled={disabled}
      className="relative h-5 w-9 flex-none cursor-pointer rounded-full p-0"
      style={{ border: `1px solid ${on ? 'var(--color-accent)' : 'var(--color-neutral-700)'}`, background: on ? 'var(--color-accent)' : 'var(--color-neutral-900)' }}
    >
      <span className="absolute top-0.5 h-3.5 w-3.5 rounded-full transition-[left] duration-150" style={{ left: on ? 18 : 2, background: on ? '#fff' : 'var(--color-neutral-600)' }} />
    </button>
  )
}

export function ConfirmDialog({ message, onConfirm, onClose }: { message: string; onConfirm: () => void; onClose: () => void }) {
  return (
    <div className="dialog-backdrop" onMouseDown={(e) => e.target === e.currentTarget && onClose()}>
      <div className="dialog" role="alertdialog" aria-modal="true" aria-label="확인">
        <span className="dialog-title">확인</span>
        <div className="text-sm text-n-300">{message}</div>
        <div className="mt-1.5 flex justify-end gap-2">
          <button className="btn btn-secondary" onClick={onClose}>닫기</button>
          <button className="btn btn-primary" onClick={() => { onConfirm(); onClose() }}>확인</button>
        </div>
      </div>
    </div>
  )
}

export function SubTabs<T extends string>({ items, value, onChange }: { items: [T, string][]; value: T; onChange: (v: T) => void }) {
  return (
    <div className="flex flex-wrap gap-1.5">
      {items.map(([k, label]) => (
        <button
          key={k}
          onClick={() => onChange(k)}
          aria-pressed={k === value}
          className="cursor-pointer rounded-[10px] bg-transparent px-3 py-1.5 font-[inherit] text-sm hover:bg-n-900"
          style={{ border: `1px solid ${k === value ? 'var(--color-accent)' : 'var(--color-divider)'}`, color: k === value ? 'var(--color-accent)' : 'var(--color-neutral-300)' }}
        >
          {label}
        </button>
      ))}
    </div>
  )
}
