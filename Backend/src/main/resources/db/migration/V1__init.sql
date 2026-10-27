-- 기획서 "데이터 모델"의 15개 테이블
-- 시간은 모두 timestamptz(UTC 저장), 날짜만 필요한 값은 date

-- 사용자 --------------------------------------------------------------

CREATE TABLE department (
    id          BIGSERIAL PRIMARY KEY,
    parent_id   BIGINT REFERENCES department (id),
    name        VARCHAR(50)  NOT NULL,
    sort_order  INT          NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (parent_id, name)
);

CREATE TABLE users (
    id             BIGSERIAL PRIMARY KEY,
    login_id       VARCHAR(30)  NOT NULL UNIQUE,
    password_hash  VARCHAR(100) NOT NULL,
    name           VARCHAR(30)  NOT NULL,
    email          VARCHAR(100),
    department_id  BIGINT REFERENCES department (id),
    position       VARCHAR(50),
    role           VARCHAR(10)  NOT NULL CHECK (role IN ('USER', 'ADMIN')),
    status         VARCHAR(10)  NOT NULL CHECK (status IN ('PENDING', 'ACTIVE', 'REJECTED')),
    active         BOOLEAN      NOT NULL DEFAULT TRUE,
    last_login_at  TIMESTAMPTZ,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- 장비 ----------------------------------------------------------------

CREATE TABLE category (
    id          BIGSERIAL PRIMARY KEY,
    name        VARCHAR(30) NOT NULL UNIQUE,
    icon        VARCHAR(30) NOT NULL DEFAULT 'package',
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE location (
    id            BIGSERIAL PRIMARY KEY,
    name          VARCHAR(50) NOT NULL UNIQUE,
    building      VARCHAR(50),
    manager_name  VARCHAR(30),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE equipment (
    id           BIGSERIAL PRIMARY KEY,
    asset_no     VARCHAR(20)  NOT NULL UNIQUE, -- EQ-2025-0001
    category_id  BIGINT       NOT NULL REFERENCES category (id),
    location_id  BIGINT       NOT NULL REFERENCES location (id),
    name         VARCHAR(100) NOT NULL,
    model        VARCHAR(100),
    maker        VARCHAR(50),
    image_path   VARCHAR(255),
    acquired_on  DATE,
    status       VARCHAR(12)  NOT NULL DEFAULT 'AVAILABLE' CHECK (status IN ('AVAILABLE', 'UNAVAILABLE', 'DISPOSED')),
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE equipment_unit (
    id            BIGSERIAL PRIMARY KEY,
    equipment_id  BIGINT      NOT NULL REFERENCES equipment (id) ON DELETE CASCADE,
    serial_no     VARCHAR(50),
    qr_code       VARCHAR(64) NOT NULL UNIQUE,
    condition     VARCHAR(10) NOT NULL DEFAULT 'NORMAL' CHECK (condition IN ('NORMAL', 'REPAIR', 'LOST')),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_unit_equipment ON equipment_unit (equipment_id);

-- 대여 ----------------------------------------------------------------

CREATE TABLE reservation (
    id             BIGSERIAL PRIMARY KEY,
    rental_no      VARCHAR(20) NOT NULL UNIQUE, -- R-2609-027
    user_id        BIGINT      NOT NULL REFERENCES users (id),
    type           VARCHAR(10) NOT NULL CHECK (type IN ('NORMAL', 'URGENT')),
    start_at       TIMESTAMPTZ NOT NULL,
    end_at         TIMESTAMPTZ NOT NULL,
    purpose        VARCHAR(200) NOT NULL,
    urgent_reason  VARCHAR(200),
    note           VARCHAR(500),
    status         VARCHAR(20) NOT NULL CHECK (status IN ('REQUESTED', 'APPROVED', 'CHECKED_OUT', 'RETURN_REQUESTED', 'OVERDUE', 'RETURNED', 'REJECTED', 'CANCELED')),
    handled_by     BIGINT REFERENCES users (id),
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (start_at < end_at)
);
CREATE INDEX idx_reservation_user ON reservation (user_id);
CREATE INDEX idx_reservation_status ON reservation (status);

-- 실물 유닛 1대 = 1줄. 이중 예약 제약은 V2에서 이 테이블에 건다
CREATE TABLE reservation_item (
    id              BIGSERIAL PRIMARY KEY,
    reservation_id  BIGINT      NOT NULL REFERENCES reservation (id) ON DELETE CASCADE,
    unit_id         BIGINT      NOT NULL REFERENCES equipment_unit (id),
    start_at        TIMESTAMPTZ NOT NULL,
    end_at          TIMESTAMPTZ NOT NULL,
    active          BOOLEAN     NOT NULL DEFAULT FALSE
);
CREATE INDEX idx_item_reservation ON reservation_item (reservation_id);

CREATE TABLE favorite (
    user_id       BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    equipment_id  BIGINT      NOT NULL REFERENCES equipment (id) ON DELETE CASCADE,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, equipment_id)
);

-- 운영 ----------------------------------------------------------------

CREATE TABLE notice (
    id          BIGSERIAL PRIMARY KEY,
    tag         VARCHAR(10)  NOT NULL CHECK (tag IN ('공지', '안내', '점검')),
    title       VARCHAR(200) NOT NULL,
    body        TEXT         NOT NULL,
    author_id   BIGINT REFERENCES users (id),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE inspection (
    id            BIGSERIAL PRIMARY KEY,
    equipment_id  BIGINT      NOT NULL REFERENCES equipment (id) ON DELETE CASCADE,
    type          VARCHAR(10) NOT NULL CHECK (type IN ('REGULAR', 'ADHOC')),
    inspected_on  DATE        NOT NULL,
    result        VARCHAR(12) NOT NULL CHECK (result IN ('OK', 'ISSUE', 'NEEDS_REPAIR')),
    memo          VARCHAR(500),
    inspector_id  BIGINT REFERENCES users (id),
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE repair (
    id            BIGSERIAL PRIMARY KEY,
    equipment_id  BIGINT       NOT NULL REFERENCES equipment (id) ON DELETE CASCADE,
    unit_id       BIGINT REFERENCES equipment_unit (id),
    issue         VARCHAR(200) NOT NULL,
    vendor        VARCHAR(100),
    received_on   DATE         NOT NULL,
    due_on        DATE,
    stage         VARCHAR(12)  NOT NULL DEFAULT 'RECEIVED' CHECK (stage IN ('RECEIVED', 'IN_PROGRESS', 'DONE')),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE disposal (
    id            BIGSERIAL PRIMARY KEY,
    equipment_id  BIGINT       NOT NULL REFERENCES equipment (id),
    reason        VARCHAR(200) NOT NULL,
    requested_on  DATE         NOT NULL,
    state         VARCHAR(10)  NOT NULL DEFAULT 'REVIEW' CHECK (state IN ('REVIEW', 'DONE')),
    confirmed_by  BIGINT REFERENCES users (id),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE audit_log (
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT REFERENCES users (id),
    type        VARCHAR(20)  NOT NULL,
    message     VARCHAR(500) NOT NULL,
    ip          VARCHAR(45),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_audit_created ON audit_log (created_at DESC);

CREATE TABLE app_setting (
    key    VARCHAR(50) PRIMARY KEY,
    value  VARCHAR(200) NOT NULL
);
