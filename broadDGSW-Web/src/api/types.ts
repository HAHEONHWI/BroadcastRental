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

/** 장비 조회 화면용 장비. GET /api/equipments 응답을 화면 상태(한글)로 바꾼 것 */
export interface Equipment {
  id: number
  assetNo: string
  name: string
  model: string
  maker: string
  category: string
  location: string
  /** 보유 수량(분실 제외) */
  qty: number
  /** 지금 빌릴 수 있는 수량 */
  avail: number
  /** 지금 대여·예약된 수량 */
  rented: number
  status: EquipmentStatus
  /** 취득일 (없으면 빈 문자열) */
  acquiredAt: string
  imageUrl?: string
}

/** 관리자 장비 화면용 목 타입 (id 는 자산번호). 3단계에서 관리자 API 타입으로 바꾼다 */
export interface AdminEquipment {
  id: string
  name: string
  model: string
  maker: string
  category: string
  location: string
  qty: number
  avail: number
  status: EquipmentStatus
  acquiredAt: string
  imageUrl?: string
}

/** 날짜별 예약 수량. booked[equipmentId][i] 는 from + i 일에 예약된 수량 */
export interface Schedule {
  from: string
  booked: Map<number, number[]>
}

export type HomeSummary = Schemas['HomeSummaryResponse']

/** 대여 한 건 (GET /api/reservations/me, /api/home/rentals). 여러 장비면 equipmentName 은 "A 외 1종" */
export interface Rental {
  id: number
  /** 대여 번호 R-2610-001 (홈 대여 현황에서는 빈 문자열) */
  no: string
  /** 첫 장비 */
  equipmentId: number
  equipmentName: string
  category: string
  qty: number
  start: string
  end: string
  status: RentalStatus
  urgent: boolean
}

/** 관리자 대여 화면의 한 건 (GET /api/admin/reservations) */
export interface AdminReservation {
  id: number
  no: string
  user: string
  loginId: string
  dept: string
  equipmentName: string
  qty: number
  start: string
  end: string
  status: RentalStatus
  urgent: boolean
  /** 긴급대여인데 아직 관리자가 처리하지 않음 */
  needsPostApproval: boolean
}

export type ReservationAction = 'approve' | 'reject' | 'checkout' | 'return' | 'cancel'

/** 관리자 통계 화면용 목 타입. 3단계에서 관리자 API 타입으로 바꾼다 */
export interface AdminRental {
  id: string
  user: string
  dept: string
  /** 자산번호 */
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
  id: number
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
  items: { equipmentId: number; qty: number }[]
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
