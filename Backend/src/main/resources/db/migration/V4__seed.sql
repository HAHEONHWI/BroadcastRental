-- 기본 분류, 보관장소, 부서, 알림 설정
INSERT INTO category (name, icon) VALUES
    ('카메라', 'camera'), ('렌즈', 'aperture'), ('삼각대', 'tripod'), ('프롬프터', 'monitor'),
    ('액션캠', 'video'), ('마이크', 'microphone'), ('조명', 'lightbulb'), ('음향', 'speaker');

INSERT INTO location (name, building, manager_name) VALUES
    ('방송실 장비보관함 A', '본관 2층 방송실', NULL),
    ('방송실 장비보관함 B', '본관 2층 방송실', NULL),
    ('스튜디오 1', '본관 2층', NULL),
    ('부조정실', '본관 2층', NULL),
    ('강당 음향실', '강당', NULL);

-- 입학정보부 아래 부서. 하위 부서가 있는 부서는 가입 때 학년부와 세부 직위를 받는다
INSERT INTO department (name, sort_order) VALUES ('교사', 1), ('방송부', 2), ('입학홍보부', 3);
INSERT INTO department (parent_id, name, sort_order)
SELECT d.id, c.name, c.sort_order
FROM department d
CROSS JOIN (VALUES ('1학년부', 1), ('2학년부', 2)) AS c (name, sort_order)
WHERE d.name IN ('방송부', '입학홍보부') AND d.parent_id IS NULL;

INSERT INTO app_setting (key, value) VALUES
    ('notify.return-due', 'true'),
    ('notify.overdue', 'true'),
    ('notify.approval-request', 'true'),
    ('notify.out-of-stock', 'false'),
    ('notify.repair-done', 'true'),
    ('channel.email', 'true'),
    ('channel.discord', 'true');
