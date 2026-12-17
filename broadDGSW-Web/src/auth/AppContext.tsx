import { useQuery, useQueryClient } from '@tanstack/react-query'
import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from 'react'
import { api } from '../api/client'
import { bumpAuthEpoch, setUnauthorizedHandler } from '../api/http'
import type { User } from '../api/types'

type Modal = 'login' | 'signup' | null

interface AppState {
  user: User | null
  /** 첫 로그인 확인(GET /api/me)이 끝났는지. 끝나기 전에는 로그인 화면으로 보내지 않는다 */
  ready: boolean
  login: (loginId: string, password: string) => Promise<void>
  logout: () => Promise<void>
  modal: Modal
  openModal: (m: Modal) => void
  toast: string | null
  showToast: (msg: string) => void
}

const AppContext = createContext<AppState | null>(null)
const ME_KEY = ['me']
const USER_ONLY_KEYS = [['favorites'], ['rentals', 'me'], ['admin']]

export function AppProvider({ children }: { children: ReactNode }) {
  const qc = useQueryClient()
  // 로그인 상태는 세션 쿠키가 기준이라, 새로고침하면 서버에 다시 물어본다
  const me = useQuery({ queryKey: ME_KEY, queryFn: api.me, staleTime: Infinity, retry: false })
  const user = me.data ?? null
  const [modal, setModal] = useState<Modal>(null)
  const [toast, setToast] = useState<string | null>(null)
  const toastTimer = useRef<number | undefined>(undefined)
  const authQueue = useRef<Promise<void>>(Promise.resolve())

  const forgetIdentity = useCallback(() => {
    bumpAuthEpoch()
    void qc.cancelQueries({ queryKey: ME_KEY })
    for (const key of USER_ONLY_KEYS) qc.removeQueries({ queryKey: key })
    qc.setQueryData(ME_KEY, null)
  }, [qc])

  const queueAuth = useCallback((action: () => Promise<void>) => {
    const next = authQueue.current.then(action, action)
    authQueue.current = next
    return next
  }, [])

  const showToast = useCallback((msg: string) => {
    setToast(msg)
    window.clearTimeout(toastTimer.current)
    toastTimer.current = window.setTimeout(() => setToast(null), 2400)
  }, [])

  const login = useCallback(
    (loginId: string, password: string) => queueAuth(async () => {
      forgetIdentity()
      const me = await api.login(loginId, password)
      qc.setQueryData(ME_KEY, me)
    }),
    [qc, queueAuth, forgetIdentity],
  )

  const logout = useCallback(() => queueAuth(async () => {
    forgetIdentity()
    try {
      await api.logout()
    } finally {
      void qc.resetQueries({ predicate: (q) => q.queryKey[0] !== 'me' && !USER_ONLY_KEYS.some((key) => key.every((part, i) => q.queryKey[i] === part)) })
    }
  }), [qc, queueAuth, forgetIdentity])

  useEffect(() => {
    setUnauthorizedHandler(() => {
      if (qc.getQueryData(ME_KEY) == null) return
      forgetIdentity()
      setModal('login')
      showToast('로그인이 만료되었습니다. 다시 로그인하세요.')
    })
  }, [qc, showToast, forgetIdentity])

  const value = useMemo(
    () => ({ user, ready: !me.isPending, login, logout, modal, openModal: setModal, toast, showToast }),
    [user, me.isPending, login, logout, modal, toast, showToast],
  )
  return <AppContext.Provider value={value}>{children}</AppContext.Provider>
}

export function useApp() {
  const ctx = useContext(AppContext)
  if (!ctx) throw new Error('useApp must be used inside AppProvider')
  return ctx
}
