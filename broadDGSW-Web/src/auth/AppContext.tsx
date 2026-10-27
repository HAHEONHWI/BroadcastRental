import { createContext, useCallback, useContext, useMemo, useRef, useState, type ReactNode } from 'react'
import { api } from '../api/client'
import type { User } from '../api/types'

type Modal = 'login' | 'signup' | null

interface AppState {
  user: User | null
  login: (loginId: string, password: string) => Promise<void>
  logout: () => void
  modal: Modal
  openModal: (m: Modal) => void
  toast: string | null
  showToast: (msg: string) => void
}

const AppContext = createContext<AppState | null>(null)
const STORAGE_KEY = 'broaddgsw:user'

function readStoredUser(): User | null {
  try {
    const raw = sessionStorage.getItem(STORAGE_KEY)
    return raw ? (JSON.parse(raw) as User) : null
  } catch {
    return null
  }
}

export function AppProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(readStoredUser)
  const [modal, setModal] = useState<Modal>(null)
  const [toast, setToast] = useState<string | null>(null)
  const toastTimer = useRef<number | undefined>(undefined)

  const showToast = useCallback((msg: string) => {
    setToast(msg)
    window.clearTimeout(toastTimer.current)
    toastTimer.current = window.setTimeout(() => setToast(null), 2400)
  }, [])

  const login = useCallback(async (loginId: string, password: string) => {
    const u = await api.login(loginId, password)
    setUser(u)
    try {
      sessionStorage.setItem(STORAGE_KEY, JSON.stringify(u))
    } catch {
      /* 저장소를 못 쓰면 새로고침 시 로그아웃될 뿐이다 */
    }
  }, [])

  const logout = useCallback(() => {
    setUser(null)
    try {
      sessionStorage.removeItem(STORAGE_KEY)
    } catch {
      /* 무시 */
    }
  }, [])

  const value = useMemo(
    () => ({ user, login, logout, modal, openModal: setModal, toast, showToast }),
    [user, login, logout, modal, toast, showToast],
  )
  return <AppContext.Provider value={value}>{children}</AppContext.Provider>
}

export function useApp() {
  const ctx = useContext(AppContext)
  if (!ctx) throw new Error('useApp must be used inside AppProvider')
  return ctx
}
