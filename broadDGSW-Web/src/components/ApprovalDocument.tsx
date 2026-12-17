import type { ReactNode } from 'react'
import type { AdminReservation } from '../api/types'
import type { StampEntry } from '../lib/approval'
import { RENTAL_TAG } from '../lib/format'

/** 결재 문서 상단의 결재란. 칸이 많으면 가로로 넘긴다 */
export function ApprovalStamps({ entries }: { entries: StampEntry[] }) {
  return (
    <div className="overflow-x-auto" role="group" aria-label="결재란">
      <table className="border-collapse text-center text-[13px]">
        <tbody>
          <tr>
            {entries.map((e) => (
              <th key={e.key} scope="col" className="min-w-[76px] border border-solid border-n-700 bg-n-900 px-2 py-1 font-normal text-n-400">{e.role}</th>
            ))}
          </tr>
          <tr>
            {entries.map((e) => (
              <td key={e.key} className="h-[74px] border border-solid border-n-700 px-1.5 align-middle" style={{ background: e.current ? 'var(--color-accent-900)' : '#fff' }}>
                <div className="flex flex-col items-center gap-1">
                  {e.stamp ? (
                    <span
                      className="grid h-9 w-9 place-items-center rounded-full border-2 border-solid text-xs font-bold"
                      style={{ color: e.stamp === '반려' ? 'var(--color-danger)' : 'var(--color-accent)', borderColor: 'currentColor' }}
                    >
                      {e.stamp}
                    </span>
                  ) : (
                    <span className="grid h-9 place-items-center text-xs text-n-500">{e.current ? '결재 차례' : e.skipped ? '생략' : ''}</span>
                  )}
                  <span className="text-[13px] leading-tight text-ink">{e.name}</span>
                </div>
              </td>
            ))}
          </tr>
          <tr>
            {entries.map((e) => (
              <td key={e.key} className="border border-solid border-n-700 px-1.5 py-1 text-xs text-n-500">
                {e.sub ?? ''}
                {e.date && <div>{e.date}</div>}
              </td>
            ))}
          </tr>
        </tbody>
      </table>
    </div>
  )
}

/** 전자결재 문서 한 장: 제목, 결재란, 신청 내용, 결재 의견 */
export function ApprovalDocument({ no, status, entries, fields, comments = [], footer }: {
  no?: string
  status?: AdminReservation['status']
  entries: StampEntry[]
  fields: [string, ReactNode][]
  comments?: { key: string; name: string; mark: string; text: string }[]
  footer?: ReactNode
}) {
  return (
    <article aria-label="장비 대여 신청서" className="flex min-w-0 flex-col gap-4 rounded-2xl bg-white p-[clamp(16px,2.08vw,24px)] shadow-[0_0_0_1px_#eceef2]">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div className="flex flex-col gap-1">
          <span className="text-xs tracking-[0.06em] text-n-500">전자결재{no ? ` · ${no}` : ''}</span>
          <h3 className="m-0 text-[22px]">장비 대여 신청서</h3>
          {status && <span className={`${RENTAL_TAG[status]} self-start`}>{status}</span>}
        </div>
        <ApprovalStamps entries={entries} />
      </div>
      <dl className="m-0 grid grid-cols-[repeat(auto-fit,minmax(min(100%,300px),1fr))] border-t border-solid border-n-700">
        {fields.map(([k, v]) => (
          <div key={k} className="grid grid-cols-[100px_1fr] border-b border-solid border-n-800 text-[15px]">
            <dt className="bg-n-900 px-3 py-2.5 text-sm text-n-400">{k}</dt>
            <dd className="m-0 min-w-0 px-3 py-2.5 break-words">{v}</dd>
          </div>
        ))}
      </dl>
      {comments.length > 0 && (
        <section aria-label="결재 의견" className="flex flex-col gap-1.5">
          <h4 className="m-0 text-sm font-semibold">결재 의견</h4>
          {comments.map((c) => (
            <p key={c.key} className="m-0 rounded-[10px] bg-surface px-3 py-2 text-sm">
              <span className="text-n-400">{c.name} · {c.mark}</span> {c.text}
            </p>
          ))}
        </section>
      )}
      {footer}
    </article>
  )
}
