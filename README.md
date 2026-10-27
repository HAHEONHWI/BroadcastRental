# DGSW 방송실 장비대여

| 폴더 | 내용 |
| --- | --- |
| `broadDGSW-Web/` | 프론트엔드 (Vite + React + TypeScript + Tailwind) |
| `Backend/` | 백엔드 (Java 21 + Spring Boot 4 + PostgreSQL) |
| `docker-compose.yml` | 개발용 DB, 배포용 전체 구성 |

## 로컬 실행

필요한 것: Java 21, Node 24, Docker

```bash
docker compose up -d db                 # PostgreSQL만 실행
cd Backend && ./gradlew bootRun         # http://localhost:8080 (Swagger: /api/swagger-ui)
cd broadDGSW-Web && npm install && npm run dev   # http://localhost:5173
```

- 백엔드는 `local` 프로필로 뜨고, 처음 실행하면 관리자 계정 `admin` / `admin1234`를 만듭니다.
- `local` 프로필은 데모 데이터(장비 14종, 공지, 예약, 유저 `2419` / `test1234`)도 넣습니다(`Backend/src/main/resources/db/seed-local`). 장비가 비어 있을 때만 들어가므로, 다시 넣으려면 `docker compose down -v`로 DB를 지우고 띄웁니다.
- 프론트는 `/api` 요청을 `localhost:8080`으로 넘깁니다. 백엔드 API를 바꾸면 서버를 띄운 채로 `npm run gen:api`를 실행해 `src/api/schema.d.ts`(TS 타입)를 다시 만듭니다.
- 장비 사진은 `Backend/uploads/`에 저장됩니다 (git에는 올라가지 않음).

## 설정 (환경 변수)

| 이름 | 설명 |
| --- | --- |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | PostgreSQL 접속 정보 |
| `ADMIN_LOGIN_ID`, `ADMIN_PASSWORD` | 관리자 계정이 하나도 없을 때 처음 만드는 관리자 |
| `DISCORD_WEBHOOK_URL` | 연체·승인 요청·수리 완료 알림을 보낼 Discord 웹훅. 비우면 알림은 서버 로그로만 남습니다 |
| `UPLOAD_DIR` | 장비 사진 저장 폴더 (기본 `uploads`, Docker에서는 `/app/uploads` 볼륨) |

알림 종류별 on/off는 관리자 화면 → 시스템 관리 → 알림 설정에서 바꿉니다. 연체 전환은 매시 정각, 반납 전날 알림은 매일 09:00(한국 시간)에 실행됩니다.

## 테스트

```bash
cd Backend && ./gradlew test            # Docker가 켜져 있어야 함 (Testcontainers)
cd broadDGSW-Web && npm run lint && npm run build
```

화면 흐름 E2E(가입 → 승인 → 대여 신청 → 승인 → 출고 → 반납)는 DB와 백엔드를 띄운 상태에서 실행합니다. 로컬 DB에 테스트 계정과 대여 기록이 남습니다.

```bash
cd broadDGSW-Web && npx playwright install chromium   # 처음 한 번
npm run test:e2e
```

## 배포

```bash
cp .env.example .env                    # 비밀번호를 바꾸세요
docker compose --profile prod up -d --build
```

nginx(`web`)가 80번 포트에서 프론트를 서빙하고 `/api`를 백엔드로 넘깁니다.
