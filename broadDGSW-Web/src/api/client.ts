import { AUDIT_LOGS, DISPOSALS, INSPECTIONS, MEMBERS, REPAIRS } from '../mocks/admin'
import { CATEGORIES, DEPARTMENTS, EQUIPMENT, LOCATIONS, MOCK_TODAY, NOTICES, RENTALS } from '../mocks/data'
import type {
  Category,
  Department,
  Equipment,
  EquipmentStatus,
  Inspection,
  Location,
  Rental,
  RentalStatus,
  RentRequest,
  Role,
  SignupRequest,
  User,
} from './types'

/*
 * 지금은 목 데이터로 동작하는 API 계층.
 * 백엔드가 준비되면 함수 안쪽만 openapi-fetch 호출로 바꾸고, 화면 코드는 그대로 둔다.
 */

const wait = <T,>(value: T, ms = 120) => new Promise<T>((resolve) => setTimeout(() => resolve(value), ms))

export class ApiError extends Error {
  readonly code: string
  constructor(code: string, message: string) {
    super(message)
    this.code = code
  }
}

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
  favorites: new Set(['EQ-2025-0001', 'EQ-2025-0007']),
}
let seq = 40

export const today = () => MOCK_TODAY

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

/** 대여 상태 전이. 허용되지 않은 전이는 409 */
const TRANSITIONS: Record<string, { from: RentalStatus[]; to: RentalStatus }> = {
  approve: { from: ['결재중'], to: '승인' },
  reject: { from: ['결재중'], to: '반려' },
  checkout: { from: ['승인'], to: '대여중' },
  return: { from: ['대여중', '반납신청', '연체'], to: '반납완료' },
  cancel: { from: ['결재중', '승인'], to: '취소' },
}

export const api = {
  login: async (loginId: string, password: string): Promise<User> => {
    if (!loginId || !password) throw new ApiError('INVALID_INPUT', '아이디와 비밀번호를 입력하세요.')
    const member = db.members.find((m) => m.loginId === loginId)
    if (loginId === 'pending' || member?.status === 'PENDING') throw new ApiError('USER_PENDING', '관리자 승인 대기 중인 계정입니다.')
    if (loginId === 'rejected' || member?.status === 'REJECTED') throw new ApiError('USER_REJECTED', '가입이 거절된 계정입니다. 방송실에 문의하세요.')
    const role: Role = loginId === 'admin' ? 'ADMIN' : (member?.role ?? 'USER')
    return wait({ loginId, name: member?.name ?? '김지훈', role, dept: member?.dept ?? '방송부 2학년부', position: member?.position ?? '장비 담당' })
  },
  signup: async (req: SignupRequest): Promise<void> => {
    if (!req.name || !req.loginId || !req.password || !req.departmentId)
      throw new ApiError('INVALID_INPUT', '필수 항목을 모두 입력하세요.')
    if (db.members.some((m) => m.loginId === req.loginId)) throw new ApiError('DUPLICATE_LOGIN_ID', '이미 사용 중인 아이디입니다.')
    const parent = db.departments.find((d) => d.id === req.departmentId || d.children?.some((c) => c.id === req.departmentId))
    const child = parent?.children?.find((c) => c.id === req.departmentId)
    db.members.push({ loginId: req.loginId, name: req.name, dept: child ? `${parent!.name} ${child.name}` : (parent?.name ?? ''), position: req.position, role: 'USER', status: 'PENDING', active: false, lastLogin: '-', signedUpAt: MOCK_TODAY })
    return wait(undefined)
  },

  departments: () => wait(structuredClone(db.departments)),
  categories: () => wait([...db.categories]),
  locations: () => wait(db.locations.map((l) => l.name)),
  locationDetails: () => wait([...db.locations]),
  notices: () => wait(NOTICES),

  equipmentList: () => wait([...db.equipment]),
  equipment: async (id: string) => wait(findOr404(db.equipment, (e) => e.id === id, '장비')),
  equipmentRentals: (id: string) => wait(db.rentals.filter((r) => r.equipmentId === id)),

  allRentals: () => wait([...db.rentals]),
  myRentals: () => wait(db.rentals.filter((r) => r.mine)),
  createRental: async (req: RentRequest): Promise<Rental> => {
    if (!req.items.length) throw new ApiError('INVALID_INPUT', '대여할 장비를 선택하세요.')
    const first = findOr404(db.equipment, (e) => e.id === req.items[0].equipmentId, '장비')
    const created: Rental = {
      id: `R-2609-0${seq++}`,
      user: '김지훈',
      dept: '방송부 2학년부',
      equipmentId: first.id,
      equipmentName: req.items.length > 1 ? `${first.name} 외 ${req.items.length - 1}종` : first.name,
      qty: req.items.reduce((sum, i) => sum + i.qty, 0),
      start: req.start,
      end: req.end,
      status: req.type === '긴급' ? '승인' : '결재중',
      urgent: req.type === '긴급',
      mine: true,
    }
    db.rentals.unshift(created)
    return wait(created)
  },
  cancelRental: async (id: string) => {
    const r = findOr404(db.rentals, (x) => x.id === id, '대여')
    if (r.status !== '결재중') throw new ApiError('INVALID_STATE', '승인 전에만 취소할 수 있습니다.')
    r.status = '취소'
    return wait(undefined)
  },
  requestReturn: async (id: string) => {
    findOr404(db.rentals, (x) => x.id === id, '대여').status = '반납신청'
    return wait(undefined)
  },

  favorites: () => wait([...db.favorites]),
  toggleFavorite: async (id: string) => {
    if (db.favorites.has(id)) db.favorites.delete(id)
    else db.favorites.add(id)
    return wait([...db.favorites])
  },
}

/** 관리자 전용 API (/api/admin/**) */
export const adminApi = {
  // 대여 처리
  transitionRental: async ({ id, action }: { id: string; action: keyof typeof TRANSITIONS }) => {
    const r = findOr404(db.rentals, (x) => x.id === id, '대여')
    const t = TRANSITIONS[action]
    if (!t.from.includes(r.status)) throw new ApiError('INVALID_STATE', `${r.status} 상태에서는 처리할 수 없습니다.`)
    const eq = db.equipment.find((e) => e.id === r.equipmentId)
    if (eq && action === 'checkout') eq.avail = Math.max(0, eq.avail - r.qty)
    if (eq && action === 'return') eq.avail = Math.min(eq.qty, eq.avail + r.qty)
    r.status = t.to
    log('대여', `${r.id} ${t.to}`)
    return wait(undefined)
  },

  // 장비
  saveEquipment: async (eq: Equipment) => {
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
  decideSignup: async ({ loginId, approve }: { loginId: string; approve: boolean }) => {
    const m = findOr404(db.members, (x) => x.loginId === loginId, '사용자')
    m.status = approve ? 'ACTIVE' : 'REJECTED'
    m.active = approve
    log('권한', `${m.name} 가입 ${approve ? '승인' : '거절'}`)
    return wait(undefined)
  },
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
  addDepartment: async ({ name, parentId }: { name: string; parentId?: string }) => {
    const id = `dept-${seq++}`
    if (parentId) {
      const parent = findOr404(db.departments, (d) => d.id === parentId, '부서')
      parent.children = [...(parent.children ?? []), { id, name }]
    } else db.departments.push({ id, name })
    return wait(undefined)
  },
  deleteDepartment: async (id: string) => {
    const label = (d: Department, parent?: Department) => (parent ? `${parent.name} ${d.name}` : d.name)
    for (const d of db.departments) {
      if (d.id === id) {
        if (d.children?.length) throw new ApiError('IN_USE', '하위 부서를 먼저 삭제하세요.')
        if (db.members.some((m) => m.dept === label(d))) throw new ApiError('IN_USE', '소속 유저가 있어 삭제할 수 없습니다.')
        db.departments = db.departments.filter((x) => x.id !== id)
        return wait(undefined)
      }
      const child = d.children?.find((c) => c.id === id)
      if (child) {
        if (db.members.some((m) => m.dept === label(child, d))) throw new ApiError('IN_USE', '소속 유저가 있어 삭제할 수 없습니다.')
        d.children = d.children!.filter((c) => c.id !== id)
        return wait(undefined)
      }
    }
    throw new ApiError('NOT_FOUND', '부서를 찾을 수 없습니다.')
  },
  auditLogs: () => wait([...db.logs]),
}
