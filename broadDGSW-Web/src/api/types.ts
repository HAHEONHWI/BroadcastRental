import type { components } from './schema'

/** 백엔드 명세에서 생성한 타입. 실제 API로 옮긴 기능은 여기서 가져다 쓴다. */
type Schemas = components['schemas']

// 화면에서 쓰는 타입. 백엔드 Swagger 명세가 나오면 openapi-typescript 생성 타입으로 바꾼다.

export type Role = 'USER' | 'ADMIN'

export type EquipmentStatus = '대여가능' | '대여중' | '수리중' | '사용불가' | '폐기'

export type RentalStatus =
  | '작성중'
  | '결재중'
  | '승인'
  | '대여중'
  | '반납신청'
  | '반납완료'
  | '연체'
  | '취소'
  | '반려'

export interface Equipment {
  id: string // 자산번호
  name: string
  model: string
  maker: string
  category: string
  location: string
  qty: number
  avail: number
  status: EquipmentStatus
  acquiredAt: string
  hasImage?: boolean
}

export interface Rental {
  id: string
  user: string
  dept: string
  equipmentId: string
  equipmentName: string
  qty: number
  start: string
  end: string
  status: RentalStatus
  urgent?: boolean
  mine?: boolean
}

export interface Notice {
  tag: string
  title: string
  date: string
  body: string
}

export interface Category {
  name: string
  icon: string
}

/** 부서 트리. 하위 부서가 있는 부서는 하위 부서와 세부 직위를 고른다. */
export type Department = Schemas['DepartmentResponse']

/** 로그인한 사용자 (GET /api/me). departmentName 은 "방송부 2학년부" 같은 전체 이름 */
export type User = Schemas['MeResponse']

export type RentType = '일반' | '긴급'

export interface RentRequest {
  type: RentType
  items: { equipmentId: string; qty: number }[]
  start: string
  end: string
  purpose: string
  urgentReason?: string
  note?: string
}

export interface Location {
  name: string
  building: string
  manager: string
}

export type UserStatus = 'PENDING' | 'ACTIVE' | 'REJECTED'

export interface Member {
  loginId: string
  name: string
  dept: string
  position?: string
  role: Role
  status: UserStatus
  active: boolean
  lastLogin: string
  signedUpAt: string
}

export interface Inspection {
  id: string
  equipment: string
  type: '정기점검' | '수시점검'
  date: string
  result: '정상' | '이상' | '수리필요'
  by: string
  memo: string
}

export type RepairStage = '접수' | '진행중' | '완료'

export interface Repair {
  id: string
  equipmentId: string
  equipment: string
  issue: string
  vendor: string
  date: string
  due: string
  stage: RepairStage
}

export interface Disposal {
  equipmentId: string
  reason: string
  date: string
  state: '검토중' | '폐기완료'
}

export interface AuditLog {
  at: string
  user: string
  type: string
  message: string
  ip: string
}

export type SignupRequest = Schemas['SignupRequest']

/** 관리자 화면의 사용자 행. createdAt 이 가입 신청일 */
export type AdminUser = Schemas['AdminUserResponse']
