-- 관리자가 비밀번호를 초기화해 임시 비밀번호로 쓰는 중인지. 본인이 바꾸면 false 로 돌아간다
ALTER TABLE users ADD COLUMN password_temporary BOOLEAN NOT NULL DEFAULT FALSE;
