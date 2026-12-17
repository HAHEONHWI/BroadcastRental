-- 전자결재 결재선
-- 부서 기본 결재선: 그 부서에 직접 소속된 사용자가 일반대여를 신청하면 이 순서대로 결재를 받는다
CREATE TABLE department_approver (
    department_id  BIGINT NOT NULL REFERENCES department (id) ON DELETE CASCADE,
    step           INT    NOT NULL CHECK (step >= 1),
    user_id        BIGINT NOT NULL REFERENCES users (id),
    PRIMARY KEY (department_id, step),
    UNIQUE (department_id, user_id)
);

-- 신청서마다 정해진 결재선. 앞 단계가 모두 APPROVED 인 가장 앞의 PENDING 단계가 지금 결재할 차례다.
-- 결재선이 끝나면 방송실 관리자가 최종 승인한다. 관리자가 먼저 처리하면 남은 단계는 SKIPPED(전결)
CREATE TABLE approval_step (
    id              BIGSERIAL PRIMARY KEY,
    reservation_id  BIGINT       NOT NULL REFERENCES reservation (id) ON DELETE CASCADE,
    step            INT          NOT NULL CHECK (step >= 1),
    approver_id     BIGINT       NOT NULL REFERENCES users (id),
    status          VARCHAR(10)  NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'SKIPPED')),
    comment         VARCHAR(200),
    decided_at      TIMESTAMPTZ,
    UNIQUE (reservation_id, step),
    UNIQUE (reservation_id, approver_id)
);
CREATE INDEX idx_approval_step_approver ON approval_step (approver_id, status);
