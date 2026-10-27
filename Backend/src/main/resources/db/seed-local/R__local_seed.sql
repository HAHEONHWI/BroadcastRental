-- 로컬 개발용 데모 데이터 (local 프로필에서만 실행, 운영 DB에는 들어가지 않는다)
-- 장비 관리 화면이 3단계라 그전까지 장비·공지·예약을 여기서 넣는다.
-- 장비가 하나도 없을 때만 넣으므로, 이 파일을 고친 뒤 반영하려면 로컬 DB를 지우고 다시 띄운다 (docker compose down -v).
DO $$
BEGIN
IF EXISTS (SELECT 1 FROM equipment) THEN
    RETURN;
END IF;

-- 데모 유저: 2419 / test1234
INSERT INTO users (login_id, password_hash, name, email, department_id, position, role, status)
SELECT '2419', '$2y$10$5l7Alb8W33dY9KhRMmeMr.QiOy9XpqvrTWSKwGm7/0MLSEFiEhx.S', '김지훈', '2419@dgsw.hs.kr', c.id, '장비 담당', 'USER', 'ACTIVE'
FROM department c JOIN department p ON p.id = c.parent_id
WHERE p.name = '방송부' AND c.name = '2학년부'
ON CONFLICT (login_id) DO NOTHING;

INSERT INTO equipment (asset_no, category_id, location_id, name, model, maker, acquired_on, status)
SELECT v.asset_no, c.id, l.id, v.name, v.model, v.maker, v.acquired_on::date, v.status
FROM (VALUES
    ('EQ-2025-0001', '카메라', '방송실 장비보관함 A', '소니 FX3 시네마 카메라', 'ILME-FX3 · 풀프레임 4K', 'Sony', '2025-03-12', 'AVAILABLE'),
    ('EQ-2025-0002', '카메라', '방송실 장비보관함 A', '캐논 XF605 캠코더', '4K UHD · 15배 줌', 'Canon', '2025-03-12', 'AVAILABLE'),
    ('EQ-2025-0003', '렌즈', '방송실 장비보관함 A', '소니 FE 24-70mm GM II', 'SEL2470GM2 · F2.8', 'Sony', '2025-04-02', 'AVAILABLE'),
    ('EQ-2025-0004', '렌즈', '방송실 장비보관함 A', '시그마 18-35mm F1.8 Art', 'E마운트', 'Sigma', '2025-09-10', 'AVAILABLE'),
    ('EQ-2025-0005', '삼각대', '방송실 장비보관함 B', '맨프로토 비디오 삼각대', 'MVK502AM · 플루이드 헤드', 'Manfrotto', '2025-09-10', 'AVAILABLE'),
    ('EQ-2025-0006', '마이크', '부조정실', '슈어 무선마이크 세트', 'BLX288 / PG58', 'Shure', '2024-11-20', 'AVAILABLE'),
    ('EQ-2025-0007', '마이크', '방송실 장비보관함 B', '로데 와이어리스 GO II', '2채널 무선 핀마이크', 'RØDE', '2025-02-18', 'AVAILABLE'),
    ('EQ-2025-0008', '프롬프터', '스튜디오 1', '글라이드기어 프롬프터', 'TMP100 · 태블릿 거치형', 'Glide Gear', '2025-01-08', 'AVAILABLE'),
    ('EQ-2025-0009', '액션캠', '방송실 장비보관함 B', '고프로 HERO12 Black', '5.3K · 미디어 모듈 포함', 'GoPro', '2024-06-30', 'UNAVAILABLE'),
    ('EQ-2025-0010', '액션캠', '방송실 장비보관함 B', 'DJI 오즈모 액션 4', '4K 120fps · 방수', 'DJI', '2024-08-14', 'AVAILABLE'),
    ('EQ-2025-0011', '조명', '스튜디오 1', '어퓨처 amaran 200x 조명', 'LED 바이컬러 · 소프트박스', 'Aputure', '2025-09-10', 'AVAILABLE'),
    ('EQ-2025-0012', '마이크', '방송실 장비보관함 B', '젠하이저 MKE 600 샷건 마이크', '붐폴 · 윈드쉴드 포함', 'Sennheiser', '2025-09-10', 'AVAILABLE'),
    ('EQ-2025-0013', '음향', '강당 음향실', '야마하 MG10XU 믹서', '10채널 아날로그 믹서', 'Yamaha', '2019-05-06', 'DISPOSED'),
    ('EQ-2025-0014', '음향', '부조정실', '맥북 에어 13 (편집용)', 'M3 · 16GB · 512GB', 'Apple', '2025-03-02', 'AVAILABLE')
) AS v (asset_no, category, location, name, model, maker, acquired_on, status)
JOIN category c ON c.name = v.category
JOIN location l ON l.name = v.location
ORDER BY v.asset_no;

-- 실물 유닛: 자산번호마다 수량만큼. 무선마이크 세트는 전부 수리중
INSERT INTO equipment_unit (equipment_id, serial_no, qr_code, condition)
SELECT e.id, e.asset_no || '-' || n, 'QR-' || e.asset_no || '-' || n, CASE WHEN e.asset_no = 'EQ-2025-0006' THEN 'REPAIR' ELSE 'NORMAL' END
FROM (VALUES
    ('EQ-2025-0001', 3), ('EQ-2025-0002', 2), ('EQ-2025-0003', 4), ('EQ-2025-0004', 3), ('EQ-2025-0005', 6),
    ('EQ-2025-0006', 5), ('EQ-2025-0007', 8), ('EQ-2025-0008', 2), ('EQ-2025-0009', 4), ('EQ-2025-0010', 4),
    ('EQ-2025-0011', 2), ('EQ-2025-0012', 6), ('EQ-2025-0013', 2), ('EQ-2025-0014', 2)
) AS v (asset_no, qty)
JOIN equipment e ON e.asset_no = v.asset_no
CROSS JOIN generate_series(1, v.qty) AS n
ORDER BY e.id, n;

-- 예약: 실행 시각 기준 상대 날짜. units 는 각 장비의 앞에서부터 몇 대를 쓰는지
INSERT INTO reservation (rental_no, user_id, type, start_at, end_at, purpose, status)
SELECT v.rental_no, u.id, 'NORMAL', now() + v.start_days * interval '1 day', now() + v.end_days * interval '1 day', v.purpose, v.status
FROM (VALUES
    ('R-LOCAL-001', -2, 2, '학교 홍보 영상 촬영', 'CHECKED_OUT'),
    ('R-LOCAL-002', -1, 4, '방송부 정기 방송 프롬프터', 'CHECKED_OUT'),
    ('R-LOCAL-003', -1, 5, '인터뷰 촬영', 'CHECKED_OUT'),
    ('R-LOCAL-004', -10, -3, '동아리 발표회 녹음', 'OVERDUE'),
    ('R-LOCAL-005', 3, 6, '입학설명회 촬영', 'APPROVED'),
    ('R-LOCAL-006', -1, 3, '단편 영화 촬영', 'CHECKED_OUT')
) AS v (rental_no, start_days, end_days, purpose, status)
CROSS JOIN users u
WHERE u.login_id = '2419';

INSERT INTO reservation_item (reservation_id, unit_id, start_at, end_at, active)
SELECT r.id, eu.id, r.start_at, r.end_at, TRUE
FROM (VALUES
    ('R-LOCAL-001', 'EQ-2025-0002', 2),
    ('R-LOCAL-002', 'EQ-2025-0008', 2),
    ('R-LOCAL-003', 'EQ-2025-0007', 3),
    ('R-LOCAL-004', 'EQ-2025-0012', 2),
    ('R-LOCAL-005', 'EQ-2025-0001', 1),
    ('R-LOCAL-006', 'EQ-2025-0004', 2)
) AS v (rental_no, asset_no, units)
JOIN reservation r ON r.rental_no = v.rental_no
JOIN equipment e ON e.asset_no = v.asset_no
JOIN LATERAL (SELECT id FROM equipment_unit WHERE equipment_id = e.id ORDER BY id LIMIT v.units) eu ON TRUE;

INSERT INTO notice (tag, title, body, created_at, updated_at)
SELECT v.tag, v.title, v.body, now() - v.days_ago * interval '1 day', now() - v.days_ago * interval '1 day'
FROM (VALUES
    ('점검', '10월 정기 장비 점검 안내 (10.13 – 10.15)', '점검 기간 중 카메라·렌즈의 신규 대여가 중단됩니다. 대여 중인 장비는 10.12까지 반납해 주세요.', 1),
    ('안내', '로데 와이어리스 GO II 4세트 추가 입고', '방송실 장비보관함 B에 무선 핀마이크 4세트가 추가되었습니다. 10월 1일부터 대여신청이 가능합니다.', 3),
    ('공지', '추석 연휴 기간 대여·반납 창구 운영 시간 변경', '연휴 전후 3일간 창구는 10:00–16:00에 운영합니다. 반납 예정일이 연휴에 걸린 경우 다음 영업일까지 연체로 처리하지 않습니다.', 7),
    ('안내', '신규 장비 입고: 소니 FX3 외 3종', '소니 FX3, 시그마 18-35mm 렌즈, 어퓨처 조명, 젠하이저 샷건 마이크가 추가되었습니다.', 14),
    ('점검', '무선마이크 세트 수신기 수리 진행 중', '슈어 무선마이크 세트는 수리 완료 전까지 대여신청이 제한됩니다.', 16),
    ('공지', '방송실 장비 대여 시간 안내 (평일 08:30 – 17:30)', '대여와 반납은 평일 방송실 운영 시간에만 가능합니다. 주말 촬영용 장비는 금요일 17:00까지 수령해 주세요.', 24),
    ('공지', '연체 3회 이상 사용자 대여 제한 정책 시행', '최근 6개월 내 연체 3회 이상인 사용자는 30일간 신규 대여신청이 제한됩니다.', 28)
) AS v (tag, title, body, days_ago);
END
$$;
