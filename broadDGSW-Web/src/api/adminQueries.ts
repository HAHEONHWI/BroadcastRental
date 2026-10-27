import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useApp } from '../auth/AppContext'
import { ApiError, adminApi, api } from './client'
import type { RentalStatus } from './types'

export const useAdminReservations = (statuses: RentalStatus[]) =>
  useQuery({ queryKey: ['admin', 'reservations', statuses], queryFn: () => adminApi.reservations(statuses) })
export const useReservationSummary = () => useQuery({ queryKey: ['admin', 'reservations', 'summary'], queryFn: adminApi.reservationSummary })
export const useSignupRequests = () => useQuery({ queryKey: ['admin', 'signups'], queryFn: adminApi.signupRequests })
export const useAdminUsers = (q: string) => useQuery({ queryKey: ['admin', 'users', q], queryFn: () => adminApi.users(q) })
export const useUnits = (equipmentId: number | undefined) =>
  useQuery({ queryKey: ['admin', 'units', equipmentId], queryFn: () => adminApi.units(equipmentId!), enabled: !!equipmentId })
export const useInspections = () => useQuery({ queryKey: ['admin', 'inspections'], queryFn: adminApi.inspections })
export const useRepairs = () => useQuery({ queryKey: ['admin', 'repairs'], queryFn: adminApi.repairs })
export const useDisposals = () => useQuery({ queryKey: ['admin', 'disposals'], queryFn: adminApi.disposals })
/** 소속 인원이 들어 있는 관리자용 부서 트리. 회원가입 화면은 공용 useDepartments */
export const useAdminDepartments = () => useQuery({ queryKey: ['admin', 'departments'], queryFn: adminApi.departments })
export const useAuditLogs = (type: string) => useQuery({ queryKey: ['admin', 'logs', type], queryFn: () => adminApi.auditLogs(type || undefined) })
export const useNotificationSettings = () => useQuery({ queryKey: ['admin', 'notify'], queryFn: adminApi.notificationSettings })
export const useStats = () => useQuery({ queryKey: ['admin', 'stats'], queryFn: adminApi.stats })
export const useLocationDetails = () => useQuery({ queryKey: ['locations', 'detail'], queryFn: api.locationDetails })

/**
 * 관리자 작업용 뮤테이션. 성공하면 로그인 정보 말고는 모두 새로 불러오고 토스트를 띄운다.
 * 한 작업이 여러 화면(장비 수량, 일정, 통계 등)에 영향을 주므로 전부 무효화하는 편이 단순하다.
 */
export function useAdminAction<T, R = unknown>(fn: (arg: T) => Promise<R>, success?: string | ((arg: T, result: R) => string)) {
  const qc = useQueryClient()
  const { showToast } = useApp()
  return useMutation({
    mutationFn: fn,
    onSuccess: (result, arg) => {
      qc.invalidateQueries({ predicate: (q) => q.queryKey[0] !== 'me' })
      if (success) showToast(typeof success === 'function' ? success(arg, result) : success)
    },
    onError: (err) => showToast(err instanceof ApiError ? err.message : '처리하지 못했습니다'),
  })
}
