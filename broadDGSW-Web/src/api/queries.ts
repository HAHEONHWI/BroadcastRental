import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from './client'

export const useEquipmentList = () => useQuery({ queryKey: ['equipment'], queryFn: api.equipmentList })
export const useEquipment = (id: string) => useQuery({ queryKey: ['equipment', id], queryFn: () => api.equipment(id) })
export const useEquipmentRentals = (id: string) =>
  useQuery({ queryKey: ['equipment', id, 'rentals'], queryFn: () => api.equipmentRentals(id) })
export const useCategories = () => useQuery({ queryKey: ['categories'], queryFn: api.categories, staleTime: Infinity })
export const useLocations = () => useQuery({ queryKey: ['locations'], queryFn: api.locations, staleTime: Infinity })
export const useDepartments = () => useQuery({ queryKey: ['departments'], queryFn: api.departments, staleTime: Infinity })
export const useNotices = () => useQuery({ queryKey: ['notices'], queryFn: api.notices })
export const useAllRentals = () => useQuery({ queryKey: ['rentals'], queryFn: api.allRentals })
export const useMyRentals = () => useQuery({ queryKey: ['rentals', 'me'], queryFn: api.myRentals })
export const useFavorites = () => useQuery({ queryKey: ['favorites'], queryFn: api.favorites })

export function useToggleFavorite() {
  const qc = useQueryClient()
  return useMutation({
    mutationFn: api.toggleFavorite,
    onSuccess: (ids) => qc.setQueryData(['favorites'], ids),
  })
}

export function useRentalMutations() {
  const qc = useQueryClient()
  const invalidate = () => qc.invalidateQueries({ queryKey: ['rentals'] })
  return {
    create: useMutation({ mutationFn: api.createRental, onSuccess: invalidate }),
    cancel: useMutation({ mutationFn: api.cancelRental, onSuccess: invalidate }),
    requestReturn: useMutation({ mutationFn: api.requestReturn, onSuccess: invalidate }),
  }
}
