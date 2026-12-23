import {
  Bell,
  CaretDown,
  ChartBar,
  CheckCircle,
  ClipboardText,
  DotsNine,
  GearSix,
  Key,
  House,
  MagnifyingGlass,
  NotePencil,
  SignOut,
  Stack,
  Stamp,
  UserCircle,
  X,
  type Icon,
} from '@phosphor-icons/react'
import { useEffect, useState } from 'react'
import { NavLink, Outlet, useLocation, useNavigate } from 'react-router'
import { useApprovalCount } from '../api/queries'
import { useApp } from '../auth/AppContext'
import logo from '../assets/dgsw-logo.png'
import { useIsMobile } from '../lib/useMediaQuery'
import { AuthDialogs } from './AuthDialogs'

interface NavItem {
  to: string
  label: string
  icon: Icon
}

const SERVICE: NavItem[] = [
  { to: '/', label: '홈', icon: House },
  { to: '/equipment', label: '장비조회', icon: MagnifyingGlass },
  { to: '/rent', label: '대여요청', icon: NotePencil },
  { to: '/approvals', label: '결재함', icon: Stamp },
  { to: '/my', label: '마이페이지', icon: UserCircle },
]

/** 결재함은 로그인했을 때만 메뉴에 보인다 */
const serviceFor = (loggedIn: boolean) => SERVICE.filter((n) => loggedIn || n.to !== '/approvals')

const ADMIN: NavItem[] = [
  { to: '/admin/equipment', label: '장비 관리', icon: Stack },
  { to: '/admin/rentals', label: '대여 관리', icon: ClipboardText },
  { to: '/admin/stats', label: '통계', icon: ChartBar },
  { to: '/admin/system', label: '시스템 관리', icon: GearSix },
]

const BOTTOM: NavItem[] = [
  { to: '/', label: '홈', icon: House },
  { to: '/equipment', label: '장비조회', icon: MagnifyingGlass },
  { to: '/rent', label: '대여요청', icon: NotePencil },
  { to: '/my', label: '마이', icon: UserCircle },
]

const isCurrent = (pathname: string, to: string) => (to === '/' ? pathname === '/' : pathname.startsWith(to))

function Header({ onMenu, drawerOpen }: { onMenu: () => void; drawerOpen: boolean }) {
  const { user, openModal } = useApp()
  const isMobile = useIsMobile()
  const navigate = useNavigate()
  const { pathname } = useLocation()
  const { data: pendingApprovals = 0 } = useApprovalCount(user?.id)
  // 메뉴를 연 페이지를 기억해 두면 다른 페이지로 가는 순간 저절로 닫힌다
  const [adminOpenAt, setAdminOpenAt] = useState<string | null>(null)
  const adminOpen = adminOpenAt === pathname

  const linkColor = (to: string) => (isCurrent(pathname, to) ? 'var(--color-accent)' : 'var(--color-text)')

  return (
    <header className="sticky top-0 z-40 bg-white/95 backdrop-blur-md">
      <div className="mx-auto flex h-[clamp(64px,5.6vw,70px)] max-w-[1440px] items-center gap-[clamp(16px,3.2vw,51px)] px-[clamp(16px,2.4vw,32px)]">
        <button onClick={() => navigate('/')} aria-label="홈" className="flex flex-none cursor-pointer items-center gap-3 border-0 bg-transparent p-0 text-ink">
          <img src={logo} alt="DGSW" className="block h-[clamp(26px,2.08vw,30px)] w-auto" />
          <span className="text-[clamp(18px,1.68vw,24px)] font-normal tracking-[-0.03em] whitespace-nowrap">방송실 장비대여</span>
        </button>
        {!isMobile && (
          <nav className="flex items-center gap-[clamp(20px,2.72vw,42px)]">
            {serviceFor(!!user).filter((n) => n.to !== '/' && n.to !== '/my').map((n) => (
              <NavLink key={n.to} to={n.to} className="flex items-center gap-1.5 py-1.5 text-[clamp(16px,1.2vw,16px)] whitespace-nowrap no-underline hover:!text-accent" style={{ color: linkColor(n.to) }}>
                {n.label}
                {n.to === '/approvals' && pendingApprovals > 0 && (
                  <span className="rounded-full bg-accent px-1.5 text-xs leading-5 text-white" aria-label={`결재할 문서 ${pendingApprovals}건`}>{pendingApprovals}</span>
                )}
              </NavLink>
            ))}
            {user?.role === 'ADMIN' && (
              <div className="relative">
                <button onClick={() => setAdminOpenAt(adminOpen ? null : pathname)} className="flex cursor-pointer items-center gap-1 border-0 bg-transparent py-1.5 font-[inherit] text-[clamp(16px,1.2vw,16px)] whitespace-nowrap hover:text-accent" style={{ color: pathname.startsWith('/admin') ? 'var(--color-accent)' : 'var(--color-text)' }}>
                  관리
                  <CaretDown size={15} />
                </button>
                {adminOpen && (
                  <div className="absolute top-[calc(100%+10px)] -left-3 flex min-w-[180px] flex-col rounded-[10px] bg-white p-1.5 shadow-md">
                    {ADMIN.map((n) => (
                      <NavLink key={n.to} to={n.to} className="flex items-center gap-2.5 rounded-md px-3 py-2.5 text-base no-underline hover:bg-n-900" style={{ color: linkColor(n.to) }}>
                        <n.icon size={17} color="var(--color-neutral-500)" />
                        {n.label}
                      </NavLink>
                    ))}
                  </div>
                )}
              </div>
            )}
          </nav>
        )}
        <span className="flex-1" />
        {!user && !isMobile && (
          <div className="flex gap-2.5">
            <button className="btn btn-secondary px-[clamp(16px,1.6vw,24px)] py-[clamp(9px,0.8vw,11px)] text-[clamp(15px,1.12vw,15px)] font-normal" onClick={() => openModal('login')}>
              로그인
            </button>
            <button className="btn btn-primary px-[clamp(16px,1.6vw,27px)] py-[clamp(9px,0.8vw,11px)] text-[clamp(15px,1.12vw,15px)] font-normal" onClick={() => openModal('signup')}>
              회원가입
            </button>
          </div>
        )}
        {user && (
          <div className="flex items-center gap-2">
            <button className="btn btn-icon btn-secondary relative rounded-full" aria-label="알림" onClick={() => navigate('/my?tab=rent')}>
              <Bell size={18} />
            </button>
            {!isMobile && (
              <button onClick={() => navigate('/my')} aria-label="마이페이지" className="flex cursor-pointer items-center gap-2 border-0 bg-transparent p-0 font-[inherit] text-ink">
                <span className="grid h-[38px] w-[38px] flex-none place-items-center rounded-full bg-accent-900 text-[15px] font-semibold text-accent">{user.name.slice(0, 1)}</span>
                <span className="text-base whitespace-nowrap">{user.name}님</span>
              </button>
            )}
          </div>
        )}
        {isMobile && !user && (
          <button className="btn btn-primary" onClick={() => openModal('login')}>
            로그인
          </button>
        )}
        {isMobile && drawerOpen && (
          <button className="btn btn-icon btn-secondary" onClick={onMenu} aria-label="메뉴 닫기">
            <X size={20} />
          </button>
        )}
      </div>
    </header>
  )
}

function Drawer({ onClose }: { onClose: () => void }) {
  const { user, logout, openModal } = useApp()
  const { pathname } = useLocation()
  const navigate = useNavigate()
  const groups = [{ label: '서비스', items: serviceFor(!!user) }, ...(user?.role === 'ADMIN' ? [{ label: '관리자', items: ADMIN }] : [])]
  const go = (to: string) => {
    navigate(to)
    onClose()
  }
  return (
    <div className="fixed inset-0 z-50 flex flex-col overflow-y-auto bg-white px-4 pt-4 pb-24">
      <div className="mb-2 flex items-center justify-between">
        <span className="text-xl font-bold">전체 메뉴</span>
        <button className="btn btn-icon btn-secondary" onClick={onClose} aria-label="닫기">
          <X size={20} />
        </button>
      </div>
      {user && (
        <div className="mb-2 flex items-center gap-3 rounded-2xl bg-surface p-4">
          <span className="grid h-11 w-11 place-items-center rounded-full bg-accent-900 font-semibold text-accent">{user.name.slice(0, 1)}</span>
          <div className="flex flex-col">
            <span className="text-base font-semibold">{user.name}</span>
            <span className="text-[13px] text-n-500">
              {user.departmentName ?? (user.role === 'ADMIN' ? '관리자' : '')}
              {user.position ? ` · ${user.position}` : ''}
            </span>
          </div>
        </div>
      )}
      {groups.map((g) => (
        <div key={g.label} className="flex flex-col">
          <div className="px-1 pt-2 pb-1 text-[13px] font-semibold text-n-500">{g.label}</div>
          {g.items.map((n) => {
            const on = isCurrent(pathname, n.to)
            return (
              <button key={n.to} onClick={() => go(n.to)} className="flex min-h-[46px] w-full cursor-pointer items-center gap-3 rounded-md border-0 px-2.5 text-left font-[inherit] text-base" style={{ background: on ? 'var(--color-accent-900)' : 'transparent', color: on ? 'var(--color-accent-300)' : 'var(--color-text)' }}>
                <n.icon size={19} />
                {n.label}
              </button>
            )
          })}
        </div>
      ))}
      <div className="mt-4">
        {user ? (
          <button className="btn btn-secondary" onClick={() => { void logout(); onClose() }}>
            <SignOut size={16} />
            로그아웃
          </button>
        ) : (
          <div className="grid grid-cols-2 gap-2">
            <button className="btn btn-secondary p-3" onClick={() => { openModal('login'); onClose() }}>로그인</button>
            <button className="btn btn-primary p-3" onClick={() => { openModal('signup'); onClose() }}>회원가입</button>
          </div>
        )}
      </div>
    </div>
  )
}

function BottomNav({ onMenu }: { onMenu: () => void }) {
  const { pathname } = useLocation()
  return (
    <nav className="fixed inset-x-0 bottom-0 z-[45] grid grid-cols-5 px-1 pt-1.5 pb-[calc(6px+env(safe-area-inset-bottom))] shadow-[0_-1px_0_var(--color-neutral-800)] backdrop-blur-md" style={{ background: 'color-mix(in srgb, var(--color-surface) 94%, transparent)' }}>
      {BOTTOM.map((b) => {
        const on = isCurrent(pathname, b.to)
        return (
          <NavLink key={b.to} to={b.to} className="flex min-h-12 flex-col items-center justify-center gap-0.5 text-xs no-underline" style={{ color: on ? 'var(--color-accent-300)' : 'var(--color-neutral-400)' }}>
            <b.icon size={21} weight={on ? 'fill' : 'regular'} />
            {b.label}
          </NavLink>
        )
      })}
      <button onClick={onMenu} className="flex min-h-12 cursor-pointer flex-col items-center justify-center gap-0.5 border-0 bg-transparent font-[inherit] text-xs text-n-400">
        <DotsNine size={21} />
        전체
      </button>
    </nav>
  )
}

function Footer() {
  return (
    <footer className="mt-auto bg-[#1a1b20] text-[#e9eaee]">
      <div className="mx-auto flex max-w-[1440px] flex-col gap-4 px-[clamp(16px,2.4vw,51px)] pt-[clamp(40px,3.2vw,45px)] pb-[clamp(40px,3.2vw,45px)] max-[899px]:pb-24">
        <div className="flex items-center gap-2.5">
          <img src={logo} alt="DGSW" className="block h-[26px] w-auto" />
          <div className="flex flex-col leading-tight">
            <span className="text-base font-bold tracking-[-0.02em] text-[#f4f5f7]">대구소프트웨어마이스터고등학교</span>
            <span className="text-xs text-[#a3a8b2]">Daegu Software Meister High School</span>
          </div>
        </div>
        <div className="flex flex-col gap-0.5 text-[13px] leading-relaxed text-[#a3a8b2]">
          <span>대구광역시 달성군 구지면 창리로11길 93 · 방송실</span>
          <span>Copyright © 2026 Daegu Software Meister High School. All rights reserved.</span>
        </div>
      </div>
    </footer>
  )
}

function Toast() {
  const { toast } = useApp()
  if (!toast) return null
  return (
    <div role="status" className="fixed bottom-6 left-1/2 z-[120] flex max-w-[calc(100vw-32px)] -translate-x-1/2 items-center gap-2 rounded-2xl bg-surface px-4 py-2.5 text-sm shadow-md max-[899px]:bottom-24">
      <CheckCircle size={16} color="var(--color-accent)" />
      {toast}
    </div>
  )
}

/** 관리자가 초기화한 임시 비밀번호로 로그인했으면 바꿀 때까지 화면 위에 띄워 둔다 */
function TemporaryPasswordBanner() {
  const { user } = useApp()
  const { pathname } = useLocation()
  if (!user?.passwordTemporary || pathname === '/my') return null
  return (
    <NavLink to="/my?tab=info" className="flex items-center gap-2 rounded-xl bg-accent-900 px-4 py-3 text-sm text-ink no-underline hover:bg-accent-800">
      <Key size={18} color="var(--color-accent)" />
      임시 비밀번호로 로그인했습니다. 마이페이지에서 새 비밀번호로 바꿔 주세요.
    </NavLink>
  )
}

export function Layout() {
  const { user } = useApp()
  const isMobile = useIsMobile()
  const { pathname } = useLocation()
  const [drawerAt, setDrawerAt] = useState<string | null>(null)
  const drawer = drawerAt === pathname
  const setDrawer = (open: boolean) => setDrawerAt(open ? pathname : null)
  useEffect(() => {
    window.scrollTo(0, 0)
  }, [pathname])

  return (
    <div className="flex min-h-screen flex-col">
      <Header onMenu={() => setDrawer(!drawer)} drawerOpen={drawer} />
      <main className="mx-auto flex w-full max-w-[1440px] flex-col gap-8 px-[clamp(16px,2.4vw,32px)] pt-[clamp(20px,2.72vw,38px)] pb-[clamp(40px,4vw,64px)]">
        <TemporaryPasswordBanner />
        <Outlet key={user?.id ?? 'guest'} />
      </main>
      <Footer />
      {isMobile && <BottomNav onMenu={() => setDrawer(true)} />}
      {isMobile && drawer && <Drawer onClose={() => setDrawer(false)} />}
      <AuthDialogs />
      <Toast />
    </div>
  )
}
