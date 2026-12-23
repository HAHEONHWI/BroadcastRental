import { dot, localDate } from '../lib/format'
import type {
  AdminReservation,
  ApprovalBox,
  Approver,
  Category,
  Equipment,
  EquipmentDraft,
  EquipmentStatus,
  HomeSummary,
  Notice,
  Rental,
  RentalStatus,
  RentRequest,
  ReservationAction,
  Role,
  Schedule,
  SignupRequest,
  User,
} from './types'

import { ApiError, ensureAuthEpoch, getAuthEpoch, http, unwrap } from './http'
import type { components } from './schema'

export { ApiError }

/* 화면이 쓰는 API 계층. 모든 함수는 백엔드(openapi-fetch)를 부르고 화면에 맞는 모양으로 바꿔 돌려준다. */

/** 이 기기 시간대의 오늘 (YYYY-MM-DD) */
export const today = () => localDate(new Date().toISOString())

type Schemas = components['schemas']

const EQUIPMENT_STATUS: Record<Schemas['EquipmentResponse']['status'], EquipmentStatus> = {
  AVAILABLE: '대여가능',
  RENTED: '대여중',
  REPAIR: '수리중',
  UNAVAILABLE: '사용불가',
  DISPOSED: '폐기',
}

const toEquipment = (e: Schemas['EquipmentResponse']): Equipment => ({
  id: e.id,
  assetNo: e.assetNo,
  name: e.name,
  model: e.model ?? '-',
  maker: e.maker ?? '-',
  category: e.category,
  location: e.location,
  qty: e.qty,
  avail: e.avail,
  rented: e.rented,
  status: EQUIPMENT_STATUS[e.status],
  acquiredAt: e.acquiredOn ?? '',
  categoryId: e.categoryId,
  locationId: e.locationId,
  imageUrl: e.imageUrl ?? undefined,
})

const RENTAL_STATUS: Record<Schemas['ReservationResponse']['status'], RentalStatus> = {
  REQUESTED: '결재중',
  APPROVED: '승인',
  CHECKED_OUT: '대여중',
  RETURN_REQUESTED: '반납신청',
  OVERDUE: '연체',
  RETURNED: '반납완료',
  REJECTED: '반려',
  CANCELED: '취소',
}

const toRental = (r: Schemas['ReservationResponse'] | Schemas['PublicRentalResponse']): Rental => {
  const [first] = r.items
  return {
    id: r.id,
    no: 'rentalNo' in r ? r.rentalNo : '',
    equipmentId: first?.equipmentId ?? 0,
    equipmentName: r.items.length > 1 ? `${first.equipmentName} 외 ${r.items.length - 1}종` : (first?.equipmentName ?? '-'),
    category: first?.category ?? '',
    qty: r.items.reduce((sum, i) => sum + i.qty, 0),
    start: r.start,
    end: r.end,
    status: RENTAL_STATUS[r.status],
    urgent: 'type' in r && r.type === 'URGENT',
    approvals: 'approvals' in r ? r.approvals : [],
  }
}

const toAdminReservation = (r: Schemas['AdminReservationResponse']): AdminReservation => {
  const base = toRental({ ...r })
  return {
    id: r.id,
    no: r.rentalNo,
    user: r.userName,
    loginId: r.userLoginId,
    dept: [r.departmentName, r.position].filter(Boolean).join(' · ') || '-',
    equipmentName: base.equipmentName,
    qty: base.qty,
    start: r.start,
    end: r.end,
    status: base.status,
    urgent: r.type === 'URGENT',
    needsPostApproval: r.needsPostApproval,
    departmentName: r.departmentName ?? undefined,
    position: r.position ?? undefined,
    items: r.items.map((i) => ({ name: i.equipmentName, qty: i.qty })),
    purpose: r.purpose,
    urgentReason: r.urgentReason ?? undefined,
    note: r.note ?? undefined,
    createdAt: localDate(r.createdAt),
    approvals: r.approvals,
  }
}

/** 화면 상태(한글) → API 상태 */
export const RENTAL_STATUS_API = Object.fromEntries(Object.entries(RENTAL_STATUS).map(([k, v]) => [v, k])) as Record<RentalStatus, Schemas['ReservationResponse']['status']>

const toNotice = (n: Schemas['NoticeResponse']): Notice => ({ id: n.id, tag: n.tag, title: n.title, body: n.body, date: dot(localDate(n.createdAt)) })

export const api = {
  login: (loginId: string, password: string): Promise<User> =>
    unwrap(http.POST('/api/auth/login', { body: { loginId, password } })),
  logout: () => unwrap(http.POST('/api/auth/logout')),
  /** 로그인 안 했으면 null */
  me: async (): Promise<User | null> => {
    try {
      return await unwrap(http.GET('/api/me'))
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) return null
      throw err
    }
  },
  signup: (req: SignupRequest) => unwrap(http.POST('/api/auth/signup', { body: req })),
  /** 이메일만 바꿀 수 있다. 빈 문자열이면 지운다 */
  updateMe: (email: string): Promise<User> => unwrap(http.PATCH('/api/me', { body: { email } })),
  changePassword: (body: { currentPassword: string; newPassword: string }) => unwrap(http.PUT('/api/me/password', { body })),
  departments: () => unwrap(http.GET('/api/departments')),
  categories: (): Promise<Category[]> => unwrap(http.GET('/api/categories')),
  locations: async () => (await unwrap(http.GET('/api/locations'))).map((l) => l.name),
  locationDetails: () => unwrap(http.GET('/api/locations')),
  notices: async () => (await unwrap(http.GET('/api/notices', { params: { query: { size: 50 } } }))).content.map(toNotice),
  homeSummary: (): Promise<HomeSummary> => unwrap(http.GET('/api/home/summary')),

  equipmentList: async (period?: { from: string; to: string }) =>
    (await unwrap(http.GET('/api/equipments', { params: { query: period } }))).map(toEquipment),
  equipment: async (id: number) => toEquipment(await unwrap(http.GET('/api/equipments/{id}', { params: { path: { id } } }))),
  /** from 부터 days 일 동안 날짜별 예약 수량. equipmentId 를 주면 그 장비만 */
  schedule: async (from: string, days: number, equipmentId?: number): Promise<Schedule> => {
    const res = await unwrap(http.GET('/api/equipments/schedule', { params: { query: { from, days, equipmentId } } }))
    return { from: res.from, booked: new Map(res.rows.map((r) => [r.equipmentId, r.booked])) }
  },

  /** 내 대여 내역 (최근 신청 순) */
  myRentals: async (page: number, status?: RentalStatus) => {
    const result = await unwrap(http.GET('/api/reservations/me', { params: { query: { page, size: 100, status: status ? RENTAL_STATUS_API[status] : undefined } } }))
    return { ...result, content: result.content.map(toRental) }
  },
  /** 홈 "대여 현황" (로그인 없이, 신청자 정보 없음) */
  homeRentals: async () => (await unwrap(http.GET('/api/home/rentals', { params: { query: { limit: 4 } } }))).map(toRental),
  createRental: async (req: RentRequest): Promise<Rental> =>
    toRental(
      await unwrap(
        http.POST('/api/reservations', {
          body: { ...req, type: req.type === '긴급' ? 'URGENT' : 'NORMAL', start: req.start, end: req.end },
        }),
      ),
    ),
  cancelRental: async (id: number) => toRental(await unwrap(http.DELETE('/api/reservations/{id}', { params: { path: { id } } }))),
  requestReturn: async (id: number) =>
    toRental(await unwrap(http.POST('/api/reservations/{id}/return-request', { params: { path: { id } } }))),

  // 전자결재
  /** 신청서에 자동으로 들어가는 내 부서 기본 결재선 */
  approvalLine: (): Promise<Approver[]> => unwrap(http.GET('/api/approvals/line')),
  searchApprovers: (q: string): Promise<Approver[]> => unwrap(http.GET('/api/approvals/approvers', { params: { query: { q } } })),
  approvals: async (box: ApprovalBox, page: number) => {
    const result = await unwrap(http.GET('/api/approvals', { params: { query: { box, page, size: 50 } } }))
    return { ...result, content: result.content.map(toAdminReservation) }
  },
  /** 지금 결재할 문서 수 */
  approvalCount: async () => (await unwrap(http.GET('/api/approvals/count'))).pending ?? 0,
  approvalDocument: async (id: number) => toAdminReservation(await unwrap(http.GET('/api/approvals/{id}', { params: { path: { id } } }))),
  decideApproval: async ({ id, approve, comment }: { id: number; approve: boolean; comment?: string }) => {
    const params = { params: { path: { id } }, body: { comment } }
    return toAdminReservation(await unwrap(approve ? http.POST('/api/approvals/{id}/approve', params) : http.POST('/api/approvals/{id}/reject', params)))
  },

  /** 관심 장비 ID 목록 (로그인 필요) */
  favorites: () => unwrap(http.GET('/api/favorites')),
  /** on 이면 해제, 아니면 추가하고 바뀐 목록을 돌려준다 */
  toggleFavorite: async ({ id, on }: { id: number; on: boolean }) => {
    const epoch = getAuthEpoch()
    const path = { params: { path: { equipmentId: id } } }
    await unwrap(on ? http.DELETE('/api/favorites/{equipmentId}', path) : http.PUT('/api/favorites/{equipmentId}', path))
    ensureAuthEpoch(epoch)
    return api.favorites()
  },
}

/** 관리자 전용 API (/api/admin/**) */
export const adminApi = {
  // 대여 처리
  reservations: async (statuses: RentalStatus[], page: number) => {
    const result = await unwrap(http.GET('/api/admin/reservations', { params: { query: { status: statuses.map((s) => RENTAL_STATUS_API[s]), page, size: 200 } } }))
    return { ...result, content: result.content.map(toAdminReservation) }
  },
  reservationSummary: () => unwrap(http.GET('/api/admin/reservations/summary')),
  handleReservation: async ({ id, action }: { id: number; action: ReservationAction; no?: string }) =>
    toAdminReservation(await unwrap(http.PATCH('/api/admin/reservations/{id}/{action}', { params: { path: { id, action } } }))),
  /** 보냈으면 true (알림 채널이 없으면 false) */
  remind: async (id: number) => (await unwrap(http.POST('/api/admin/reservations/{id}/remind', { params: { path: { id } } }))).sent,

  // 장비 (목록은 api.equipmentList)
  saveEquipment: async ({ id, ...body }: EquipmentDraft) =>
    toEquipment(
      await unwrap(
        id
          ? http.PUT('/api/admin/equipments/{id}', { params: { path: { id } }, body })
          : http.POST('/api/admin/equipments', { body }),
      ),
    ),
  deleteEquipment: (id: number) => unwrap(http.DELETE('/api/admin/equipments/{id}', { params: { path: { id } } })),
  setEquipmentStatus: async ({ id, status }: { id: number; status: 'AVAILABLE' | 'UNAVAILABLE' }) =>
    toEquipment(await unwrap(http.PATCH('/api/admin/equipments/{id}/status', { params: { path: { id } }, body: { status } }))),
  uploadEquipmentImage: async ({ id, file }: { id: number; file: File }) =>
    toEquipment(
      await unwrap(
        http.POST('/api/admin/equipments/{id}/image', {
          params: { path: { id } },
          body: { file: file as unknown as string },
          bodySerializer: (b) => {
            const form = new FormData()
            form.append('file', b?.file as unknown as Blob)
            return form
          },
        }),
      ),
    ),
  units: (equipmentId: number) => unwrap(http.GET('/api/admin/equipments/{id}/units', { params: { path: { id: equipmentId } } })),
  setUnitCondition: ({ unitId, condition }: { unitId: number; condition: UnitCondition }) =>
    unwrap(http.PATCH('/api/admin/units/{unitId}', { params: { path: { unitId } }, body: { condition } })),
  addCategory: (body: { name: string; icon?: string }) => unwrap(http.POST('/api/admin/categories', { body })),
  deleteCategory: (id: number) => unwrap(http.DELETE('/api/admin/categories/{id}', { params: { path: { id } } })),
  addLocation: (body: { name: string; building?: string; managerName?: string }) => unwrap(http.POST('/api/admin/locations', { body })),
  deleteLocation: (id: number) => unwrap(http.DELETE('/api/admin/locations/{id}', { params: { path: { id } } })),
  /** 바뀐 유닛 수 */
  reissueQr: async (equipmentIds: number[]) => (await unwrap(http.POST('/api/admin/qr/reissue', { body: { equipmentIds } }))).units,
  qrLabels: (equipmentIds: number[]) => unwrap(http.GET('/api/admin/qr/labels', { params: { query: { equipmentId: equipmentIds } } })),

  // 점검 · 수리 · 폐기
  inspections: () => unwrap(http.GET('/api/admin/inspections')),
  addInspection: (body: Schemas['InspectionRequest']) => unwrap(http.POST('/api/admin/inspections', { body })),
  repairs: () => unwrap(http.GET('/api/admin/repairs')),
  addRepair: (body: Schemas['RepairRequest']) => unwrap(http.POST('/api/admin/repairs', { body })),
  advanceRepair: (id: number) => unwrap(http.PATCH('/api/admin/repairs/{id}/next', { params: { path: { id } } })),
  disposals: () => unwrap(http.GET('/api/admin/disposals')),
  requestDisposal: (body: Schemas['DisposalRequest']) => unwrap(http.POST('/api/admin/disposals', { body })),
  confirmDisposal: (id: number) => unwrap(http.PATCH('/api/admin/disposals/{id}/confirm', { params: { path: { id } } })),

  // 사용자 · 부서
  /** 가입 승인 대기 목록 (먼저 신청한 순서) */
  signupRequests: () => unwrap(http.GET('/api/admin/users', { params: { query: { status: 'PENDING', size: 100 } } })),
  /** 승인된 사용자. q 는 이름·아이디 검색 */
  users: (q: string) => unwrap(http.GET('/api/admin/users', { params: { query: { status: 'ACTIVE', q: q || undefined, size: 100 } } })),
  approveUser: (id: number) => unwrap(http.PATCH('/api/admin/users/{id}/approve', { params: { path: { id } } })),
  rejectUser: (id: number) => unwrap(http.PATCH('/api/admin/users/{id}/reject', { params: { path: { id } } })),
  setRole: ({ id, role }: { id: number; role: Role }) => unwrap(http.PATCH('/api/admin/users/{id}/role', { params: { path: { id } }, body: { role } })),
  setActive: ({ id, active }: { id: number; active: boolean }) =>
    unwrap(http.PATCH('/api/admin/users/{id}/active', { params: { path: { id } }, body: { active } })),
  /** 임시 비밀번호를 돌려준다. 그 사용자는 로그아웃된다 */
  resetPassword: async (id: number) => (await unwrap(http.POST('/api/admin/users/{id}/password-reset', { params: { path: { id } } }))).temporaryPassword,
  departments: () => unwrap(http.GET('/api/admin/departments')),
  addDepartment: (body: { name: string; parentId?: number }) => unwrap(http.POST('/api/admin/departments', { body })),
  renameDepartment: ({ id, name }: { id: number; name: string }) => unwrap(http.PUT('/api/admin/departments/{id}', { params: { path: { id } }, body: { name } })),
  setDepartmentUrgentRental: ({ id, allowed }: { id: number; allowed: boolean }) =>
    unwrap(http.PUT('/api/admin/departments/{id}/urgent-rental', { params: { path: { id } }, body: { allowed } })),
  /** 부서 기본 결재선 (결재 순서대로). 빈 배열이면 결재선 없음 */
  setDepartmentApprovers: ({ id, userIds }: { id: number; userIds: number[] }) =>
    unwrap(http.PUT('/api/admin/departments/{id}/approvers', { params: { path: { id } }, body: { userIds } })),
  deleteDepartment: (id: number) => unwrap(http.DELETE('/api/admin/departments/{id}', { params: { path: { id } } })),

  // 공지 · 감사 로그 · 알림 설정 · 통계
  saveNotice: ({ id, ...body }: { id?: number; tag: string; title: string; body: string }) =>
    unwrap(id ? http.PUT('/api/admin/notices/{id}', { params: { path: { id } }, body }) : http.POST('/api/admin/notices', { body })),
  deleteNotice: (id: number) => unwrap(http.DELETE('/api/admin/notices/{id}', { params: { path: { id } } })),
  auditLogs: (type?: string) => unwrap(http.GET('/api/admin/audit-logs', { params: { query: { type, size: 100 } } })),
  notificationSettings: () => unwrap(http.GET('/api/admin/settings/notifications')),
  saveNotificationSettings: (body: Schemas['NotificationSettingsRequest']) => unwrap(http.PUT('/api/admin/settings/notifications', { body })),
  stats: () => unwrap(http.GET('/api/admin/stats')),
  /** 서버가 만든 CSV 를 받아 파일로 저장한다 */
  downloadStatsCsv: async () => {
    const epoch = getAuthEpoch()
    const pending = http.GET('/api/admin/stats/export', { parseAs: 'blob' })
    const blob = await unwrap(pending)
    const { response } = await pending
    ensureAuthEpoch(epoch)
    const name = decodeURIComponent(/filename\*=UTF-8''([^;]+)/.exec(response.headers.get('Content-Disposition') ?? '')?.[1] ?? `대여현황_${today()}.csv`)
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = url
    a.download = name
    a.click()
    URL.revokeObjectURL(url)
  },
}

type UnitCondition = Schemas['UnitResponse']['condition']
