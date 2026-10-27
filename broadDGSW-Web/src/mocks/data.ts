import type { AdminEquipment, AdminRental, Category, Department, Location } from '../api/types'
import macbook from '../assets/macbook.png'

// 디자인 시안의 샘플 데이터. 백엔드 API가 붙으면 이 파일은 개발용 목 데이터로만 남긴다.
export const MOCK_TODAY = '2026-09-29'

export const ORG_NAME = '입학정보부'

/** 관리자 부서 화면용 목 데이터. id는 백엔드 시드(V4)와 같다 */
export const DEPARTMENTS: Department[] = [
  { id: 1, name: '교사', children: [] },
  {
    id: 2,
    name: '방송부',
    children: [
      { id: 4, name: '1학년부', children: [] },
      { id: 5, name: '2학년부', children: [] },
    ],
  },
  {
    id: 3,
    name: '입학홍보부',
    children: [
      { id: 6, name: '1학년부', children: [] },
      { id: 7, name: '2학년부', children: [] },
    ],
  },
]

export const CATEGORIES: Category[] = [
  { name: '카메라', icon: 'camera' },
  { name: '렌즈', icon: 'aperture' },
  { name: '삼각대', icon: 'tripod' },
  { name: '프롬프터', icon: 'monitor' },
  { name: '액션캠', icon: 'video' },
  { name: '마이크', icon: 'microphone' },
  { name: '조명', icon: 'lightbulb' },
  { name: '음향', icon: 'speaker' },
]

export const LOCATIONS: Location[] = [
  { name: '방송실 장비보관함 A', building: '본관 2층 방송실', manager: '박성호' },
  { name: '방송실 장비보관함 B', building: '본관 2층 방송실', manager: '박성호' },
  { name: '스튜디오 1', building: '본관 2층', manager: '정우진' },
  { name: '부조정실', building: '본관 2층', manager: '정우진' },
  { name: '강당 음향실', building: '강당', manager: '최민아' },
]

/** 관리자 장비 화면용. 사용자 화면은 백엔드 데모 데이터(R__local_seed.sql)를 쓴다 */
export const EQUIPMENT: AdminEquipment[] = [
  { id: 'EQ-2025-0001', name: '소니 FX3 시네마 카메라', model: 'ILME-FX3 · 풀프레임 4K', maker: 'Sony', category: '카메라', location: '방송실 장비보관함 A', qty: 3, avail: 2, status: '대여가능', acquiredAt: '2025-03-12' },
  { id: 'EQ-2025-0002', name: '캐논 XF605 캠코더', model: '4K UHD · 15배 줌', maker: 'Canon', category: '카메라', location: '방송실 장비보관함 A', qty: 2, avail: 0, status: '대여중', acquiredAt: '2025-03-12' },
  { id: 'EQ-2025-0003', name: '소니 FE 24-70mm GM II', model: 'SEL2470GM2 · F2.8', maker: 'Sony', category: '렌즈', location: '방송실 장비보관함 A', qty: 4, avail: 3, status: '대여가능', acquiredAt: '2025-04-02' },
  { id: 'EQ-2025-0004', name: '시그마 18-35mm F1.8 Art', model: 'E마운트', maker: 'Sigma', category: '렌즈', location: '방송실 장비보관함 A', qty: 3, avail: 1, status: '대여가능', acquiredAt: '2025-09-10' },
  { id: 'EQ-2025-0005', name: '맨프로토 비디오 삼각대', model: 'MVK502AM · 플루이드 헤드', maker: 'Manfrotto', category: '삼각대', location: '방송실 장비보관함 B', qty: 6, avail: 6, status: '대여가능', acquiredAt: '2025-09-10' },
  { id: 'EQ-2025-0006', name: '슈어 무선마이크 세트', model: 'BLX288 / PG58', maker: 'Shure', category: '마이크', location: '부조정실', qty: 5, avail: 0, status: '수리중', acquiredAt: '2024-11-20' },
  { id: 'EQ-2025-0007', name: '로데 와이어리스 GO II', model: '2채널 무선 핀마이크', maker: 'RØDE', category: '마이크', location: '방송실 장비보관함 B', qty: 8, avail: 5, status: '대여가능', acquiredAt: '2025-02-18' },
  { id: 'EQ-2025-0008', name: '글라이드기어 프롬프터', model: 'TMP100 · 태블릿 거치형', maker: 'Glide Gear', category: '프롬프터', location: '스튜디오 1', qty: 2, avail: 0, status: '대여중', acquiredAt: '2025-01-08' },
  { id: 'EQ-2025-0009', name: '고프로 HERO12 Black', model: '5.3K · 미디어 모듈 포함', maker: 'GoPro', category: '액션캠', location: '방송실 장비보관함 B', qty: 4, avail: 0, status: '사용불가', acquiredAt: '2024-06-30' },
  { id: 'EQ-2025-0010', name: 'DJI 오즈모 액션 4', model: '4K 120fps · 방수', maker: 'DJI', category: '액션캠', location: '방송실 장비보관함 B', qty: 4, avail: 3, status: '대여가능', acquiredAt: '2024-08-14' },
  { id: 'EQ-2025-0011', name: '어퓨처 amaran 200x 조명', model: 'LED 바이컬러 · 소프트박스', maker: 'Aputure', category: '조명', location: '스튜디오 1', qty: 2, avail: 1, status: '대여가능', acquiredAt: '2025-09-10' },
  { id: 'EQ-2025-0012', name: '젠하이저 MKE 600 샷건 마이크', model: '붐폴 · 윈드쉴드 포함', maker: 'Sennheiser', category: '마이크', location: '방송실 장비보관함 B', qty: 6, avail: 4, status: '대여가능', acquiredAt: '2025-09-10' },
  { id: 'EQ-2025-0013', name: '야마하 MG10XU 믹서', model: '10채널 아날로그 믹서', maker: 'Yamaha', category: '음향', location: '강당 음향실', qty: 2, avail: 0, status: '폐기', acquiredAt: '2019-05-06' },
  { id: 'EQ-2025-0014', name: '맥북 에어 13 (편집용)', model: 'M3 · 16GB · 512GB', maker: 'Apple', category: '음향', location: '부조정실', qty: 2, avail: 2, status: '대여가능', acquiredAt: '2025-03-02', imageUrl: macbook },
]


/** 관리자 대여·통계 화면용. 사용자 화면은 실제 예약 API를 쓴다 */
export const RENTALS: AdminRental[] = [
  { id: 'R-2609-027', user: '김지훈', dept: '방송부 2학년부', equipmentId: 'EQ-2025-0004', equipmentName: '시그마 18-35mm F1.8 Art', qty: 1, start: '2026-10-06', end: '2026-10-08', status: '결재중', mine: true },
  { id: 'R-2609-019', user: '김지훈', dept: '방송부 2학년부', equipmentId: 'EQ-2025-0011', equipmentName: '어퓨처 amaran 200x 조명', qty: 1, start: '2026-10-01', end: '2026-10-03', status: '승인', mine: true },
  { id: 'R-2609-014', user: '김지훈', dept: '방송부 2학년부', equipmentId: 'EQ-2025-0014', equipmentName: '맥북 에어 13 (편집용)', qty: 1, start: '2026-09-22', end: '2026-10-02', status: '대여중', mine: true },
  { id: 'R-2609-011', user: '김지훈', dept: '방송부 2학년부', equipmentId: 'EQ-2025-0012', equipmentName: '젠하이저 MKE 600 샷건 마이크', qty: 2, start: '2026-09-15', end: '2026-09-30', status: '대여중', mine: true },
  { id: 'R-2608-033', user: '김지훈', dept: '방송부 2학년부', equipmentId: 'EQ-2025-0003', equipmentName: '소니 FE 24-70mm GM II', qty: 1, start: '2026-08-28', end: '2026-08-29', status: '반려', mine: true },
  { id: 'R-2608-012', user: '김지훈', dept: '방송부 2학년부', equipmentId: 'EQ-2025-0005', equipmentName: '맨프로토 비디오 삼각대', qty: 2, start: '2026-08-12', end: '2026-08-14', status: '반납완료', mine: true },
  { id: 'R-2609-030', user: '이서연', dept: '입학홍보부 1학년부', equipmentId: 'EQ-2025-0003', equipmentName: '소니 FE 24-70mm GM II', qty: 1, start: '2026-10-02', end: '2026-10-05', status: '승인' },
  { id: 'R-2609-028', user: '박민수', dept: '교사', equipmentId: 'EQ-2025-0001', equipmentName: '소니 FX3 시네마 카메라', qty: 1, start: '2026-09-30', end: '2026-10-07', status: '승인' },
  { id: 'R-2609-022', user: '최유나', dept: '방송부 1학년부', equipmentId: 'EQ-2025-0002', equipmentName: '캐논 XF605 캠코더', qty: 1, start: '2026-09-20', end: '2026-09-27', status: '연체' },
  { id: 'R-2609-016', user: '한소희', dept: '입학홍보부 2학년부', equipmentId: 'EQ-2025-0008', equipmentName: '글라이드기어 프롬프터', qty: 2, start: '2026-09-23', end: '2026-10-05', status: '대여중' },
  { id: 'R-2609-012', user: '오태양', dept: '방송부 1학년부', equipmentId: 'EQ-2025-0002', equipmentName: '캐논 XF605 캠코더', qty: 1, start: '2026-09-16', end: '2026-10-01', status: '대여중' },
  { id: 'R-2609-020', user: '윤가은', dept: '방송부 2학년부', equipmentId: 'EQ-2025-0007', equipmentName: '로데 와이어리스 GO II', qty: 3, start: '2026-09-25', end: '2026-10-09', status: '대여중' },
]
