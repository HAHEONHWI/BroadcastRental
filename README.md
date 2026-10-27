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
- 프론트는 `/api` 요청을 `localhost:8080`으로 넘깁니다. 아직 화면은 목 데이터(`src/api/client.ts`)로 동작합니다.

## 테스트

```bash
cd Backend && ./gradlew test            # Docker가 켜져 있어야 함 (Testcontainers)
cd broadDGSW-Web && npm run lint && npm run build
```

## 배포

```bash
cp .env.example .env                    # 비밀번호를 바꾸세요
docker compose --profile prod up -d --build
```

nginx(`web`)가 80번 포트에서 프론트를 서빙하고 `/api`를 백엔드로 넘깁니다.
