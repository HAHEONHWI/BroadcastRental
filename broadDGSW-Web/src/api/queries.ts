import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from './client'

export const useEquipmentList = () => useQuery({ queryKey: ['equipment'], queryFn: api.equipmentList })
export const useEquipment = (id: number) => useQuery({ queryKey: ['equipment', id], queryFn: () => api.equipment(id), enabled: Number.isInteger(id) })
export const useSchedule = (from: string, days: number, equipmentId?: number) =>
  useQuery({ queryKey: ['schedule', from, days, equipmentId], queryFn: () => api.schedule(from, days, equipmentId) })
export const useHomeSummary = () => useQuery({ queryKey: ['home', 'summary'], queryFn: api.homeSummary })
export const useCategories = () => useQuery({ queryKey: ['categories'], queryFn: api.categories, staleTime: Infinity })
export const useLocations = () => useQuery({ queryKey: ['locations'], queryFn: api.locations, staleTime: Infinity })
export const useDepartments = () => useQuery({ queryKey: ['departments'], queryFn: api.departments, staleTime: Infinity })
export const useNotices = () => useQuery({ queryKey: ['notices'], queryFn: api.notices })
/** 로그인했을 때만 불러온다 */
export const useMyRentals = (enabled: boolean) => useQuery({ queryKey: ['rentals', 'me'], queryFn: api.myRentals, enabled })
export const useHomeRentals = (enabled: boolean) => useQuery({ queryKey: ['rentals', 'home'], queryFn: api.homeRentals, enabled })
/** 로그인했을 때만 불러온다 */
export const useFavorites = (enabled: boolean) => useQuery({ queryKey: ['favorites'], queryFn: api.favorites, enabled })

export function useToggleFavorite() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: api.toggleFavorite,
    onSuccess: (ids) => qc.setQueryData(['favorites'], ids),
  })
}

export function useRentalMutations() {
  const qc = useQueryClient()
  // 신청·취소는 장비 수량과 일정도 바꾸므로 로그인 정보 말고는 모두 새로 불러온다
  const invalidate = () => qc.invalidateQueries({ predicate: (q) => q.queryKey[0] !== 'me' })
  return {
    create: useMutation({ mutationFn: api.createRental, onSuccess: invalidate }),
    cancel: useMutation({ mutationFn: api.cancelRental, onSuccess: invalidate }),
    requestReturn: useMutation({ mutationFn: api.requestReturn, onSuccess: invalidate }),
  }
}
