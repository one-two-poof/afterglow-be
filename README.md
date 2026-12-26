# afterglow-be

일본인 의료관광객을 대상으로, 서울(현재 강남/서초 중심 → 서울 전체로 확장 중) 병원/숙소/관광명소를
추천하는 서비스의 백엔드입니다. 한국관광공사 TourAPI·의료관광 API로 데이터를 매일 새벽 자동
동기화해서 RDB에 저장하고, 프론트엔드에는 REST API로 제공합니다.

## 아키텍처

- **데이터 소스**: 한국관광공사 TourAPI 4.0(KorService2/EngService2/JpnService2), 의료관광 API
  (`MdclTursmService`, 공공데이터포털 동일 서비스키 공유)
- **저장**: H2(dev, 인메모리) / PostgreSQL(prod)
- **동기화**: `@Scheduled` cron 배치 5종 (아래 "배치 스케줄러" 참고)
- **인증**: Google OAuth2 / Sign in with Apple / 이메일+비밀번호(JWT 발급), 관리자 전용 로그인 별도
- **모니터링**: Sentry(에러) + `sync_run_log` 테이블(배치 실행 이력) + Discord webhook(배치 실패 알림).
  자세한 건 아래 "모니터링" 참고.

## 배치 스케줄러 (기본 cron 기준, 매일)

| 순서 | 작업 | 기본 시각 |
|------|------|-----------|
| 1 | 병원 동기화 (`hospital.sync`) | 04:00 |
| 2 | 숙소 동기화 (`accommodation.sync`) | 04:30 |
| 3 | 관광명소 동기화 (`attraction.sync`) | 04:45 |
| 4 | `place_details` 백필 (소개글/이미지/운영정보) | 05:00 |
| 5 | `place_translations` 백필 (일본어/영어) | 05:30 |

각 배치는 실행마다 `sync_run_log`에 시작/종료 시각·성공-실패·에러 메시지를 남기고, 실패 시
Sentry + Discord webhook으로도 알림이 갑니다.

## 모니터링

- **Sentry**: `SENTRY_DSN` 설정 시 활성화(비어있으면 자동 비활성화). API 요청 중 에러는 자동 캡처,
  배치 실패는 `ScheduledJobRunner`가 수동으로 캡처.
- **`sync_run_log` 테이블**: 배치 실행 이력. `GET /api/admin/sync-runs`(ADMIN JWT 필요, Swagger UI에서
  바로 테스트 가능)로 SSH 없이 조회.
- **Discord webhook**: `DISCORD_WEBHOOK_URL` 설정 시, 배치 실패마다 채널로 알림(비어있으면 no-op).

## 환경 변수

| 변수 | 설명 |
|------|------|
| `DATABASE_URL` / `DATABASE_USERNAME` / `DATABASE_PASSWORD` | prod 프로필 PostgreSQL 접속 정보 |
| `GOOGLE_CLIENT_ID` / `GOOGLE_CLIENT_SECRET` | 구글 로그인 |
| `JWT_SECRET` / `JWT_EXPIRATION_MS` | JWT 발급 |
| `ADMIN_EMAIL` / `ADMIN_PASSWORD` | 관리자 로그인(`/admin/login.html`) |
| `APPLE_BUNDLE_ID` | Sign in with Apple identityToken 검증용 |
| `MAIL_USERNAME` / `MAIL_PASSWORD` | 이메일 회원가입 인증 코드 발송용 Gmail SMTP (앱 비밀번호) |
| `DATA_GO_KR_SERVICE_KEY` | 공공데이터포털 서비스키 (TourAPI + 의료관광 API 공용) |
| `HOSPITAL_SYNC_CRON` / `ACCOMMODATION_SYNC_CRON` / `ATTRACTION_SYNC_CRON` | 동기화 cron 오버라이드 |
| `PLACE_TRANSLATION_BACKFILL_CRON` / `PLACE_DETAIL_BACKFILL_CRON` | 백필 cron 오버라이드 |
| `SENTRY_DSN` | Sentry 프로젝트 DSN (비어있으면 비활성화) |
| `DISCORD_WEBHOOK_URL` | 배치 실패 알림용 Discord webhook (비어있으면 비활성화) |
| `OAUTH_FRONTEND_REDIRECT_URL` | 구글 로그인 성공 후 리다이렉트할 프론트 콜백 주소 |

## API

전체 엔드포인트는 Swagger UI(`/swagger-ui.html`)에서 확인하는 게 정확합니다. 주요 그룹:

| 그룹 | 컨트롤러 | 설명 |
|------|----------|------|
| 장소 조회 | `PlaceController` | 병원/숙소/관광명소 목록·단건 조회 (`?lang=ja/en` 다국어 지원). 인증 불필요 |
| 추천 코스 | `RecommendationController`, `TripSelectedCourseController` | 추천 코스 생성/선택 |
| 인증 | `AuthController` | 구글/Apple/이메일 로그인·회원가입 |
| 관리자 | `AdminAuthController`, `AdminSyncRunController`, `ImportController` | 관리자 로그인, 배치 실행 이력 조회, CSV import 수동 트리거 |
| 의료관광 | `MedicalTourismController` | 의료관광 API 프록시 |
| 헬스체크 | `HealthController` | `GET /api/health` |

쓰기 API(`/api/places` POST/PUT/DELETE, `/api/admin/**`)는 `role=ADMIN` JWT가 필요합니다
(`/admin/login.html` → `POST /api/admin/login`).

## 실행 (로컬)

1. `src/main/resources/application-local.properties`에 시크릿 설정 (Git 제외됨) — Google OAuth
   client-secret, `DATA_GO_KR_SERVICE_KEY`, Gmail SMTP 계정 등
2. 아래 **한 가지**만 실행 (별도 `build` 불필요, 변경분만 자동 컴파일)

```powershell
# Windows — 가장 간단
.\run.ps1
```

또는 `.\gradlew.bat bootRun`

Cursor/VS Code: **Ctrl+Shift+B** (기본 빌드 태스크 = 서버 실행)

프로필: `local`(시크릿) + `dev`(H2 DB) 자동 적용

프로덕션: Docker Compose로 백엔드·ML 서버·PostgreSQL·Caddy를 함께 실행합니다.
[docker/README.md](docker/README.md)를 참고하세요. EC2 배포(`.github/workflows/deploy.yml`)는 수동 실행만
남아 있습니다.

## 프론트 연동

CORS 기본 허용: `http://localhost:3000`, `http://localhost:5173`, `https://after-glow.duckdns.org`
