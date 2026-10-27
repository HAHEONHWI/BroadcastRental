import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useApp } from '../auth/AppContext'
import { ApiError, adminApi, api } from './client'
import type { RentalStatus } from './types'

/** 관리자 장비·통계 화면은 3단계까지 목 데이터를 쓴다 */
export const useAdminReservations = (statuses: RentalStatus[]) =>
  useQuery({ queryKey: ['admin', 'reservations', statuses], queryFn: () => adminApi.reservations(statuses) })
export const useReservationSummary = () => useQuery({ queryKey: ['admin', 'reservations', 'summary'], queryFn: adminApi.reservationSummary })
export const useAdminRentals = () => useQuery({ queryKey: ['admin', 'rentals'], queryFn: adminApi.rentals })
export const useAdminEquipmentList = () => useQuery({ queryKey: ['admin', 'equipment'], queryFn: adminApi.equipmentList })
export const useAdminCategories = () => useQuery({ queryKey: ['admin', 'categories'], queryFn: adminApi.categories })
export const useSignupRequests = () => useQuery({ queryKey: ['admin', 'signups'], queryFn: adminApi.signupRequests })
export const useMembers = () => useQuery({ queryKey: ['admin', 'members'], queryFn: adminApi.members })
export const useInspections = () => useQuery({ queryKey: ['admin', 'inspections'], queryFn: adminApi.inspections })
export const useRepairs = () => useQuery({ queryKey: ['admin', 'repairs'], queryFn: adminApi.repairs })
export const useDisposals = () => useQuery({ queryKey: ['admin', 'disposals'], queryFn: adminApi.disposals })
/** 부서 관리 화면은 3단계까지 목 데이터를 쓴다. 회원가입 화면은 실제 API(useDepartments) */
export const useAdminDepartments = () => useQuery({ queryKey: ['admin', 'departments'], queryFn: adminApi.departments })
export const useAuditLogs = () => useQuery({ queryKey: ['admin', 'logs'], queryFn: adminApi.auditLogs })
export const useLocationDetails = () => useQuery({ queryKey: ['locations', 'detail'], queryFn: api.locationDetails })

/**
 * 관리자 작업용 뮤테이션. 성공하면 모든 쿼리를 새로 불러오고 토스트를 띄운다.
 * 목 데이터에서는 한 작업이 여러 화면에 영향을 주므로 전부 무효화하는 편이 단순하다.
 */
export function useAdminAction<T>(fn: (arg: T) => Promise<unknown>, success?: string | ((arg: T) => string)) {
  const qc = useQueryClient()
  const { showToast } = useApp()
  return useMutation({
    mutationFn: fn,
    onSuccess: (_, arg) => {
      qc.invalidateQueries()
      if (success) showToast(typeof success === 'function' ? success(arg) : success)
    },
    onError: (err) => showToast(err instanceof ApiError ? err.message : '처리하지 못했습니다'),
  })
}
