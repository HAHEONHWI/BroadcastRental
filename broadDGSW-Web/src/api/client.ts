import { AUDIT_LOGS, DISPOSALS, INSPECTIONS, MEMBERS, REPAIRS } from '../mocks/admin'
import { dot, localDate } from '../lib/format'
import { CATEGORIES, DEPARTMENTS, EQUIPMENT, LOCATIONS, MOCK_TODAY, RENTALS } from '../mocks/data'
import type {
  AdminEquipment,
  AdminRental,
  AdminReservation,
  Category,
  Department,
  Equipment,
  EquipmentStatus,
  HomeSummary,
  Inspection,
  Location,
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

import { ApiError, http, unwrap } from './http'
import type { components } from './schema'

export { ApiError }

/*
 * 화면이 쓰는 API 계층. 인증, 가입 승인, 장비 조회·공지·관심 장비는 실제 백엔드를 부르고,
 * 나머지는 아직 목 데이터로 동작한다. 백엔드가 준비되는 대로 함수 안쪽만 http 호출로 바꾼다.
 */

const wait = <T,>(value: T, ms = 120) => new Promise<T>((resolve) => setTimeout(() => resolve(value), ms))

// 목 저장소: 화면끼리 같은 데이터를 보도록 한 곳에서 바꾼다
const db = {
  equipment: [...EQUIPMENT],
  rentals: [...RENTALS],
  categories: [...CATEGORIES],
  locations: [...LOCATIONS],
  departments: structuredClone(DEPARTMENTS),
  members: [...MEMBERS],
  inspections: [...INSPECTIONS],
  repairs: [...REPAIRS],
  disposals: [...DISPOSALS],
  logs: [...AUDIT_LOGS],
}
let seq = 40

/** 이 기기 시간대의 오늘 (YYYY-MM-DD) */
export const today = () => localDate(new Date().toISOString())

function findOr404<T>(list: T[], pred: (x: T) => boolean, what: string) {
  const found = list.find(pred)
  if (!found) throw new ApiError('NOT_FOUND', `${what}을(를) 찾을 수 없습니다.`)
  return found
}

function log(type: string, message: string) {
  const d = new Date()
  const pad = (n: number) => String(n).padStart(2, '0')
  db.logs.unshift({ at: `${MOCK_TODAY.slice(5, 7)}.${MOCK_TODAY.slice(8)} ${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`, user: '김지훈', type, message, ip: '10.2.14.31' })
}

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
  departments: () => unwrap(http.GET('/api/departments')),
  categories: (): Promise<Category[]> => unwrap(http.GET('/api/categories')),
  locations: async () => (await unwrap(http.GET('/api/locations'))).map((l) => l.name),
  locationDetails: () => wait([...db.locations]),
  notices: async () => (await unwrap(http.GET('/api/notices', { params: { query: { size: 50 } } }))).content.map(toNotice),
  homeSummary: (): Promise<HomeSummary> => unwrap(http.GET('/api/home/summary')),

  equipmentList: async () => (await unwrap(http.GET('/api/equipments'))).map(toEquipment),
  equipment: async (id: number) => toEquipment(await unwrap(http.GET('/api/equipments/{id}', { params: { path: { id } } }))),
  /** from 부터 days 일 동안 날짜별 예약 수량. equipmentId 를 주면 그 장비만 */
  schedule: async (from: string, days: number, equipmentId?: number): Promise<Schedule> => {
    const res = await unwrap(http.GET('/api/equipments/schedule', { params: { query: { from, days, equipmentId } } }))
    return { from: res.from, booked: new Map(res.rows.map((r) => [r.equipmentId, r.booked])) }
  },

  /** 내 대여 내역 (최근 신청 순) */
  myRentals: async () => (await unwrap(http.GET('/api/reservations/me', { params: { query: { size: 100 } } }))).content.map(toRental),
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

  /** 관심 장비 ID 목록 (로그인 필요) */
  favorites: () => unwrap(http.GET('/api/favorites')),
  /** on 이면 해제, 아니면 추가하고 바뀐 목록을 돌려준다 */
  toggleFavorite: async ({ id, on }: { id: number; on: boolean }) => {
    const path = { params: { path: { equipmentId: id } } }
    await unwrap(on ? http.DELETE('/api/favorites/{equipmentId}', path) : http.PUT('/api/favorites/{equipmentId}', path))
    return api.favorites()
  },
}

/** 관리자 전용 API (/api/admin/**) */
export const adminApi = {
  // 대여 처리
  reservations: async (statuses: RentalStatus[]) =>
    (await unwrap(http.GET('/api/admin/reservations', { params: { query: { status: statuses.map((s) => RENTAL_STATUS_API[s]), size: 200 } } }))).content.map(
      toAdminReservation,
    ),
  reservationSummary: () => unwrap(http.GET('/api/admin/reservations/summary')),
  handleReservation: async ({ id, action }: { id: number; action: ReservationAction; no?: string }) =>
    toAdminReservation(await unwrap(http.PATCH('/api/admin/reservations/{id}/{action}', { params: { path: { id, action } } }))),
  /** 보냈으면 true (알림 채널이 없으면 false) */
  remind: async (id: number) => (await unwrap(http.POST('/api/admin/reservations/{id}/remind', { params: { path: { id } } }))).sent,
  // 통계 화면용 목 데이터 (4단계에서 통계 API로 바꾼다)
  rentals: (): Promise<AdminRental[]> => wait([...db.rentals]),

  // 장비 (3단계까지 목 데이터)
  equipmentList: () => wait([...db.equipment]),
  categories: () => wait([...db.categories]),
  saveEquipment: async (eq: AdminEquipment) => {
    const i = db.equipment.findIndex((e) => e.id === eq.id)
    if (i >= 0) db.equipment[i] = eq
    else db.equipment.push({ ...eq, id: `EQ-2026-${String(db.equipment.length + 1).padStart(4, '0')}` })
    log('장비', `${eq.name} ${i >= 0 ? '수정' : '등록'}`)
    return wait(undefined)
  },
  deleteEquipment: async (id: string) => {
    if (db.rentals.some((r) => r.equipmentId === id && ['승인', '대여중', '반납신청', '연체'].includes(r.status)))
      throw new ApiError('IN_USE', '진행 중인 대여가 있어 삭제할 수 없습니다.')
    db.equipment = db.equipment.filter((e) => e.id !== id)
    log('장비', `${id} 삭제`)
    return wait(undefined)
  },
  setEquipmentStatus: async ({ id, status }: { id: string; status: EquipmentStatus }) => {
    const eq = findOr404(db.equipment, (e) => e.id === id, '장비')
    log('장비', `${id} 상태 변경: ${eq.status} → ${status}`)
    eq.status = status
    return wait(undefined)
  },
  addCategory: async (c: Category) => {
    if (db.categories.some((x) => x.name === c.name)) throw new ApiError('DUPLICATE', '이미 있는 분류입니다.')
    db.categories.push(c)
    return wait(undefined)
  },
  deleteCategory: async (name: string) => {
    if (db.equipment.some((e) => e.category === name)) throw new ApiError('IN_USE', '이 분류를 쓰는 장비가 있어 삭제할 수 없습니다.')
    db.categories = db.categories.filter((c) => c.name !== name)
    return wait(undefined)
  },
  addLocation: async (l: Location) => {
    if (db.locations.some((x) => x.name === l.name)) throw new ApiError('DUPLICATE', '이미 있는 보관장소입니다.')
    db.locations.push(l)
    return wait(undefined)
  },
  deleteLocation: async (name: string) => {
    if (db.equipment.some((e) => e.location === name)) throw new ApiError('IN_USE', '이 장소에 보관 중인 장비가 있어 삭제할 수 없습니다.')
    db.locations = db.locations.filter((l) => l.name !== name)
    return wait(undefined)
  },

  // 점검 · 수리 · 폐기
  inspections: () => wait([...db.inspections]),
  addInspection: async (x: Omit<Inspection, 'id' | 'by'>) => {
    db.inspections.unshift({ ...x, id: `IN-${String(seq++).padStart(4, '0')}`, by: '김지훈' })
    return wait(undefined)
  },
  repairs: () => wait([...db.repairs]),
  addRepair: async (x: { equipmentId: string; issue: string; vendor: string; due: string }) => {
    const eq = findOr404(db.equipment, (e) => e.id === x.equipmentId, '장비')
    db.repairs.unshift({ ...x, id: `RP-0${seq++}`, equipment: eq.name, date: MOCK_TODAY, stage: '접수' })
    eq.status = '수리중'
    return wait(undefined)
  },
  advanceRepair: async (id: string) => {
    const r = findOr404(db.repairs, (x) => x.id === id, '수리')
    r.stage = r.stage === '접수' ? '진행중' : '완료'
    const eq = db.equipment.find((e) => e.id === r.equipmentId)
    if (eq && r.stage === '완료') eq.status = '대여가능'
    return wait(undefined)
  },
  disposals: () => wait([...db.disposals]),
  addDisposal: async (x: { equipmentId: string; reason: string }) => {
    db.disposals.unshift({ ...x, date: MOCK_TODAY, state: '검토중' })
    return wait(undefined)
  },
  confirmDisposal: async (equipmentId: string) => {
    findOr404(db.disposals, (x) => x.equipmentId === equipmentId, '폐기 요청').state = '폐기완료'
    const eq = db.equipment.find((e) => e.id === equipmentId)
    if (eq) {
      eq.status = '폐기'
      eq.avail = 0
    }
    return wait(undefined)
  },

  // 사용자 · 부서
  members: () => wait(db.members.map((m) => ({ ...m }))),
  /** 가입 승인 대기 목록 (먼저 신청한 순서) */
  signupRequests: () => unwrap(http.GET('/api/admin/users', { params: { query: { status: 'PENDING', size: 100 } } })),
  approveUser: (id: number) => unwrap(http.PATCH('/api/admin/users/{id}/approve', { params: { path: { id } } })),
  rejectUser: (id: number) => unwrap(http.PATCH('/api/admin/users/{id}/reject', { params: { path: { id } } })),
  setRole: async ({ loginId, role }: { loginId: string; role: Role }) => {
    const m = findOr404(db.members, (x) => x.loginId === loginId, '사용자')
    log('권한', `${m.name} 권한 변경: ${m.role === 'ADMIN' ? '관리자' : '유저'} → ${role === 'ADMIN' ? '관리자' : '유저'}`)
    m.role = role
    return wait(undefined)
  },
  toggleActive: async (loginId: string) => {
    const m = findOr404(db.members, (x) => x.loginId === loginId, '사용자')
    m.active = !m.active
    return wait(undefined)
  },
  departments: () => wait(structuredClone(db.departments)),
  addDepartment: async ({ name, parentId }: { name: string; parentId?: number }) => {
    const id = 100 + seq++
    if (parentId) {
      const parent = findOr404(db.departments, (d) => d.id === parentId, '부서')
      parent.children = [...parent.children, { id, name, children: [] }]
    } else db.departments.push({ id, name, children: [] })
    return wait(undefined)
  },
  deleteDepartment: async (id: number) => {
    const label = (d: Department, parent?: Department) => (parent ? `${parent.name} ${d.name}` : d.name)
    for (const d of db.departments) {
      if (d.id === id) {
        if (d.children.length) throw new ApiError('IN_USE', '하위 부서를 먼저 삭제하세요.')
        if (db.members.some((m) => m.dept === label(d))) throw new ApiError('IN_USE', '소속 유저가 있어 삭제할 수 없습니다.')
        db.departments = db.departments.filter((x) => x.id !== id)
        return wait(undefined)
      }
      const child = d.children.find((c) => c.id === id)
      if (child) {
        if (db.members.some((m) => m.dept === label(child, d))) throw new ApiError('IN_USE', '소속 유저가 있어 삭제할 수 없습니다.')
        d.children = d.children.filter((c) => c.id !== id)
        return wait(undefined)
      }
    }
    throw new ApiError('NOT_FOUND', '부서를 찾을 수 없습니다.')
  },
  auditLogs: () => wait([...db.logs]),
}
