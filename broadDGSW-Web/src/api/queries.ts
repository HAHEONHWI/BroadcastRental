import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from './client'
import { ensureAuthEpoch, getAuthEpoch } from './http'
import type { ApprovalBox, RentalStatus, User } from './types'

export const useEquipmentList = (period?: { from: string; to: string }) => useQuery({
  queryKey: period ? ['equipment', 'period', period.from, period.to] : ['equipment'],
  queryFn: () => api.equipmentList(period),
  enabled: !period || (!!period.from && !!period.to && period.to >= period.from),
})
export const useEquipment = (id: number) => useQuery({ queryKey: ['equipment', id], queryFn: () => api.equipment(id), enabled: Number.isInteger(id) })
export const useSchedule = (from: string, days: number, equipmentId?: number) =>
  useQuery({ queryKey: ['schedule', from, days, equipmentId], queryFn: () => api.schedule(from, days, equipmentId) })
export const useHomeSummary = () => useQuery({ queryKey: ['home', 'summary'], queryFn: api.homeSummary })
export const useCategories = () => useQuery({ queryKey: ['categories'], queryFn: api.categories, staleTime: Infinity })
export const useLocations = () => useQuery({ queryKey: ['locations'], queryFn: api.locations, staleTime: Infinity })
export const useDepartments = () => useQuery({ queryKey: ['departments'], queryFn: api.departments, staleTime: Infinity })
export const useNotices = () => useQuery({ queryKey: ['notices'], queryFn: api.notices })
/** 로그인했을 때만 불러온다 */
export function useMyRentals(userId: User['id'] | undefined, status?: RentalStatus) {
  const query = useInfiniteQuery({
    queryKey: ['rentals', 'me', userId, status],
    queryFn: ({ pageParam }) => api.myRentals(pageParam, status),
    initialPageParam: 0,
    getNextPageParam: (last) => last.page + 1 < last.totalPages ? last.page + 1 : undefined,
    enabled: userId !== undefined,
  })
  return { ...query, data: query.data?.pages.flatMap((page) => page.content), total: query.data?.pages[0]?.totalElements }
}
export const useHomeRentals = (enabled: boolean) => useQuery({ queryKey: ['rentals', 'home'], queryFn: api.homeRentals, enabled })
/** 로그인했을 때만 불러온다 */
export const useFavorites = (userId: User['id'] | undefined) => useQuery({ queryKey: ['favorites', userId], queryFn: api.favorites, enabled: userId !== undefined })

export function useToggleFavorite(userId: User['id'] | undefined) {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: api.toggleFavorite,
    onMutate: getAuthEpoch,
    onSuccess: (ids, _variables, epoch) => {
      ensureAuthEpoch(epoch)
      if (userId !== undefined && qc.getQueryData<User | null>(['me'])?.id === userId) qc.setQueryData(['favorites', userId], ids)
    },
  })
}

export function useRentalMutations() {
  const qc = useQueryClient()
  // 신청·취소는 장비 수량과 일정도 바꾸므로 로그인 정보 말고는 모두 새로 불러온다
  const invalidate = (_data: unknown, _variables: unknown, epoch: number | undefined) => {
    ensureAuthEpoch(epoch)
    return qc.invalidateQueries({ predicate: (q) => q.queryKey[0] !== 'me' })
  }
  return {
    create: useMutation({ mutationFn: api.createRental, onMutate: getAuthEpoch, onSuccess: invalidate }),
    cancel: useMutation({ mutationFn: api.cancelRental, onMutate: getAuthEpoch, onSuccess: invalidate }),
    requestReturn: useMutation({ mutationFn: api.requestReturn, onMutate: getAuthEpoch, onSuccess: invalidate }),
  }
}

// 전자결재. 결재 정보는 사람마다 다르므로 키에 사용자 ID 를 넣는다
export const useApprovalLine = (userId: User['id'] | undefined) =>
  useQuery({ queryKey: ['approvals', userId, 'line'], queryFn: api.approvalLine, enabled: userId !== undefined })
export const useApproverSearch = (userId: User['id'] | undefined, q: string) =>
  useQuery({ queryKey: ['approvals', userId, 'search', q], queryFn: () => api.searchApprovers(q), enabled: userId !== undefined && q.trim().length > 0 })
export const useApprovalCount = (userId: User['id'] | undefined) =>
  useQuery({ queryKey: ['approvals', userId, 'count'], queryFn: api.approvalCount, enabled: userId !== undefined })
export const useApprovalDocument = (userId: User['id'] | undefined, id: number | undefined) =>
  useQuery({ queryKey: ['approvals', userId, 'doc', id], queryFn: () => api.approvalDocument(id!), enabled: userId !== undefined && !!id })
export function useApprovalBox(userId: User['id'] | undefined, box: ApprovalBox) {
  const query = useInfiniteQuery({
    queryKey: ['approvals', userId, 'box', box],
    queryFn: ({ pageParam }) => api.approvals(box, pageParam),
    initialPageParam: 0,
    getNextPageParam: (last) => last.page + 1 < last.totalPages ? last.page + 1 : undefined,
    enabled: userId !== undefined,
  })
  return { ...query, data: query.data?.pages.flatMap((page) => page.content), total: query.data?.pages[0]?.totalElements }
}

/** 결재하면 결재함과 대여 상태가 함께 바뀌므로 로그인 정보 말고는 모두 새로 불러온다 */
export function useDecideApproval() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: api.decideApproval,
    onMutate: getAuthEpoch,
    onSuccess: (_data, _variables, epoch) => {
      ensureAuthEpoch(epoch)
      return qc.invalidateQueries({ predicate: (q) => q.queryKey[0] !== 'me' })
    },
  })
}
