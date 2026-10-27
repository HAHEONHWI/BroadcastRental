import { useSyncExternalStore } from 'react'

export function useMediaQuery(query: string) {
  return useSyncExternalStore(
    (onChange) => {
      const mql = window.matchMedia(query)
      mql.addEventListener('change', onChange)
      return () => mql.removeEventListener('change', onChange)
    },
    () => window.matchMedia(query).matches,
  )
}

/** 시안 기준: 900px 미만은 모바일 레이아웃(하단 탭바) */
export const useIsMobile = () => useMediaQuery('(max-width: 899px)')
