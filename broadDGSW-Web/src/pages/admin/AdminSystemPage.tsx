import { Buildings, Check, MagnifyingGlass, Minus, Plus, Trash, TreeStructure, UserCheck, X } from '@phosphor-icons/react'
import { useState } from 'react'
import { useSearchParams } from 'react-router'
import { adminApi } from '../../api/client'
import { useAdminAction, useAdminDepartments, useAuditLogs, useMembers, useSignupRequests } from '../../api/adminQueries'
import type { AdminUser, Member, Role } from '../../api/types'
import { useApp } from '../../auth/AppContext'
import { AdminOnly, ConfirmDialog, Panel, Switch, TableBox } from '../../components/admin'
import { Empty, PageHeader, Tabs } from '../../components/ui'
import { dot, localDate } from '../../lib/format'
import { NOTIFY_CHANNELS, NOTIFY_SETTINGS } from '../../mocks/admin'
import { ORG_NAME } from '../../mocks/data'

type Tab = 'signup' | 'users' | 'org' | 'perm' | 'notify' | 'audit'
const ROLE_LABEL: Record<Role, string> = { USER: '유저', ADMIN: '관리자' }

const memberCount = (members: Member[], dept: string) => members.filter((m) => m.status === 'ACTIVE' && (m.dept === dept || m.dept.startsWith(`${dept} `))).length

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
  const { data: members = [] } = useMembers()
  const { user } = useApp()
  const [q, setQ] = useState('')
  const setRole = useAdminAction(adminApi.setRole, ({ role }) => `권한을 ${ROLE_LABEL[role]}(으)로 바꿨습니다`)
  const toggle = useAdminAction(adminApi.toggleActive)
  const rows = members.filter((m) => m.status === 'ACTIVE' && (!q.trim() || [m.name, m.loginId, m.dept].some((v) => v.includes(q.trim()))))
  return (
    <>
      <div className="relative">
        <MagnifyingGlass size={18} className="pointer-events-none absolute top-1/2 left-3.5 -translate-y-1/2" />
        <input className="input input-soft pl-10 text-base" value={q} onChange={(e) => setQ(e.target.value)} placeholder="이름, 아이디, 부서" aria-label="사용자 검색" />
      </div>
      <TableBox minWidth={760}>
        <thead><tr><th>이름</th><th>아이디</th><th>부서 · 직위</th><th className="w-[140px]">권한</th><th>최근 접속</th><th>계정 활성</th></tr></thead>
        <tbody>
          {rows.map((m) => (
            <tr key={m.loginId}>
              <td>{m.name}</td>
              <td className="text-n-400">{m.loginId}</td>
              <td>{m.dept}{m.position ? ` · ${m.position}` : ''}</td>
              <td>
                <select className="input min-h-8 px-2 py-1" value={m.role} disabled={m.name === user?.name} onChange={(e) => setRole.mutate({ loginId: m.loginId, role: e.target.value as Role })} aria-label={`${m.name} 권한`}>
                  <option value="USER">유저</option>
                  <option value="ADMIN">관리자</option>
                </select>
              </td>
              <td className="text-sm text-n-400">{m.lastLogin}</td>
              <td><Switch on={m.active} onChange={() => toggle.mutate(m.loginId)} label={`${m.name} 계정 활성`} /></td>
            </tr>
          ))}
        </tbody>
      </TableBox>
    </>
  )
}

function OrgTab() {
  const { data: departments = [] } = useAdminDepartments()
  const { data: members = [] } = useMembers()
  const [name, setName] = useState('')
  const [parentId, setParentId] = useState('')
  const add = useAdminAction(adminApi.addDepartment, '부서를 추가했습니다')
  const del = useAdminAction(adminApi.deleteDepartment, '부서를 삭제했습니다')
  const row = (id: number, label: string, full: string, depth: number) => (
    <div key={id} className="flex items-center gap-2.5 py-[9px] shadow-[inset_0_-1px_0_var(--color-divider)]" style={{ paddingLeft: depth * 28 }}>
      {depth === 0 ? <Buildings size={17} color="var(--color-accent)" /> : <TreeStructure size={17} color="var(--color-accent)" />}
      <span className="flex-1 text-[15px]" style={{ fontWeight: depth === 0 ? 600 : 400 }}>{label}</span>
      <span className="w-12 text-right text-[13px] text-n-500">{memberCount(members, full)}명</span>
      <button className="btn btn-ghost text-n-500" onClick={() => del.mutate(id)} aria-label={`${label} 삭제`}><Trash /></button>
    </div>
  )
  return (
    <div className="grid grid-cols-[repeat(auto-fit,minmax(min(100%,340px),1fr))] items-start gap-4">
      <Panel title={ORG_NAME}>
        {departments.map((d) => [row(d.id, d.name, d.name, 0), ...d.children.map((c) => row(c.id, c.name, `${d.name} ${c.name}`, 1))])}
      </Panel>
      <Panel title="부서 추가">
        <p className="m-0 text-sm text-n-400">하위 부서가 있는 부서는 회원가입 때 하위 부서와 세부 직위를 함께 입력받습니다.</p>
        <div className="field"><label htmlFor="org-parent">상위 부서</label>
          <select id="org-parent" className="input" value={parentId} onChange={(e) => setParentId(e.target.value)}>
            <option value="">없음 (최상위 부서)</option>
            {departments.map((d) => <option key={d.id} value={d.id}>{d.name}</option>)}
          </select>
        </div>
        <div className="field"><label htmlFor="org-name">부서 이름</label><input id="org-name" className="input" value={name} onChange={(e) => setName(e.target.value)} placeholder="예: 3학년부" /></div>
        <button className="btn btn-primary self-start" disabled={!name.trim()} onClick={() => add.mutate({ name: name.trim(), parentId: parentId ? Number(parentId) : undefined }, { onSuccess: () => setName('') })}><Plus />추가</button>
      </Panel>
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

function NotifyTab() {
  const { showToast } = useApp()
  const [settings, setSettings] = useState(NOTIFY_SETTINGS)
  const [channels, setChannels] = useState(NOTIFY_CHANNELS)
  return (
    <div className="grid grid-cols-[repeat(auto-fit,minmax(min(100%,340px),1fr))] items-start gap-4">
      <section className="flex flex-col rounded-2xl bg-surface px-[18px] py-2">
        {settings.map((t, i) => (
          <div key={t.label} className="flex items-center gap-3 py-3 shadow-[inset_0_-1px_0_var(--color-divider)]">
            <div className="flex flex-1 flex-col"><span className="text-[15px]">{t.label}</span><span className="text-[13px] text-n-400">{t.desc}</span></div>
            <Switch on={t.on} label={t.label} onChange={() => setSettings(settings.map((x, j) => (j === i ? { ...x, on: !x.on } : x)))} />
          </div>
        ))}
      </section>
      <Panel title="발송 채널">
        {channels.map((t, i) => (
          <div key={t.label} className="flex items-center justify-between py-2">
            <span className="text-[15px]">{t.label}</span>
            <Switch on={t.on} label={t.label} onChange={() => setChannels(channels.map((x, j) => (j === i ? { ...x, on: !x.on } : x)))} />
          </div>
        ))}
        <button className="btn btn-primary mt-1.5 self-start" onClick={() => showToast('알림 설정을 저장했습니다')}>저장</button>
      </Panel>
    </div>
  )
}

function AuditTab() {
  const { data: logs = [] } = useAuditLogs()
  return (
    <TableBox minWidth={760}>
      <thead><tr><th>일시</th><th>사용자</th><th>구분</th><th>내용</th><th>IP</th></tr></thead>
      <tbody>
        {logs.map((l, i) => (
          <tr key={`${l.at}-${i}`}>
            <td className="text-sm whitespace-nowrap text-n-400 tabular-nums">{l.at}</td>
            <td>{l.user}</td>
            <td><span className="tag tag-neutral">{l.type}</span></td>
            <td>{l.message}</td>
            <td className="text-sm text-n-500">{l.ip}</td>
          </tr>
        ))}
      </tbody>
    </TableBox>
  )
}

export function AdminSystemPage() {
  const [params, setParams] = useSearchParams()
  const tab = (params.get('tab') as Tab) ?? 'signup'
  const { data: signups } = useSignupRequests()
  return (
    <AdminOnly>
      <PageHeader title="시스템 관리" roleTag="관리자" desc="가입 승인과 사용자, 부서, 권한, 알림 정책을 설정합니다." />
      <Tabs
        tabs={[
          ['signup', '가입 승인', signups?.totalElements ?? 0],
          ['users', '사용자 관리'],
          ['org', '부서 / 조직'],
          ['perm', '권한 관리'],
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
      {tab === 'notify' && <NotifyTab />}
      {tab === 'audit' && <AuditTab />}
    </AdminOnly>
  )
}
