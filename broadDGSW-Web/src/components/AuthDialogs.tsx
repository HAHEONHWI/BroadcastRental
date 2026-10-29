import { Eye, EyeSlash, WarningCircle, X } from '@phosphor-icons/react'
import { useState, type FormEvent } from 'react'
import { ApiError, api } from '../api/client'
import { useDepartments } from '../api/queries'
import { useApp } from '../auth/AppContext'
import logo from '../assets/dgsw-logo.png'
import { ORG_NAME } from '../lib/constants'

export function ErrorLine({ message }: { message: string }) {
  return (
    <span className="flex items-center gap-1.5 text-sm text-danger">
      <WarningCircle size={16} />
      {message}
    </span>
  )
}

function Shell({ title, children, onClose, showLogo }: { title: string; children: React.ReactNode; onClose: () => void; showLogo?: boolean }) {
  return (
    <div className="dialog-backdrop" onMouseDown={(e) => e.target === e.currentTarget && onClose()}>
      <div className="dialog max-[899px]:h-full max-[899px]:max-h-none max-[899px]:w-full max-[899px]:rounded-none" role="dialog" aria-modal="true" aria-label={title} style={{ gap: 16 }}>
        <div className="flex items-start justify-between">
          <div className="flex flex-col gap-2.5">
            {showLogo && <img src={logo} alt="DGSW" className="h-[26px] w-auto self-start" />}
            <span className="dialog-title">{title}</span>
          </div>
          <button className="btn btn-icon btn-ghost text-n-500" onClick={onClose} aria-label="닫기">
            <X size={18} />
          </button>
        </div>
        {children}
      </div>
    </div>
  )
}

function LoginDialog() {
  const { login, openModal, showToast } = useApp()
  const [form, setForm] = useState({ id: '', pw: '' })
  const [showPw, setShowPw] = useState(false)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    setBusy(true)
    setError('')
    try {
      await login(form.id.trim(), form.pw)
      openModal(null)
      showToast('로그인되었습니다')
    } catch (err) {
      setError(err instanceof ApiError ? err.message : '로그인에 실패했습니다.')
    } finally {
      setBusy(false)
    }
  }

  return (
    <Shell title="로그인" onClose={() => openModal(null)} showLogo>
      <form className="flex flex-col gap-4" onSubmit={submit}>
        <p className="m-0 text-sm text-n-500">학번 또는 교직원 번호로 로그인합니다.</p>
        <div className="field">
          <label htmlFor="login-id">아이디</label>
          <input id="login-id" className="input" value={form.id} onChange={(e) => setForm({ ...form, id: e.target.value })} placeholder="학번 또는 교직원 번호" autoComplete="username" autoFocus />
        </div>
        <div className="field">
          <label htmlFor="login-pw">비밀번호</label>
          <div className="relative">
            <input id="login-pw" className="input pr-10" type={showPw ? 'text' : 'password'} value={form.pw} onChange={(e) => setForm({ ...form, pw: e.target.value })} autoComplete="current-password" />
            <button type="button" className="absolute top-1/2 right-2 -translate-y-1/2 border-0 bg-transparent p-1 text-n-500" onClick={() => setShowPw(!showPw)} aria-label={showPw ? '비밀번호 숨기기' : '비밀번호 보기'}>
              {showPw ? <EyeSlash size={18} /> : <Eye size={18} />}
            </button>
          </div>
        </div>
        {error && <ErrorLine message={error} />}
        <button className="btn btn-primary p-3 text-base" disabled={busy}>
          로그인
        </button>
        <span className="text-center text-[13px] text-n-500">비밀번호를 잊었다면 방송실(관리자)에 초기화를 요청하세요.</span>
        <span className="text-center text-sm text-n-500">
          계정이 없나요?{' '}
          <button type="button" className="border-0 bg-transparent p-0 font-[inherit] text-accent" onClick={() => openModal('signup')}>
            회원가입
          </button>
        </span>
      </form>
    </Shell>
  )
}

function SignupDialog() {
  const { openModal, showToast } = useApp()
  const { data: departments = [] } = useDepartments()
  const [form, setForm] = useState({ name: '', id: '', email: '', pw: '', dept: '', sub: '', position: '' })
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  const dept = departments.find((d) => String(d.id) === form.dept)
  const hasSub = !!dept?.children.length
  const set = (key: keyof typeof form) => (e: React.ChangeEvent<HTMLInputElement | HTMLSelectElement>) =>
    setForm((f) => ({ ...f, [key]: e.target.value, ...(key === 'dept' ? { sub: '', position: '' } : {}) }))

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    if (hasSub && (!form.sub || !form.position.trim())) {
      setError('학년부와 세부 직위를 입력하세요.')
      return
    }
    setBusy(true)
    setError('')
    try {
      await api.signup({
        name: form.name.trim(),
        loginId: form.id.trim(),
        email: form.email.trim() || undefined,
        password: form.pw,
        departmentId: Number(hasSub ? form.sub : form.dept),
        position: hasSub ? form.position.trim() : undefined,
      })
      openModal('login')
      showToast('가입 신청이 완료되었습니다 · 관리자 승인 후 로그인할 수 있어요')
    } catch (err) {
      setError(err instanceof ApiError ? err.message : '가입에 실패했습니다.')
    } finally {
      setBusy(false)
    }
  }

  return (
    <Shell title="회원가입" onClose={() => openModal(null)}>
      <form className="flex flex-col gap-3.5" onSubmit={submit}>
        <div className="field">
          <label htmlFor="su-name">이름 *</label>
          <input id="su-name" className="input" value={form.name} onChange={set('name')} />
        </div>
        <div className="field">
          <label htmlFor="su-id">아이디 (학번 · 교직원 번호) *</label>
          <input id="su-id" className="input" value={form.id} onChange={set('id')} autoComplete="username" />
        </div>
        <div className="field">
          <label htmlFor="su-email">학교 이메일</label>
          <input id="su-email" className="input" type="email" value={form.email} onChange={set('email')} placeholder="name@dgsw.hs.kr" />
        </div>
        <div className="field">
          <label htmlFor="su-pw">비밀번호 *</label>
          <input id="su-pw" className="input" type="password" value={form.pw} onChange={set('pw')} autoComplete="new-password" placeholder="8자 이상" />
        </div>
        <div className="field">
          <label htmlFor="su-dept">부서 * <span className="font-normal text-n-500">· {ORG_NAME}</span></label>
          <select id="su-dept" className="input" value={form.dept} onChange={set('dept')}>
            <option value="">부서를 선택하세요</option>
            {departments.map((d) => (
              <option key={d.id} value={d.id}>
                {d.name}
              </option>
            ))}
          </select>
        </div>
        {hasSub && (
          <div className="grid grid-cols-2 gap-3">
            <div className="field">
              <label htmlFor="su-sub">학년부 *</label>
              <select id="su-sub" className="input" value={form.sub} onChange={set('sub')}>
                <option value="">선택</option>
                {dept!.children.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.name}
                  </option>
                ))}
              </select>
            </div>
            <div className="field">
              <label htmlFor="su-pos">세부 직위 *</label>
              <input id="su-pos" className="input" value={form.position} onChange={set('position')} placeholder="예: 장비 담당" />
            </div>
          </div>
        )}
        <p className="m-0 text-[13px] text-n-500">가입 후 관리자 승인이 끝나야 로그인할 수 있습니다.</p>
        {error && <ErrorLine message={error} />}
        <button className="btn btn-primary p-3 text-base" disabled={busy}>
          가입하기
        </button>
        <span className="text-center text-sm text-n-500">
          이미 계정이 있나요?{' '}
          <button type="button" className="border-0 bg-transparent p-0 font-[inherit] text-accent" onClick={() => openModal('login')}>
            로그인
          </button>
        </span>
      </form>
    </Shell>
  )
}

export function AuthDialogs() {
  const { modal } = useApp()
  if (modal === 'login') return <LoginDialog />
  if (modal === 'signup') return <SignupDialog />
  return null
}
