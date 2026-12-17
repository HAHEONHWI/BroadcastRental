import { ArrowDown, ArrowUp, Buildings, Check, Copy, Key, MagnifyingGlass, Minus, PencilSimple, Plus, Stamp, Trash, TreeStructure, UserCheck, X } from '@phosphor-icons/react'
import { useEffect, useState } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { useSearchParams } from 'react-router'
import { adminApi } from '../../api/client'
import { useAdminAction, useAdminDepartments, useAdminUsers, useAuditLogs, useNotificationSettings, useSignupRequests } from '../../api/adminQueries'
import { useNotices } from '../../api/queries'
import type { AdminDepartment, AdminUser, Approver, Notice, NotificationSettings, Role } from '../../api/types'
import { useApp } from '../../auth/AppContext'
import { AdminOnly, ConfirmDialog, Panel, Switch, TableBox } from '../../components/admin'
import { ApproverPicker } from '../../components/ApproverPicker'
import { Empty, PageHeader, QueryFeedback, Tabs } from '../../components/ui'
import { ORG_NAME } from '../../lib/constants'
import { approverLabel } from '../../lib/approval'
import { dot, localDate } from '../../lib/format'

type Tab = 'signup' | 'users' | 'org' | 'perm' | 'notice' | 'notify' | 'audit'
const ROLE_LABEL: Record<Role, string> = { USER: '유저', ADMIN: '관리자' }

/** 서버 시각을 "10.27 14:05" 로 */
const shortTime = (instant: string) => {
  const d = new Date(instant)
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${pad(d.getMonth() + 1)}.${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`
}

function SignupTab() {
  const { data, isPending } = useSignupRequests()
  const [rejecting, setRejecting] = useState<AdminUser | null>(null)
  const approve = useAdminAction(adminApi.approveUser, '가입을 승인했습니다')
  const reject = useAdminAction(adminApi.rejectUser, '가입을 거절했습니다')
  const busy = approve.isPending || reject.isPending
  const pending = data?.content ?? []
  return (
    <>
      <TableBox minWidth={760}>
        <thead><tr><th>이름</th><th>아이디</th><th>부서</th><th>세부 직위</th><th>신청일</th><th className="text-right">처리</th></tr></thead>
        <tbody>
          {pending.map((m) => (
            <tr key={m.id}>
              <td>{m.name}</td>
              <td className="text-n-400">{m.loginId}</td>
              <td>{m.departmentName ?? '-'}</td>
              <td>{m.position ?? '-'}</td>
              <td className="text-sm text-n-400">{dot(localDate(m.createdAt))}</td>
              <td>
                <div className="flex justify-end gap-1">
                  <button className="btn btn-secondary px-2.5 py-1 text-[13px]" disabled={busy} onClick={() => setRejecting(m)}><X />거절</button>
                  <button className="btn btn-primary px-2.5 py-1 text-[13px]" disabled={busy} onClick={() => approve.mutate(m.id)}><UserCheck />승인</button>
                </div>
              </td>
            </tr>
          ))}
        </tbody>
      </TableBox>
      {!isPending && pending.length === 0 && <Empty>승인을 기다리는 가입 신청이 없습니다.</Empty>}
      {rejecting && (
        <ConfirmDialog
          message={`${rejecting.name}(${rejecting.loginId})님의 가입을 거절할까요? 거절하면 이 아이디로 로그인할 수 없습니다.`}
          onConfirm={() => reject.mutate(rejecting.id)}
          onClose={() => setRejecting(null)}
        />
      )}
    </>
  )
}

function UsersTab() {
  const { user } = useApp()
  const [q, setQ] = useState('')
  const [query, setQuery] = useState('')
  // 글자를 칠 때마다 부르지 않도록 잠깐 기다렸다가 검색한다
  useEffect(() => {
    const t = window.setTimeout(() => setQuery(q.trim()), 250)
    return () => window.clearTimeout(t)
  }, [q])
  const { data } = useAdminUsers(query)
  const rows = data?.content ?? []
  const setRole = useAdminAction(adminApi.setRole, ({ role }) => `권한을 ${ROLE_LABEL[role]}(으)로 바꿨습니다 · 그 사용자는 다시 로그인해야 합니다`)
  const setActive = useAdminAction(adminApi.setActive, ({ active }) => (active ? '계정을 활성화했습니다' : '계정을 비활성화했습니다 · 로그인 중이면 로그아웃됩니다'))
  const [resetting, setResetting] = useState<AdminUser | null>(null)
  const [issued, setIssued] = useState<{ user: AdminUser; password: string } | null>(null)
  const reset = useAdminAction(adminApi.resetPassword)
  return (
    <>
      <div className="relative">
        <MagnifyingGlass size={18} className="pointer-events-none absolute top-1/2 left-3.5 -translate-y-1/2" />
        <input className="input input-soft pl-10 text-base" value={q} onChange={(e) => setQ(e.target.value)} placeholder="이름, 아이디" aria-label="사용자 검색" />
      </div>
      <TableBox minWidth={760}>
        <thead><tr><th>이름</th><th>아이디</th><th>부서 · 직위</th><th className="w-[140px]">권한</th><th>최근 접속</th><th>계정 활성</th><th>비밀번호</th></tr></thead>
        <tbody>
          {rows.map((m) => {
            const me = m.id === user?.id
            return (
              <tr key={m.id}>
                <td>{m.name}{me && <span className="ml-1.5 text-[13px] text-n-500">(나)</span>}</td>
                <td className="text-n-400">{m.loginId}</td>
                <td>{m.departmentName ?? '-'}{m.position ? ` · ${m.position}` : ''}</td>
                <td>
                  <select className="input min-h-8 px-2 py-1" value={m.role} disabled={me} onChange={(e) => setRole.mutate({ id: m.id, role: e.target.value as Role })} aria-label={`${m.name} 권한`}>
                    <option value="USER">유저</option>
                    <option value="ADMIN">관리자</option>
                  </select>
                </td>
                <td className="text-sm text-n-400">{m.lastLoginAt ? shortTime(m.lastLoginAt) : '-'}</td>
                <td>{me ? <span className="text-sm text-n-500">-</span> : <Switch on={m.active} onChange={() => setActive.mutate({ id: m.id, active: !m.active })} label={`${m.name} 계정 활성`} />}</td>
                <td>{me ? <span className="text-sm text-n-500">-</span> : <button className="btn btn-secondary whitespace-nowrap px-2.5 py-1 text-[13px]" onClick={() => setResetting(m)} aria-label={`${m.name} 비밀번호 초기화`}><Key />초기화</button>}</td>
              </tr>
            )
          })}
        </tbody>
      </TableBox>
      {data && rows.length === 0 && <Empty>{query ? '검색 결과가 없습니다.' : '승인된 사용자가 없습니다.'}</Empty>}
      {resetting && (
        <ConfirmDialog
          message={`${resetting.name}(${resetting.loginId})님의 비밀번호를 임시 비밀번호로 바꿉니다. 지금 로그인 중이면 로그아웃됩니다.`}
          onConfirm={() => { const u = resetting; reset.mutate(u.id, { onSuccess: (password) => setIssued({ user: u, password }) }) }}
          onClose={() => setResetting(null)}
        />
      )}
      {issued && <TemporaryPasswordDialog name={issued.user.name} password={issued.password} onClose={() => setIssued(null)} />}
      {data && data.totalElements > rows.length && <p className="m-0 text-[13px] text-n-500">{data.totalElements}명 중 {rows.length}명을 보여줍니다. 이름이나 아이디로 검색하세요.</p>}
    </>
  )
}

/** 임시 비밀번호는 이 창에서 한 번만 보여 준다. 사용자에게 직접 전달한다 */
function TemporaryPasswordDialog({ name, password, onClose }: { name: string; password: string; onClose: () => void }) {
  const { showToast } = useApp()
  const copy = () => navigator.clipboard.writeText(password).then(() => showToast('복사했습니다'), () => showToast('복사하지 못했습니다. 직접 적어 주세요'))
  return (
    <div className="dialog-backdrop">
      <div className="dialog" role="dialog" aria-modal="true" aria-label="임시 비밀번호">
        <span className="dialog-title">임시 비밀번호</span>
        <div className="text-sm text-n-300">{name}님에게 아래 비밀번호를 전달하세요. 이 창을 닫으면 다시 볼 수 없습니다. 로그인하면 새 비밀번호로 바꾸라고 안내합니다.</div>
        <div className="flex items-center gap-2 rounded-xl bg-n-900 px-4 py-3">
          <code className="flex-1 font-mono text-lg tracking-wider select-all">{password}</code>
          <button className="btn btn-secondary px-2.5 py-1 text-[13px]" onClick={copy}><Copy />복사</button>
        </div>
        <div className="mt-1.5 flex justify-end"><button className="btn btn-primary" onClick={onClose}>확인</button></div>
      </div>
    </div>
  )
}

function OrgTab() {
  const query = useAdminDepartments()
  const { data: departments = [] } = query
  const qc = useQueryClient()
  const [name, setName] = useState('')
  const [parentId, setParentId] = useState('')
  const [renaming, setRenaming] = useState<{ id: number; name: string } | null>(null)
  const [lineOf, setLineOf] = useState<{ department: AdminDepartment; fullName: string } | null>(null)
  const add = useAdminAction(adminApi.addDepartment, '부서를 추가했습니다')
  const rename = useAdminAction(adminApi.renameDepartment, '부서 이름을 바꿨습니다')
  const del = useAdminAction(adminApi.deleteDepartment, '부서를 삭제했습니다')
  const urgent = useAdminAction(adminApi.setDepartmentUrgentRental, ({ allowed }) => allowed ? '긴급대여를 허용했습니다' : '긴급대여를 차단했습니다')
  const row = (department: AdminDepartment, depth: number, fullName = department.name) => {
    const { id, name: label, userCount: count } = department
    return (
    <div key={id} className="flex flex-wrap items-center gap-2.5 py-[9px] shadow-[inset_0_-1px_0_var(--color-divider)]" style={{ paddingLeft: depth * 28 }}>
      {depth === 0 ? <Buildings size={17} color="var(--color-accent)" /> : <TreeStructure size={17} color="var(--color-accent)" />}
      {renaming?.id === id ? (
        <form className="flex flex-1 gap-1.5" onSubmit={(e) => { e.preventDefault(); if (renaming.name.trim()) rename.mutate({ id, name: renaming.name.trim() }, { onSuccess: () => setRenaming(null) }) }}>
          <input className="input min-h-8 py-1" value={renaming.name} onChange={(e) => setRenaming({ id, name: e.target.value })} aria-label="새 부서 이름" autoFocus />
          <button className="btn btn-primary px-2.5 py-1 text-[13px]">저장</button>
          <button type="button" className="btn btn-ghost px-2 py-1 text-[13px]" onClick={() => setRenaming(null)}>취소</button>
        </form>
      ) : (
        <span className="flex-1 text-[15px]" style={{ fontWeight: depth === 0 ? 600 : 400 }}>{label}</span>
      )}
      <span className="flex min-h-11 items-center gap-2 text-[13px] text-n-400">
        긴급대여
        <Switch label={`${fullName} 긴급대여 허용`} on={department.urgentRentalAllowed} disabled={urgent.isPending}
          onChange={() => urgent.mutate({ id, allowed: !department.urgentRentalAllowed }, { onSuccess: () => { void qc.invalidateQueries({ queryKey: ['me'] }) } })} />
      </span>
      <button className="btn btn-ghost min-h-11 gap-1 px-2 text-[13px] text-n-400" onClick={() => setLineOf({ department, fullName })} aria-label={`${fullName} 결재선 설정`}>
        <Stamp size={16} />
        결재선 {department.approvers.length ? department.approvers.map((a) => a.name).join(' → ') : '없음'}
      </button>
      <span className="w-12 text-right text-[13px] text-n-500">{count}명</span>
      <button className="btn btn-ghost text-n-500" onClick={() => setRenaming({ id, name: label })} aria-label={`${label} 이름 바꾸기`}><PencilSimple /></button>
      <button className="btn btn-ghost text-n-500" onClick={() => del.mutate(id)} aria-label={`${label} 삭제`}><Trash /></button>
    </div>
    )
  }
  return (
    <div className="grid grid-cols-[repeat(auto-fit,minmax(min(100%,340px),1fr))] items-start gap-4">
      <Panel title={ORG_NAME}>
        <p className="m-0 text-sm text-n-400">긴급대여는 기본 불가입니다. 허용한 부서의 직접 소속 사용자만 신청할 수 있으며, 하위 부서는 각각 설정하세요.</p>
        <p className="m-0 text-sm text-n-400">결재선은 그 부서에 직접 소속된 사용자의 일반대여 신청서에 순서대로 들어갑니다. 결재선이 끝나면 방송실이 최종 승인하고, 결재선이 없으면 바로 방송실 승인으로 갑니다.</p>
        <QueryFeedback query={query} />
        {departments.map((d) => [row(d, 0), ...d.children.map((c) => row(c, 1, `${d.name} ${c.name}`))])}
      </Panel>
      <Panel title="부서 추가">
        <p className="m-0 text-sm text-n-400">하위 부서가 있는 부서는 회원가입 때 하위 부서와 세부 직위를 함께 입력받습니다. 부서는 두 단계까지 만들 수 있습니다.</p>
        <div className="field"><label htmlFor="org-parent">상위 부서</label>
          <select id="org-parent" className="input" value={parentId} onChange={(e) => setParentId(e.target.value)}>
            <option value="">없음 (최상위 부서)</option>
            {departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
          </select>
        </div>
        <div className="field"><label htmlFor="org-name">부서 이름</label><input id="org-name" className="input" value={name} onChange={(e) => setName(e.target.value)} placeholder="예: 3학년부" /></div>
        <button className="btn btn-primary self-start" disabled={!name.trim()} onClick={() => add.mutate({ name: name.trim(), parentId: parentId ? Number(parentId) : undefined }, { onSuccess: () => setName('') })}><Plus />추가</button>
      </Panel>
      {lineOf && <ApprovalLineDialog key={lineOf.department.id} department={lineOf.department} fullName={lineOf.fullName} onClose={() => setLineOf(null)} />}
    </div>
  )
}

/** 부서 기본 결재선 편집. 위에서부터 결재 순서다 */
function ApprovalLineDialog({ department, fullName, onClose }: { department: AdminDepartment; fullName: string; onClose: () => void }) {
  const [line, setLine] = useState<Approver[]>(department.approvers)
  const save = useAdminAction(adminApi.setDepartmentApprovers, `${fullName} 결재선을 저장했습니다`)
  const move = (i: number, d: -1 | 1) => setLine((l) => {
    const next = [...l]
    ;[next[i], next[i + d]] = [next[i + d], next[i]]
    return next
  })
  return (
    <div className="dialog-backdrop" onMouseDown={(e) => e.target === e.currentTarget && onClose()}>
      <div className="dialog max-w-[520px]" role="dialog" aria-modal="true" aria-label={`${fullName} 결재선`}>
        <span className="dialog-title">{fullName} 결재선</span>
        <p className="m-0 text-sm text-n-400">신청자 본인은 자동으로 빠집니다. 이미 올라간 신청서의 결재선은 바뀌지 않습니다.</p>
        <ol className="m-0 flex list-none flex-col gap-1.5 p-0">
          {line.map((a, i) => (
            <li key={a.id} className="flex items-center gap-2 rounded-[10px] bg-surface px-3 py-1.5">
              <span className="w-5 flex-none text-center text-sm text-n-500">{i + 1}</span>
              <span className="flex min-w-0 flex-1 flex-col"><span className="text-[15px]">{a.name}</span><span className="text-[13px] text-n-500">{approverLabel(a) || '-'}</span></span>
              <button className="btn btn-ghost text-n-500" disabled={i === 0} onClick={() => move(i, -1)} aria-label={`${a.name} 위로`}><ArrowUp /></button>
              <button className="btn btn-ghost text-n-500" disabled={i === line.length - 1} onClick={() => move(i, 1)} aria-label={`${a.name} 아래로`}><ArrowDown /></button>
              <button className="btn btn-ghost text-n-500" onClick={() => setLine((l) => l.filter((x) => x.id !== a.id))} aria-label={`${a.name} 빼기`}><X /></button>
            </li>
          ))}
          <li className="flex items-center gap-2 rounded-[10px] bg-surface px-3 py-2 text-[15px]">
            <span className="w-5 flex-none text-center text-sm text-n-500">{line.length + 1}</span>
            방송실 <span className="text-[13px] text-n-500">관리자 · 최종 승인</span>
          </li>
        </ol>
        {line.length < 5 ? <ApproverPicker exclude={line.map((a) => a.id)} onPick={(a) => setLine((l) => [...l, a])} /> : <span className="text-[13px] text-n-500">결재자는 5명까지 지정할 수 있습니다.</span>}
        <div className="mt-1.5 flex justify-end gap-2">
          <button className="btn btn-secondary" onClick={onClose}>닫기</button>
          <button className="btn btn-primary" disabled={save.isPending} onClick={() => save.mutate({ id: department.id, userIds: line.map((a) => a.id) }, { onSuccess: onClose })}>저장</button>
        </div>
      </div>
    </div>
  )
}

const PERMS: [string, boolean][] = [
  ['장비 조회', true],
  ['대여신청', true],
  ['마이페이지', true],
  ['장비 관리', false],
  ['점검 / 수리', false],
  ['대여 관리 · 승인', false],
  ['통계 · 엑셀 다운로드', false],
  ['시스템 관리 · 가입 승인', false],
]

function PermTab() {
  return (
    <>
      <div className="max-w-[760px]">
        <TableBox minWidth={460}>
          <thead><tr><th>메뉴 · 기능</th><th className="text-center">유저</th><th className="text-center">관리자</th></tr></thead>
          <tbody>
            {PERMS.map(([label, user]) => (
              <tr key={label}>
                <td>{label}</td>
                <td className="text-center">{user ? <Check aria-label="허용" color="var(--color-accent)" /> : <Minus aria-label="불가" color="var(--color-neutral-600)" />}</td>
                <td className="text-center"><Check aria-label="허용" color="var(--color-accent)" /></td>
              </tr>
            ))}
          </tbody>
        </TableBox>
      </div>
      <p className="m-0 text-[13px] text-n-500">역할은 유저와 관리자 두 가지입니다. 사용자의 역할은 사용자 관리 탭에서 바꿉니다.</p>
    </>
  )
}

const NOTICE_TAGS = ['공지', '안내', '점검']

function NoticeTab() {
  const { data: notices = [] } = useNotices()
  const empty = { tag: '공지', title: '', body: '' }
  const [form, setForm] = useState<{ id?: number; tag: string; title: string; body: string }>(empty)
  const [deleting, setDeleting] = useState<Notice | null>(null)
  const save = useAdminAction(adminApi.saveNotice, ({ id }) => (id ? '공지를 수정했습니다' : '공지를 올렸습니다'))
  const del = useAdminAction(adminApi.deleteNotice, '공지를 삭제했습니다')
  return (
    <div className="grid grid-cols-[repeat(auto-fit,minmax(min(100%,340px),1fr))] items-start gap-4">
      <Panel title={form.id ? '공지 수정' : '공지 작성'}>
        <div className="grid grid-cols-[110px_1fr] gap-2.5">
          <div className="field"><label htmlFor="nt-tag">분류</label><select id="nt-tag" className="input" value={form.tag} onChange={(e) => setForm({ ...form, tag: e.target.value })}>{NOTICE_TAGS.map((t) => <option key={t}>{t}</option>)}</select></div>
          <div className="field"><label htmlFor="nt-title">제목</label><input id="nt-title" className="input" value={form.title} onChange={(e) => setForm({ ...form, title: e.target.value })} /></div>
        </div>
        <div className="field"><label htmlFor="nt-body">내용</label><textarea id="nt-body" className="input min-h-32" value={form.body} onChange={(e) => setForm({ ...form, body: e.target.value })} /></div>
        <div className="flex gap-2">
          <button className="btn btn-primary" disabled={!form.title.trim() || !form.body.trim()} onClick={() => save.mutate({ ...form, title: form.title.trim(), body: form.body.trim() }, { onSuccess: () => setForm(empty) })}>{form.id ? '수정' : '올리기'}</button>
          {form.id && <button className="btn btn-ghost" onClick={() => setForm(empty)}>취소</button>}
        </div>
      </Panel>
      <Panel title="공지 목록">
        {notices.map((n) => (
          <div key={n.id} className="flex items-center gap-2.5 py-2 shadow-[inset_0_-1px_0_var(--color-divider)]">
            <span className="tag tag-neutral flex-none">{n.tag}</span>
            <div className="flex min-w-0 flex-1 flex-col"><span className="truncate text-[15px]">{n.title}</span><span className="text-[13px] text-n-500">{n.date}</span></div>
            <button className="btn btn-ghost text-n-500" onClick={() => setForm({ id: n.id, tag: n.tag, title: n.title, body: n.body })} aria-label={`${n.title} 수정`}><PencilSimple /></button>
            <button className="btn btn-ghost text-n-500" onClick={() => setDeleting(n)} aria-label={`${n.title} 삭제`}><Trash /></button>
          </div>
        ))}
        {notices.length === 0 && <span className="py-2 text-sm text-n-500">공지가 없습니다.</span>}
      </Panel>
      {deleting && <ConfirmDialog message={`"${deleting.title}" 공지를 삭제합니다.`} onConfirm={() => del.mutate(deleting.id)} onClose={() => setDeleting(null)} />}
    </div>
  )
}

const NOTIFY_KINDS: [string, string, string][] = [
  ['return-due', '반납 예정 알림', '반납 예정일 하루 전 09:00에 발송'],
  ['overdue', '연체 알림', '연체로 바뀔 때와 관리자가 반납 독촉할 때 발송'],
  ['approval-request', '승인 요청 알림', '새 일반대여 신청이 들어오면 발송'],
  ['reservation-approved', '대여 승인 알림', '대여 승인이 확정되면 신청자에게 발송'],
  ['out-of-stock', '재고 소진 알림', '승인·긴급대여로 지금 빌릴 수 있는 수량이 0이 되면 발송'],
  ['repair-done', '수리 완료 알림', '수리를 완료 처리하면 발송'],
]

function NotifyTab() {
  const { data } = useNotificationSettings()
  const [draft, setDraft] = useState<NotificationSettings | null>(null)
  const save = useAdminAction(adminApi.saveNotificationSettings, '알림 설정을 저장했습니다')
  const s = draft ?? data
  if (!s) return null
  const toggle = (group: 'kinds' | 'channels', key: string) => setDraft({ ...s, [group]: { ...s[group], [key]: !s[group][key] } })
  return (
    <div className="grid grid-cols-[repeat(auto-fit,minmax(min(100%,340px),1fr))] items-start gap-4">
      <section className="flex flex-col rounded-2xl bg-surface px-[18px] py-2">
        {NOTIFY_KINDS.map(([key, label, desc]) => (
          <div key={key} className="flex items-center gap-3 py-3 shadow-[inset_0_-1px_0_var(--color-divider)]">
            <div className="flex flex-1 flex-col"><span className="text-[15px]">{label}</span><span className="text-[13px] text-n-400">{desc}</span></div>
            <Switch on={!!s.kinds[key]} label={label} onChange={() => toggle('kinds', key)} />
          </div>
        ))}
      </section>
      <Panel title="발송 채널">
        <div className="flex items-center justify-between py-2">
          <div className="flex flex-col"><span className="text-[15px]">Discord</span><span className="text-[13px] text-n-400">{s.discordConfigured ? '웹훅 연결됨' : '서버에 DISCORD_WEBHOOK_URL 이 없어 로그로만 남습니다'}</span></div>
          <Switch on={!!s.channels.discord} label="Discord" onChange={() => toggle('channels', 'discord')} />
        </div>
        <div className="flex items-center justify-between py-2">
          <div className="flex flex-col"><span className="text-[15px]">이메일</span><span className="text-[13px] text-n-400">{s.mailConfigured ? '신청자·관리자 메일로 발송' : '서버에 SMTP_HOST 가 없어 보내지 않습니다'}</span></div>
          <Switch on={!!s.channels.email} label="이메일" onChange={() => toggle('channels', 'email')} />
        </div>
        <button className="btn btn-primary mt-1.5 self-start" disabled={!draft || save.isPending} onClick={() => save.mutate({ kinds: s.kinds, channels: s.channels }, { onSuccess: () => setDraft(null) })}>저장</button>
      </Panel>
    </div>
  )
}

const AUDIT_TYPES = ['', '로그인', '대여', '장비', '권한', '부서', '공지', '알림']

function AuditTab() {
  const [type, setType] = useState('')
  const { data } = useAuditLogs(type)
  const logs = data?.content ?? []
  return (
    <>
      <div className="flex flex-wrap gap-1.5">
        {AUDIT_TYPES.map((t) => (
          <button key={t || 'all'} onClick={() => setType(t)} aria-pressed={type === t} className="cursor-pointer rounded-[10px] bg-transparent px-3 py-1.5 font-[inherit] text-sm hover:bg-n-900" style={{ border: `1px solid ${type === t ? 'var(--color-accent)' : 'var(--color-divider)'}`, color: type === t ? 'var(--color-accent)' : 'var(--color-neutral-300)' }}>
            {t || '전체'}
          </button>
        ))}
      </div>
      <TableBox minWidth={760}>
        <thead><tr><th>일시</th><th>사용자</th><th>구분</th><th>내용</th><th>IP</th></tr></thead>
        <tbody>
          {logs.map((l) => (
            <tr key={l.id}>
              <td className="text-sm whitespace-nowrap text-n-400 tabular-nums">{shortTime(l.at)}</td>
              <td>{l.userName ?? '시스템'}</td>
              <td><span className="tag tag-neutral">{l.type}</span></td>
              <td>{l.message}</td>
              <td className="text-sm text-n-500">{l.ip ?? '-'}</td>
            </tr>
          ))}
        </tbody>
      </TableBox>
      {data && logs.length === 0 && <Empty>기록이 없습니다.</Empty>}
      {data && data.totalElements > logs.length && <p className="m-0 text-[13px] text-n-500">최근 {logs.length}건을 보여줍니다 (전체 {data.totalElements}건).</p>}
    </>
  )
}

export function AdminSystemPage() {
  const [params, setParams] = useSearchParams()
  const tab = (params.get('tab') as Tab) ?? 'signup'
  const { data: signups } = useSignupRequests()
  return (
    <AdminOnly>
      <PageHeader title="시스템 관리" roleTag="관리자" desc="가입 승인과 사용자, 부서, 권한, 공지, 알림 정책을 설정합니다." />
      <Tabs
        tabs={[
          ['signup', '가입 승인', signups?.totalElements ?? 0],
          ['users', '사용자 관리'],
          ['org', '부서 / 조직'],
          ['perm', '권한 관리'],
          ['notice', '공지 관리'],
          ['notify', '알림 설정'],
          ['audit', '감사 로그'],
        ]}
        value={tab}
        onChange={(t) => setParams({ tab: t }, { replace: true })}
      />
      {tab === 'signup' && <SignupTab />}
      {tab === 'users' && <UsersTab />}
      {tab === 'org' && <OrgTab />}
      {tab === 'perm' && <PermTab />}
      {tab === 'notice' && <NoticeTab />}
      {tab === 'notify' && <NotifyTab />}
      {tab === 'audit' && <AuditTab />}
    </AdminOnly>
  )
}
