import type { AuditLog, Disposal, Inspection, Member, Repair } from '../api/types'

// 관리자 화면용 샘플 데이터 (디자인 시안 기준, 부서는 우리 부서 구조로 바꿈)

export const MEMBERS: Member[] = [
  { loginId: 'T2015233', name: '박성호', dept: '교사', role: 'ADMIN', status: 'ACTIVE', active: true, lastLogin: '09.29 08:57', signedUpAt: '2026-03-02' },
  { loginId: 'T2017815', name: '정우진', dept: '교사', role: 'ADMIN', status: 'ACTIVE', active: true, lastLogin: '09.28 18:03', signedUpAt: '2026-03-02' },
  { loginId: '2419', name: '김지훈', dept: '방송부 2학년부', position: '장비 담당', role: 'ADMIN', status: 'ACTIVE', active: true, lastLogin: '09.29 09:12', signedUpAt: '2026-03-04' },
  { loginId: '2405', name: '송예린', dept: '방송부 2학년부', position: '촬영', role: 'USER', status: 'ACTIVE', active: true, lastLogin: '09.29 09:05', signedUpAt: '2026-03-04' },
  { loginId: '2312', name: '이서연', dept: '입학홍보부 1학년부', position: '홍보 영상', role: 'USER', status: 'ACTIVE', active: true, lastLogin: '09.27 14:22', signedUpAt: '2026-03-10' },
  { loginId: '2308', name: '최유나', dept: '방송부 1학년부', position: '음향', role: 'USER', status: 'ACTIVE', active: false, lastLogin: '09.20 11:10', signedUpAt: '2026-03-10' },
  { loginId: '2321', name: '오태양', dept: '방송부 1학년부', position: '촬영', role: 'USER', status: 'ACTIVE', active: true, lastLogin: '09.28 12:40', signedUpAt: '2026-03-11' },
  { loginId: '2317', name: '문재현', dept: '방송부 1학년부', position: '편집', role: 'USER', status: 'PENDING', active: false, lastLogin: '-', signedUpAt: '2026-09-28' },
  { loginId: '2326', name: '한소희', dept: '입학홍보부 2학년부', position: '사회', role: 'USER', status: 'PENDING', active: false, lastLogin: '-', signedUpAt: '2026-09-29' },
  { loginId: 'T2019004', name: '강도윤', dept: '교사', role: 'USER', status: 'PENDING', active: false, lastLogin: '-', signedUpAt: '2026-09-29' },
]

export const INSPECTIONS: Inspection[] = [
  { id: 'IN-0912', equipment: '소니 FX3 시네마 카메라', type: '정기점검', date: '2026-09-15', result: '정상', by: '박성호', memo: '센서·마운트 정상, 펌웨어 최신' },
  { id: 'IN-0911', equipment: '슈어 무선마이크 세트', type: '수시점검', date: '2026-09-12', result: '수리필요', by: '정우진', memo: '수신기 2대 채널 끊김' },
  { id: 'IN-0908', equipment: '고프로 HERO12 Black', type: '수시점검', date: '2026-09-08', result: '이상', by: '최민아', memo: '메인보드 침수 고장, 수리비 과다' },
  { id: 'IN-0903', equipment: '로데 와이어리스 GO II', type: '정기점검', date: '2026-09-03', result: '정상', by: '박성호', memo: '-' },
]

export const REPAIRS: Repair[] = [
  { id: 'RP-031', equipmentId: 'EQ-2025-0006', equipment: '슈어 무선마이크 세트', issue: '수신기 채널 끊김 (2대)', vendor: '사운드솔루션', date: '2026-09-13', due: '2026-10-02', stage: '진행중' },
  { id: 'RP-033', equipmentId: 'EQ-2025-0011', equipment: '어퓨처 amaran 200x 조명', issue: '팬 소음 · 밝기 저하 (1대)', vendor: '어퓨처 공인 서비스', date: '2026-09-24', due: '2026-09-30', stage: '접수' },
  { id: 'RP-032', equipmentId: 'EQ-2025-0001', equipment: '소니 FX3 시네마 카메라', issue: 'SDI 출력 불량 (1대)', vendor: '소니 서비스센터', date: '2026-09-18', due: '2026-10-06', stage: '접수' },
  { id: 'RP-029', equipmentId: 'EQ-2025-0004', equipment: '시그마 18-35mm F1.8 Art', issue: '렌즈 AF 모터 점검', vendor: '소니 서비스센터', date: '2026-09-01', due: '2026-09-05', stage: '완료' },
]

export const DISPOSALS: Disposal[] = [
  { equipmentId: 'EQ-2025-0009', reason: '침수로 메인보드 고장 · 수리비가 잔존가 초과', date: '2026-09-20', state: '검토중' },
  { equipmentId: 'EQ-2025-0013', reason: '내구연한 경과 · 채널 잡음', date: '2026-09-10', state: '폐기완료' },
]

export const AUDIT_LOGS: AuditLog[] = [
  { at: '09.29 09:12:44', user: '김지훈', type: '로그인', message: '관리자 화면 접속', ip: '10.2.14.31' },
  { at: '09.29 08:57:10', user: '박성호', type: '장비', message: 'EQ-2025-0006 상태 변경: 대여가능 → 수리중', ip: '10.2.11.8' },
  { at: '09.28 17:40:02', user: '박성호', type: '대여', message: 'R-2609-009 반납 처리', ip: '10.2.11.8' },
  { at: '09.28 15:21:37', user: '김지훈', type: '권한', message: '정우진 권한 변경: 유저 → 관리자', ip: '10.2.14.31' },
  { at: '09.28 11:03:15', user: '박성호', type: '대여', message: 'R-2609-019 승인', ip: '10.2.11.8' },
  { at: '09.27 18:00:00', user: '시스템', type: '알림', message: '연체 알림 발송 2건', ip: '-' },
  { at: '09.27 10:18:52', user: '최민아', type: '장비', message: 'EQ-2025-0009 폐기 요청 등록', ip: '10.2.20.14' },
]

/** 통계 화면의 최근 6개월 집계 (백엔드 통계 API가 생기면 대체) */
export const TOP_EQUIPMENT: [string, number][] = [
  ['로데 와이어리스 GO II', 46],
  ['소니 FX3 시네마 카메라', 41],
  ['캐논 XF605 캠코더', 38],
  ['시그마 18-35mm F1.8 Art', 27],
  ['소니 FE 24-70mm GM II', 22],
  ['글라이드기어 프롬프터', 17],
]

export const DEPT_USAGE: [string, number, number][] = [
  ['방송부 2학년부', 58, 1],
  ['방송부 1학년부', 44, 1],
  ['입학홍보부 2학년부', 31, 0],
  ['입학홍보부 1학년부', 26, 0],
  ['교사', 12, 0],
]

export const NOTIFY_SETTINGS = [
  { label: '반납 예정 알림', desc: '반납 예정일 1일 전 신청자에게 발송', on: true },
  { label: '연체 알림', desc: '연체 발생 시 신청자와 담당 교사에게 매일 발송', on: true },
  { label: '승인 요청 알림', desc: '새 대여 신청과 가입 신청이 들어오면 관리자에게 발송', on: true },
  { label: '재고 소진 알림', desc: '대여 가능 수량이 0이 되면 관리자에게 발송', on: false },
  { label: '수리 완료 알림', desc: '수리 완료 시 담당 관리자에게 발송', on: true },
]

export const NOTIFY_CHANNELS = [
  { label: '이메일', on: true },
  { label: 'Discord', on: true },
]
