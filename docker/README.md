# 온프레미스 실행 (Docker Compose)

```text
앱 → Caddy(HTTPS) ┬ after-glow.duckdns.org    → backend:8080 ┐
                  └ after-glow-ml.duckdns.org → ml:8000      ┴→ db(PostgreSQL 17)
```

ML 서버 소스는 빌드할 때 GitHub의 `one-two-poof/afterglow-ml`(기본 `main`)에서 받는다.

## 1. 새 PC 준비

- RAM 16GB 권장, Docker Desktop 설치 후 "로그인할 때 시작" 켜기
- Windows 전원 설정에서 절전 끄기 (절전에 들어가면 서비스도 멈춘다)
- 이 저장소를 clone

## 2. Git에 없는 파일 복사

기존 PC에서 USB 등으로 옮긴다. 메신저나 이메일로 `.env`를 보내지 않는다.

| 파일 | 용도 |
|---|---|
| `.env` | 비밀값 (없으면 `.env.example`을 복사해 작성) |
| `data/out/edges.geojson` | 그늘길 (없으면 백엔드가 뜨지 않음) |
| `data/out/nodes.bin` | 〃 |
| `data/out/shade_meta.json` | 〃 |
| `data/out/shade_table_20260320.bin`, `_20260621`, `_20260922`, `_20261221` | 〃 |
| `data/*.csv` (4개) | 장소 데이터 최초 적재 |

`data/raw`, `data/out/buildings.geojson`, `cache`, `batch`는 필요 없다.

## 3. 내부 실행과 확인

```powershell
docker compose up -d --build
docker compose ps
```

`backend`와 `db`가 `healthy`면 정상이다(첫 빌드 약 5분, 기동 약 2분).
빌드가 다운로드 오류로 실패하면 같은 명령을 다시 실행한다.

서버 PC에서만 열리는 주소:

- 관리자: http://localhost:8080/admin/login.html
- 백엔드 Swagger: http://localhost:8080/swagger-ui.html
- ML 문서: http://localhost:8000/docs

## 4. 장소 데이터 채우기 (빈 DB일 때 한 번)

ML 추천은 DB에 장소가 있어야 동작한다. Swagger에서 `POST /api/admin/login`으로 받은 토큰을
Authorize에 넣고 아래를 순서대로 실행한다.

1. `POST /api/admin/import/small-business-places` (기본값 그대로, 약 6분)
2. `POST /api/admin/import/attractions` — `csvPath=data/small_business_attractions.csv`
3. `POST /api/admin/import/attractions` — `csvPath=data/cultural_space_attractions.csv`
4. `POST /api/admin/import/cultural-space-details` —
   `attractionsCsvPath=data/cultural_space_attractions.csv`,
   `detailsCsvPath=data/cultural_space_details.csv`

관광공사 데이터는 매일 새벽 4시부터 자동으로 들어온다.

## 5. 외부 공개

1. 공유기 관리 페이지의 WAN IP가 https://www.duckdns.org 에 표시되는 현재 IP와 같은지 확인한다.
   다르면 통신사가 공인 IP를 주지 않는 것이라 포트 개방으로는 공개할 수 없다.
2. 공유기에서 새 PC의 내부 IP를 고정(DHCP 예약)한다.
3. 포트포워딩: 외부 TCP 80 → 새 PC 80, 외부 TCP 443 → 새 PC 443. **8080, 8000, 5432는 열지 않는다.**
4. Windows 방화벽에서 TCP 80, 443 인바운드를 허용한다.
5. `.env`의 `DUCKDNS_TOKEN`을 채우고 실행한다. 이때부터 DuckDNS 주소가 이 PC를 가리킨다.

```powershell
docker compose --profile public up -d --build
docker compose logs caddy duckdns
```

휴대폰 LTE/5G(집 와이파이 아님)로 두 주소의 `/api/health`를 열어 확인한다.

## 운영

| 작업 | 명령 |
|---|---|
| 로그 | `docker compose logs -f backend` |
| 백엔드 업데이트 | `git pull` 후 `docker compose --profile public up -d --build` |
| ML 업데이트 | `docker compose build ml` 후 `docker compose --profile public up -d` |
| 중지 | `docker compose --profile public down` |
| DB 백업 | `docker compose exec db pg_dump -U afterglow -Fc -f /tmp/a.dump afterglow` 후 `docker compose cp db:/tmp/a.dump .` |

`docker compose down -v`는 **DB와 인증서를 삭제**하므로 쓰지 않는다.
