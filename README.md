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
| `DISCORD_WEBHOOK_URL` | 알림을 올릴 Discord 웹훅 (방송실 채널) |
| `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`, `MAIL_FROM` | 메일 알림. 신청자 대상(반납 예정, 연체, 반납 독촉)은 그 사람 메일로, 관리자 대상(가입·대여 승인 요청, 재고 소진, 수리 완료)은 활성 관리자 메일로 보냅니다. 메일 주소가 없는 계정은 받지 않습니다 |
| `DOMAIN` | HTTPS(`https` 프로필)로 서빙할 도메인 |
| `STORAGE_TYPE` | 장비 사진 저장소. `local`(기본, 서버 디스크) 또는 `s3`(S3 호환 저장소) |
| `UPLOAD_DIR` | `local`일 때 저장 폴더 (기본 `uploads`, Docker에서는 `/app/uploads` 볼륨) |
| `S3_ENDPOINT`, `S3_REGION`, `S3_BUCKET`, `S3_ACCESS_KEY`, `S3_SECRET_KEY` | `s3`일 때 접속 정보. AWS S3는 `S3_ENDPOINT`를 비우고(키를 비우면 IAM 역할 사용), 자체 호스팅은 함께 띄우는 SeaweedFS(`http://s3:8333`)나 MinIO 주소를 넣습니다. 버킷이 없으면 처음 시작할 때 만듭니다 |

알림 채널이 하나도 설정되지 않으면 알림은 서버 로그로만 남습니다. 알림 종류별 on/off는 관리자 화면 → 시스템 관리 → 알림 설정에서 바꿉니다. 연체 전환은 매시 정각, 반납 전날 알림은 매일 09:00(한국 시간)에 실행됩니다.

## 테스트

```bash
cd Backend && ./gradlew test            # Docker가 켜져 있어야 함 (Testcontainers)
cd broadDGSW-Web && npm run lint && npm run build
```

화면 흐름 E2E(가입 → 승인 → 대여 신청 → 승인 → 출고 → 반납 → 비밀번호 초기화)는 DB와 백엔드를 띄운 상태에서 실행합니다. 로컬 DB에 테스트 계정과 대여 기록이 남습니다.

```bash
cd broadDGSW-Web && npx playwright install chromium   # 처음 한 번
npm run test:e2e                # 5173 포트를 다른 프로젝트가 쓰고 있으면 E2E_PORT=5174 npm run test:e2e
```

## 배포

Docker가 되는 리눅스 서버 하나면 됩니다 (학교 서버, 클라우드 VM 모두 같은 방법). 권장 사양은 2코어, 4GB 메모리, 디스크 20GB 이상입니다.

1. 학교 도메인(예: `rental.dgsw.hs.kr`)을 서버 공인 IP로 연결하고, 방화벽에서 80·443 포트를 엽니다.
2. 저장소를 받고 설정 파일을 만듭니다.

   ```bash
   cp .env.example .env
   ```

   `.env`에서 꼭 바꿀 것: `DB_PASSWORD`, `ADMIN_LOGIN_ID`, `ADMIN_PASSWORD`, `DOMAIN`(학교 도메인), `WEB_PORT=127.0.0.1:8081`. 알림을 쓰려면 `SMTP_*`, `DISCORD_WEBHOOK_URL`도 넣습니다.

3. 실행합니다. Caddy가 Let's Encrypt 인증서를 자동으로 받고 갱신합니다.

   ```bash
   docker compose --profile prod --profile https up -d --build
   ```

   운영에서는 로그인 쿠키가 `Secure`라서 HTTPS로만 로그인됩니다. 이미 앞단에 HTTPS 프록시가 있는 서버라면 `https` 프로필 없이 `web`(기본 80번)만 그 프록시 뒤에 둡니다.

4. 확인: `https://<도메인>`에 접속해 관리자 계정으로 로그인합니다. 운영 DB에는 데모 데이터가 들어가지 않습니다.

| 작업 | 명령 |
| --- | --- |
| 업데이트 | `git pull && docker compose --profile prod --profile https up -d --build` (DB 변경은 Flyway가 시작할 때 적용) |
| 업데이트 (CI 이미지) | `docker compose --profile prod --profile https pull && docker compose --profile prod --profile https up -d` |
| DB 백업 | `docker compose exec -T db pg_dump -U rental rental > backup-$(date +%F).sql` |
| 복원 | `docker compose exec -T db psql -U rental rental < backup.sql` |
| 로그 | `docker compose logs -f backend` |

**CI 이미지로 배포하기:** master에 합쳐질 때마다 CI가 테스트를 통과한 이미지를 `ghcr.io/haheonhwi/broadcastrental-backend`, `-web`(태그 `latest`와 커밋 SHA)으로 올립니다. 서버 사양이 낮아 빌드가 오래 걸리면 `.env`에 `BACKEND_IMAGE`, `WEB_IMAGE`를 넣고 위 표의 "CI 이미지" 명령으로 받습니다. 저장소가 비공개라 서버에서 한 번 `docker login ghcr.io`(GitHub 사용자 이름 + `read:packages` 권한 토큰)가 필요합니다. 문제가 생기면 이미지 태그를 이전 커밋 SHA로 바꿔 되돌립니다.

**비밀번호 분실:** 관리자가 시스템 관리 → 사용자 관리에서 "초기화"를 누르면 임시 비밀번호가 한 번 표시됩니다. 사용자에게 전달하면, 사용자가 로그인했을 때 새 비밀번호로 바꾸라는 안내가 뜹니다. 관리자 본인 비밀번호는 마이페이지에서 바꿉니다.

사진 저장소를 서버 디스크 대신 S3 호환 저장소로 바꾸려면 `.env`에 `STORAGE_TYPE=s3`, `S3_ENDPOINT=http://s3:8333`과 키를 넣고 `--profile s3`를 더해 SeaweedFS를 함께 띄웁니다. AWS S3를 쓰면 `s3` 프로필 없이 접속 정보만 넣습니다. 사진 디스크 볼륨(`uploads`)이나 `s3-data`도 DB와 함께 백업합니다.
