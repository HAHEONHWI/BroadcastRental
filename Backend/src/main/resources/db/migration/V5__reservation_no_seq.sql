-- 대여 번호(R-2610-001)의 일련번호와 내 대여 내역 조회용 인덱스
CREATE SEQUENCE rental_no_seq;
CREATE INDEX reservation_user_idx ON reservation (user_id, created_at DESC);
CREATE INDEX reservation_item_unit_idx ON reservation_item (unit_id);
