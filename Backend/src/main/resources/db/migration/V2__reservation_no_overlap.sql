-- 같은 실물 유닛이 겹치는 기간에 두 번 잡히지 않도록 DB가 막는다.
-- active는 신청이 APPROVED, CHECKED_OUT, RETURN_REQUESTED, OVERDUE일 때만 true (서비스가 상태와 함께 바꾼다)
CREATE EXTENSION IF NOT EXISTS btree_gist;

ALTER TABLE reservation_item
    ADD CONSTRAINT no_overlap
    EXCLUDE USING gist (unit_id WITH =, tstzrange(start_at, end_at) WITH &&)
    WHERE (active);
