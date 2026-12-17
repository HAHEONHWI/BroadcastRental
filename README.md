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
| `LOGIN_ACCOUNT_LIMIT`, `LOGIN_SOURCE_LIMIT` | 1분 동안 로그인 시도 한도. 기본 계정별 10회, 연결 IP별 600회. 성공·실패 모두 포함하며 초과 시 `429`와 `Retry-After: 60` 반환 |
| `DISCORD_WEBHOOK_URL` | 알림을 올릴 Discord 웹훅 (방송실 채널) |
| `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`, `MAIL_FROM` | 메일 알림. 신청자 대상(반납 예정, 연체, 반납 독촉)은 그 사람 메일로, 관리자 대상(가입·대여 승인 요청, 재고 소진, 수리 완료)은 활성 관리자 메일로 보냅니다. 메일 주소가 없는 계정은 받지 않습니다 |
| `DOMAIN` | HTTPS(`https` 프로필)로 서빙할 도메인 |
| `STORAGE_TYPE` | 장비 사진 저장소. `local`(기본, 서버 디스크) 또는 `s3`(S3 호환 저장소) |
| `UPLOAD_DIR` | `local`일 때 저장 폴더 (기본 `uploads`, Docker에서는 `/app/uploads` 볼륨) |
| `S3_ENDPOINT`, `S3_REGION`, `S3_BUCKET`, `S3_ACCESS_KEY`, `S3_SECRET_KEY` | `s3`일 때 접속 정보. AWS S3는 `S3_ENDPOINT`를 비우고(키를 비우면 IAM 역할 사용), 자체 호스팅은 함께 띄우는 SeaweedFS(`http://s3:8333`)나 MinIO 주소를 넣습니다. 버킷이 없으면 처음 시작할 때 만듭니다 |

알림 채널이 하나도 설정되지 않으면 알림은 서버 로그로만 남습니다. 대여 승인 알림은 DB에 승인이 확정된 뒤 신청자에게 발송합니다. 이메일은 신청자의 메일 주소와 SMTP 설정이 있어야 수신할 수 있습니다. 알림 종류별 on/off는 관리자 화면 → 시스템 관리 → 알림 설정에서 바꿉니다. 연체 전환은 매시 정각, 반납 전날 알림은 매일 09:00(한국 시간)에 실행됩니다.

긴급대여는 기본적으로 모든 부서에서 불가합니다. 관리자 → 시스템 관리 → 부서 / 조직에서 부서별로 긴급대여를 허용하세요. 직접 소속된 부서의 설정만 적용하므로 하위 부서는 각각 설정해야 합니다. 소속 없는 계정은 관리자도 긴급대여를 신청할 수 없습니다. V9 migration은 기존·신규 부서를 모두 기본 불가로 설정하며, 일반대여에는 영향을 주지 않습니다.

일반대여 신청서는 전자결재로 처리합니다. 관리자 → 시스템 관리 → 부서 / 조직에서 부서마다 기본 결재선(최대 5명, 순서대로)을 정하면, 그 부서에 직접 소속된 사용자의 신청서에 자동으로 들어갑니다. 신청자는 부서 결재자를 뺄 수 없고 뒤에 결재자를 3명까지 덧붙일 수 있습니다(본인 제외). 결재자는 결재함에서 차례대로 승인·반려하고(반려는 사유 필수, 바로 반려 확정), 결재선이 끝나면 방송실 관리자가 최종 승인합니다. 결재선이 없으면 지금처럼 관리자가 바로 승인합니다. 관리자가 결재선 중간에 승인·반려·취소하면 남은 단계는 전결로 생략됩니다. 긴급대여는 결재선 없이 사후 승인을 유지합니다. V10 migration은 결재선 테이블만 추가하며 기존 신청서에는 결재선이 생기지 않습니다.

로그인 한도는 단일 backend 프로세스 기준입니다. 원시 `X-Forwarded-For`·`X-Real-IP`를 신뢰하지 않고 직접 연결 IP를 사용하므로, 기본 nginx 구성에서는 학교 전체가 연결 IP 한도를 공유합니다. 여러 backend 인스턴스로 확장할 때는 공유 저장소나 신뢰 가능한 앞단의 제한을 함께 구성해야 합니다.

V7 migration은 계정 인증 버전과 연체 알림 기록을 추가합니다. 업데이트 전 DB를 백업하세요. 이전 버전의 로그인 세션은 재로그인이 필요하며, 비밀번호·권한·활성 상태 변경 후에는 이전 세션이 거부됩니다. 연체 중 반납 신청해도 관리자가 실물 반납을 확인하기 전까지 재고와 연체 추적을 유지합니다.

## 테스트

```bash
cd Backend && ./gradlew test            # Docker가 켜져 있어야 함 (Testcontainers)
cd broadDGSW-Web && npm run lint && npm run test:unit && npm run build
```

화면 흐름 E2E(가입 → 승인 → 대여 신청 → 승인 → 출고 → 반납 → 비밀번호 초기화)는 데스크톱 Chromium과 모바일 Chromium(Pixel 7)에서 순차 실행합니다. 세션 만료 후 계정 전환·지연 응답의 개인정보 격리도 검증합니다. DB와 백엔드를 먼저 띄워야 하며, 사용한 DB에 테스트 계정과 대여 기록이 남습니다. 홈·신청 완료 화면은 `broadDGSW-Web/test-results/`에 저장됩니다.

```bash
cd broadDGSW-Web && npx playwright install chromium   # 처음 한 번
npm run test:e2e                # 5173 포트를 다른 프로젝트가 쓰고 있으면 E2E_PORT=5174 npm run test:e2e
```

DB 없이 계정 격리·기간별 재고·내역 더 보기·로딩/오류 화면을 검증하려면 `broadDGSW-Web`에서 `npm run test:e2e -- e2e/auth-isolation.spec.ts e2e/service-improvements.spec.ts`를 실행합니다. API mock을 사용하는 UI 회귀 검사이며 실제 DB·메일 연동 검사를 대신하지 않습니다.

기존 로컬 DB와 분리해서 E2E를 실행하려면 `Backend`에서 `SMTP_HOST= DISCORD_WEBHOOK_URL= ./gradlew bootTestRun`으로 백엔드를 띄웁니다. 외부 알림을 끄고, Testcontainers가 임시 PostgreSQL을 만들며 종료 시 해당 테스트 컨테이너를 정리합니다. 기본 로컬 백엔드와 같은 8080 포트를 쓰므로 둘 중 하나만 실행합니다.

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
