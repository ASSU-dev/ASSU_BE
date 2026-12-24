# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Instructions

- 모든 답변은 **한국어**로 작성한다.
- 코드 블록 내 주석은 작성하지 않는다.
- import 시 와일드카드(`*`)를 사용하지 않는다.
- 코드 작성 전에 다음 순서를 따른다:
  1. 현재 구조 및 흐름 분석
  2. 불명확하거나 사용자 판단이 필요한 부분은 먼저 질문
  3. 방향 제안 및 트레이드오프 제시
  4. **"개발해줘", "작성해줘", "구현해줘"** 등 명시적 요청이 있을 때만 코드 작성
- 여러 기능 항목이 포함된 이슈를 구현할 때는 항목 하나씩 처리한다 (분석 → 질문 → 방향 → 승인 → 구현).
- 브랜치 작업 방식은 동시에 쓰는 Claude 세션 수에 따라 다르다. 방법은 아래 Git Convention > Worktree 참고.
  - **세션 여러 개 동시 사용**: 반드시 `git worktree`로 분리된 디렉토리에서 진행한다. 메인 작업 트리에서 `git checkout`/`git switch`로 브랜치를 전환하지 않는다 (다른 세션과 충돌 방지).
  - **세션 하나만 사용**: 메인 작업 트리에서 `git switch`로 브랜치를 전환해도 된다.
  - 사용자가 세션 하나라고 밝히지 않았으면 여러 개로 보고 worktree를 쓴다.

---

## Build & Run Commands

```bash
# 빌드 (config 디렉토리의 yml 파일을 resources로 복사 후 컴파일)
./gradlew build

# 테스트 전체 실행
./gradlew test

# 단일 테스트 클래스 실행
./gradlew test --tests "com.assu.server.backoffice.BackofficeAuditAspectTest"

# 단일 테스트 메서드 실행
./gradlew test --tests "com.assu.server.backoffice.BackofficeAuditAspectTest.testMethodName"

# 빌드 없이 로컬 실행
./gradlew bootRun --args='--spring.profiles.active=local'
```

설정 파일은 `config/local`, `config/dev`, `config/prod` 디렉토리에 위치하며, `processResources` 단계에서 `src/main/resources`로 자동 복사된다.

---

## 기술 스택

- **Spring Boot 3.5.16**, Java 17
- **DB**: MariaDB (운영), H2 (테스트), Hibernate Spatial (공간 데이터)
- **캐시/세션**: Redis
- **메시지 브로커**: RabbitMQ (FCM 알림 Outbox 패턴)
- **실시간 통신**: WebSocket + STOMP (채팅, 그룹 QR 인증)
- **파일 스토리지**: AWS S3
- **푸시 알림**: Firebase Admin SDK (FCM)
- **외부 API**: Kakao Local API (장소 검색), 알리고 SMS
- **문서화**: SpringDoc OpenAPI 3 (Swagger UI: `/swagger-ui.html`)

---

## 아키텍처 개요

### DDD 계층 구조

```text
Presentation  (Controller)   ← 클라이언트 요청 수신, DTO 반환
      ↓
Application   (Service)      ← 비즈니스 로직, 트랜잭션
      ↓
Domain        (Entity, Repository interface)
      ↑
Infrastructure (Repository impl, External API client)
```

**규칙**
- 상위 레이어 → 하위 레이어 접근 가능, 역방향 불가
- 각 도메인은 서로 철저히 분리
- 각 레이어는 하나의 관심사에만 집중

### 패키지 구조

```text
src/main/java/com/assu/server/
├── ServerApplication.java
├── domain/
│   ├── common/          # 공통 엔티티 (BaseEntity, AdminUser, 공통 enum)
│   ├── admin/           # 학생회 계정
│   ├── appreview/       # 앱 리뷰
│   ├── auth/            # 인증 (로그인, 회원가입, 탈퇴, JWT, Security)
│   ├── backoffice/      # 백오피스 운영자
│   ├── certification/   # QR 인증 (개인/그룹)
│   ├── chat/            # 채팅 (학생회 ↔ 제휴업체)
│   ├── deviceToken/     # FCM 디바이스 토큰
│   ├── inquiry/         # 학생 문의하기
│   ├── map/             # 지도/장소 검색 (Kakao Local API)
│   ├── member/          # 공통 회원 (프로필 이미지)
│   ├── notification/    # 알림 (FCM, RabbitMQ Outbox)
│   ├── partner/         # 제휴업체
│   ├── partnership/     # 제휴 계약 (Paper, PaperContent)
│   ├── qr/              # QR 코드 (임시 QR, 딥링크 리다이렉트)
│   ├── report/          # 신고
│   ├── review/          # 가게 리뷰
│   ├── store/           # 가게
│   ├── student/         # 학생 (USaint 토큰 인증)
│   └── suggestion/      # 학생→학생회 제안
├── global/
│   ├── apiPayload/      # BaseResponse, 공통 응답 코드
│   ├── config/          # Spring 설정 (Security, Redis, WebSocket 등)
│   ├── exception/       # 전역 예외 처리
│   ├── security/        # 인증 에러 핸들러
│   └── util/            # 유틸리티
└── infra/
    ├── aligo/           # 알리고 SMS
    ├── firebase/        # FCM, RabbitMQ
    └── s3/              # AWS S3
```

각 도메인 내부 구조:

```text
<domain>/
├── controller/
├── service/
├── repository/
├── dto/
├── entity/
│   └── enums/           # 도메인별 enum
└── exception/
    ├── handler/
    ├── validator/
    └── annotation/
```

### 도메인 설명

| 도메인 | 설명 |
|--------|------|
| common | BaseEntity, AdminUser, 공통 enum (UserRole, ActivationStatus 등) |
| admin | 학생회 계정. `SUSPEND` 상태로 가입 후 백오피스 승인 필요 |
| appreview | 학생의 앱 스토어 리뷰 작성 기록 |
| auth | JWT 발급, 로그인/로그아웃, 회원가입, 탈퇴, Security 필터 체인 |
| backoffice | 운영자 전용 관리 API. 별도 JWT(`aud=backoffice`) 사용 |
| certification | QR 스캔 인증. 개인 인증과 WebSocket 기반 그룹 인증 |
| chat | 학생회 ↔ 제휴업체 간 채팅. Redis Pub/Sub + WebSocket |
| deviceToken | FCM 푸시 알림용 디바이스 토큰 등록/삭제 |
| inquiry | 학생의 1:1 문의. 백오피스에서 답변 |
| map | Kakao Local API 기반 장소 검색 및 주변 가게 조회 |
| member | 공통 회원 프로필 이미지 관리 (S3) |
| notification | FCM 푸시 알림. Outbox 패턴으로 RabbitMQ 경유 발송 |
| partner | 제휴업체 계정. `SUSPEND` 상태로 가입 후 백오피스 승인 필요 |
| partnership | 제휴 계약 (Paper). 계약서 내용(PaperContent) |
| qr | 임시 QR 스탬프, QR 딥링크 리다이렉트 (Thymeleaf) |
| report | 리뷰/채팅 신고. 백오피스에서 처리 |
| review | 학생의 가게 리뷰 및 사진 |
| store | 가게 정보, 랭킹 |
| student | 학생 계정. 숭실대 유세인트 토큰으로 인증 |
| suggestion | 학생→학생회 제휴 건의 |

---

## 코드 컨벤션

### DTO

- **모든 DTO는 `record`로** 작성. 클래스명은 `~~DTO`로 통일.
- Request, Response 각각 별도 record. 중첩이 필요하면 내부 static record 사용.
- 모든 필드에 `@Schema(description = "...", example = "...")` 작성 필수.
- `@NotNull`, `@NotBlank`, `@Size`, `@Email` 등 제약 조건 명시.

```java
@Schema(description = "로그인 요청")
public record LoginRequestDTO(
    @Schema(description = "이메일", example = "user@soongsil.ac.kr")
    @NotBlank @Email
    String email,

    @Schema(description = "비밀번호 (평문)", example = "P@ssw0rd!")
    @NotBlank @Size(min = 8, max = 64)
    String password
) {}
```

### 변환 로직 (Converter → DTO static 메서드)

별도 Converter 클래스를 두지 않는다. DTO record 내 `static` 팩토리 메서드로 변환한다.

```java
public record StoreResponseDTO(
    @Schema(description = "가게 ID", example = "1") Long id,
    @Schema(description = "가게명", example = "숭실카페") String name
) {
    public static StoreResponseDTO from(Store store) {
        return new StoreResponseDTO(store.getId(), store.getName());
    }
}
```

### Service & Transaction

- 기본은 **서비스 구현 클래스 레벨**에 `@Transactional(readOnly = true)`, 쓰기 메서드에만 `@Transactional` 별도 선언.
- 트랜잭션 경계를 직접 제어하는 서비스(`TransactionTemplate`, `REQUIRES_NEW`, `SUPPORTS`, 외부 호출을 트랜잭션 밖으로 분리)는 클래스 레벨을 두지 않고 메서드 단위로 선언한다. 클래스 레벨 readOnly가 있으면 바깥 트랜잭션에 합류해 의도가 깨진다.
- DB를 쓰지 않는 서비스(Redis·외부 API만 사용)는 선언하지 않는다.
- `org.springframework.transaction.annotation.Transactional`만 사용 (`jakarta.transaction.Transactional` 금지).
- `@Transactional`은 service 계층에만, public 메서드에만 선언 (private 메서드는 프록시가 적용되지 않아 무시됨).

```java
@Service
@Transactional(readOnly = true)
public class StoreServiceImpl implements StoreService {

    public StoreResponseDTO findStore(Long id) { ... }  // readOnly 상속

    @Transactional
    public void createStore(StoreRequestDTO req) { ... } // readOnly 오버라이드
}
```

### Enum 위치

- 도메인별 enum → 해당 도메인의 `entity/enums/` 패키지.
- 여러 도메인이 공유하는 enum → `domain/common/entity/enums/` 또는 `domain/common/enums/`.

### 필드명

의도가 드러나게 작성한다.

| 나쁜 예 | 좋은 예 |
|---------|---------|
| `password` | `hashedPassword` |
| `status` | `activationStatus` |
| `flag` | `isChatBlocked` |

### Swagger (@Schema)

- 모든 컨트롤러 메서드에 `@Operation(summary = "...")` 작성.
- 모든 DTO 필드에 `@Schema(description = "...", example = "...")` 작성.
- OpenAPI 3 (`springdoc-openapi`) 기준 어노테이션 사용.

### 기타

- 미사용 import, 로그, 메서드, 파일은 모두 제거 (IntelliJ: `Alt + Ctrl + O`).
- 불필요한 주석 제거. WHY가 명확하지 않은 경우에만 한 줄 주석 허용.
- 쿼리 내에 `lower()` 등 서비스 로직 삽입 금지.
- N+1 문제 주의. 필요 시 `@EntityGraph`, `fetch join` 사용.
- Entity에 무분별한 public setter 사용 금지. 행위 메서드로 대체.

---

## 코드 리뷰 기준

PR 리뷰 시 아래 우선순위로 검토한다.

1. **버그 가능성** — 잘못된 분기, NPE, 경계값 오류
2. **데이터 정합성** — 트랜잭션 누락, 중복 저장, unique 제약 미적용
3. **보안** — 인증 로직 누락, 민감 정보 노출
4. **성능** — N+1 쿼리, 불필요한 반복 조회
5. **설계** — 레이어 책임 분리, 도메인 로직 위치
6. **가독성** — 변수명, 메서드 분리, 불필요한 복잡성

### 체크리스트

- Controller → Service → Repository 역할 분리 명확
- 비즈니스 로직이 Service에 위치
- Entity에 무분별한 public setter 없음 (행위 메서드로 대체)
- `@Transactional` 필요한 위치에 선언 (readOnly 포함)
- N+1 문제 없음 (`@EntityGraph`, fetch join 활용)
- unique 제약 조건이 DB 레벨에서 보장
- `ErrorStatus` enum 기반 `GeneralException` 예외 처리
- 모든 DTO 필드에 `@Schema(description, example)` 작성
- 미사용 import/로그 없음
- enum이 `entity/enums/` 패키지에 위치
- `@BackofficeAudited`는 CUD 핸들러에 기본값(`WRITE`)으로, 민감 데이터 조회 GET에는 `type = BackofficeAuditType.READ`로 적용

### 위험 신호 (반드시 지적)

- Entity setter 남용 → 행위 메서드(`member.activate()` 등)로 대체
- 트랜잭션 없이 엔티티 변경
- 인증 로직이 Controller에 위치
- unique 제약 없이 중복 생성 가능
- 비즈니스 로직이 여러 레이어에 분산

---

## 사용자 역할 (UserRole)

| 역할 | 설명 |
|------|------|
| STUDENT | 숭실대 유세인트 토큰으로 인증하는 학생 |
| ADMIN | 학생회. `SUSPEND` 상태로 가입 → 백오피스 승인 필요 |
| PARTNER | 제휴업체. `SUSPEND` 상태로 가입 → 백오피스 승인 필요 |
| BACKOFFICE | 운영자. `/auth/backoffice/login`으로만 로그인. `aud=backoffice` JWT 발급 |

---

## API 그룹 및 URL 패턴

| URL 접두사 | 대상 역할 | 설명 |
|---|---|---|
| `/auth/**` | 퍼블릭 | 인증/인가 (회원가입, 로그인, 토큰 갱신, 탈퇴) |
| `/auth/backoffice/**` | BACKOFFICE | 백오피스 전용 로그인/토큰 갱신 |
| `/backoffice/**` | BACKOFFICE | 운영자 전용 관리 API |
| `/admin/**` | ADMIN | 학생회 전용 API |
| `/partner/**` | PARTNER | 제휴업체 전용 API |
| `/students/**` | STUDENT | 학생 전용 API |
| `/partnership/**` | ADMIN/PARTNER/STUDENT | 제휴 제안서 관리 |
| `/store/**` | STUDENT/ADMIN/PARTNER | 가게 조회/랭킹 |
| `/map/**` | STUDENT/ADMIN/PARTNER | 지도 및 장소 검색 |
| `/chat/**` | ADMIN/PARTNER | 채팅 (REST) |
| `/ws/**` | 퍼블릭 | WebSocket 엔드포인트 |
| `/reviews/**` | 모든 역할 | 리뷰 CRUD |
| `/reports/**` | 모든 역할 | 신고 |
| `/notifications/**` | 모든 역할 | 알림 목록/설정 |
| `/inquiries/**` | STUDENT | 문의하기 |
| `/suggestion/**` | STUDENT/ADMIN | 제휴 건의 |
| `/members/**` | 모든 역할 | 프로필 이미지 관리 |
| `/device-tokens/**` | 모든 역할 | FCM 디바이스 토큰 |
| `/temporary-qr/**` | STUDENT | 임시 QR 스탬프 |
| `/certification/**` | STUDENT | QR 인증 (REST + WebSocket) |
| `/app-reviews/**` | STUDENT | 앱 리뷰 작성 |
| `/verify` | 퍼블릭 | QR 딥링크 리다이렉트 (Thymeleaf) |

퍼밋 없이 접근 가능한 엔드포인트는 `SecurityConfig`에 명시 (회원가입, 로그인, Swagger, actuator 등).

---

## 핵심 비즈니스 흐름

### 제휴(Partnership) 흐름

1. ADMIN이 초안 생성 (`POST /partnership/proposal/draft`)
2. 내용 작성 (`PATCH /partnership/proposal`)
3. PARTNER가 상태 변경 (승인/거절)
4. 수동 등록 (`POST /partnership/passivity`)으로 계약서 이미지와 함께 한 번에 생성도 가능
5. Paper가 `ACTIVE` 상태일 때 학생이 QR 스캔으로 혜택 사용 가능
6. `PaperScheduler`가 만료된 Paper를 자동으로 `INACTIVE`로 변경

### QR 인증 흐름

- 학생이 `/verify?storeId=`로 접근 → Thymeleaf 페이지에서 앱 딥링크로 리다이렉트
- 개인 인증: `POST /certification/personal`
- 그룹 인증: `POST /certification/session`으로 세션 생성 → WebSocket `/app/certify`로 그룹원 인증

### 알림(Notification) 흐름

1. 알림 생성 시 `NotificationOutbox` 테이블에 저장 (Outbox 패턴)
2. `OutboxAfterCommitPublisher`가 트랜잭션 커밋 후 RabbitMQ에 발행
3. `NotificationListener`(Consumer)가 FCM으로 실제 전송
4. 실패 시 최대 3회 자동 재시도, 이후 백오피스에서 수동 재전송 가능

---

## 인증 흐름

1. JWT는 `Authorization: Bearer <token>` 헤더로 전달
2. `JwtAuthFilter` → `RoutingAuthenticationProvider` → 역할별 `UserDetailsService` 체인
3. BACKOFFICE는 별도 audience(`aud=backoffice`) 클레임으로 일반 토큰과 분리
4. Refresh Token은 Redis에 저장, 토큰 회전(rotate) 방식 사용
5. 로그아웃 시 Access Token을 Redis 블랙리스트에 등록

---

## 공통 응답 형식

모든 API는 `BaseResponse<T>` 래퍼로 응답한다:

```json
{
  "isSuccess": true,
  "code": "COMMON200",
  "message": "요청에 성공하였습니다.",
  "result": { ... }
}
```

- 에러 코드는 `ErrorStatus` enum에 HTTP 상태 + 커스텀 코드 + 메시지로 정의
- `GeneralException(ErrorStatus)` throw → `GlobalExceptionAdvice`에서 일괄 처리

---

## 특수 어노테이션

### @BackofficeAudited

백오피스 **CUD(Create/Update/Delete)** 핸들러에 적용. 신고·제휴 목록처럼 민감 데이터를 조회하는 GET은 `type = BackofficeAuditType.READ`로 조회 기록을 남긴다 (action은 `~_READ`). ArchUnit이 GET ↔ `READ` 일치를 검사한다.

```java
@BackofficeAudited(action = "MEMBER_APPROVE", targetId = "#memberId")
public void approveMember(Long memberId) { ... }

@BackofficeAudited(action = "REPORT_DETAIL_READ", targetId = "#reportId", type = BackofficeAuditType.READ)
public ReportDetailDTO getReportDetail(Long reportId) { ... }
```

`targetId`는 SpEL 표현식으로 메서드 파라미터 참조 가능.

### @CheckPage

페이지 번호 유효성 검증 어노테이션 (`global/exception/annotation/`).

---

## Map API 역할별 응답 분기

`GET /map/nearby`, `GET /map/search`는 로그인 역할에 따라 다른 타입을 반환한다:

| 역할 | 반환 타입 |
|------|-----------|
| STUDENT | `StoreMapResponseDTO` |
| ADMIN | `PartnerMapResponseDTO` |
| PARTNER | `AdminMapResponseDTO` |

---

## Git Convention

### Branch

```text
<type>/#<issue-number>-<brief-english-description>
```

```text
feat/#123-add-review-api
fix/#346-fix-null-pointer-login
refactor/#354-cleanup-partnership-period
hotfix/#390-fix-prod-token-expiry
```

허용 타입: `feat`, `fix`, `refactor`, `style`, `docs`, `test`, `chore`, `hotfix`

슬래시 커맨드: `/branch`

### Worktree

Claude 세션을 여러 개 동시에 쓸 때는 브랜치를 메인 작업 트리에서 전환하지 않고 `.claude/worktrees/` 아래 워크트리로 만든다. 사용자가 세션 하나라고 밝히지 않았으면 이 방식을 쓴다. 디렉토리명은 브랜치명의 `/#`를 `-`로 바꾼 값.

```bash
git fetch origin develop
git worktree add -b feat/#123-add-review-api .claude/worktrees/feat-123-add-review-api origin/develop
cd .claude/worktrees/feat-123-add-review-api
git submodule update --init config
```

- `config` 서브모듈은 빌드에 필요하므로 워크트리 생성 직후 초기화한다.
- 이후 빌드/테스트/커밋/푸시는 모두 워크트리 디렉토리에서 실행한다.
- PR 머지 후 `git worktree remove .claude/worktrees/<dir>`로 정리한다.
- **hotfix는 `origin/main` 기준**으로 만들고 main 대상 PR을 연다. main 머지 후 main → develop 역머지 PR을 연다.

```bash
git fetch origin main
git worktree add -b hotfix/#390-fix-prod-token-expiry .claude/worktrees/hotfix-390-fix-prod-token-expiry origin/main
```

세션을 하나만 쓸 때는 메인 작업 트리에서 바로 전환해도 된다. 전환 전에 `git status --short`로 커밋 안 된 변경이 없는지 확인하고, 있으면 어떻게 할지 사용자에게 먼저 묻는다.

```bash
git fetch origin develop
git switch -c feat/#123-add-review-api origin/develop
```

### Commit

```text
[TYPE/#issue-number] 한글로 간결하게

- 작업 내용 상세 1
- 작업 내용 상세 2
```

```text
[FEAT/#123] 리뷰 생성 API 추가

- ReviewController에 POST /reviews 엔드포인트 추가
- ReviewServiceImpl에 createReview 메서드 구현
- 리뷰 이미지 S3 업로드 로직 연동
```

```text
[FIX/#346] 로그인 시 NPE 수정

- JwtAuthFilter에서 null 토큰에 대한 방어 처리 추가
```

허용 타입: `FEAT`, `FIX`, `REFACTOR`, `STYLE`, `DOCS`, `TEST`, `CHORE`, `HOTFIX`, `MERGE`

슬래시 커맨드: `/commit`

### PR

`.github/PULL_REQUEST_TEMPLATE.md` 기준으로 작성:

```markdown
## #️⃣연관된 이슈
> close #이슈번호

## 📝작업 내용
> 무엇을 왜 변경했는지

## 🔎코드 설명(스크린샷(선택))
> 핵심 변경 사항 설명

## 💬고민사항 및 리뷰 요구사항 (Optional)
> 리스크, 테스트 누락, 배포 고려사항

## 비고 (Optional)
> 참고 링크 등
```

**PR 라벨 필수** (릴리스 노트 분류 기준, `.github/release.yml`). `gh pr create --label "<라벨>"`로 생성 시 붙인다.

| 커밋 타입 | 라벨 | 릴리스 노트 분류 |
|---|---|---|
| FEAT | `:sparkles: feature` | ✨ 기능 |
| FIX | `:bug: bug` | 🐛 버그 수정 |
| HOTFIX | `:rotating_light: hotfix` | 🐛 버그 수정 |
| REFACTOR | `:recycle: refactor` | ♻️ 리팩토링 |
| DOCS | `:memo: docs` | 기타 |
| CHORE | `:wrench: chore` | 기타 |
| TEST | `:white_check_mark: test` | 기타 |

배포 PR(`[Deploy] v.N`)은 `🚀 deploy` 라벨로 노트에서 제외된다. Sprint Closing 워크플로가 자동으로 붙인다.

슬래시 커맨드: `/pr`

---

## 스프린트 운영

[ASSU BE Sprint](https://github.com/orgs/ASSU-dev/projects/3) 보드에서 **1주 스프린트(수 ~ 화)** 단위로 작업하고 배포한다. (12/7에 화 ~ 월에서 변경, 전환을 위해 스프린트 1만 12/1 ~ 12/8)

### 이슈 생성 시 스프린트 등록

이슈를 만들면 바로 사용자에게 **"이번 스프린트 / 다음 스프린트 / 나중에"** 중 언제 할지 묻고 보드에 등록한다.

```bash
.claude/scripts/sprint-add.sh <issue-number> current
.claude/scripts/sprint-add.sh <issue-number> next
.claude/scripts/sprint-add.sh <issue-number> later
```

- `later`는 스프린트 값 없이 보드에만 등록한다 (백로그).
- `gh`에 project 권한이 없으면 먼저 `gh auth refresh -s project`.

### 머지 규칙

- 스프린트 중에는 **develop까지만** 머지한다. main 체리픽은 하지 않는다.
- FE와 맞춰야 하는 작업은 같은 스프린트 안에 FE도 끝나는 경우에만 develop에 머지한다.
- 종료일(화)에 develop → main을 한 번에 머지한다. 끝내지 못한 작업은 feature flag로 끄거나, 협의 후 배포를 미룬다.
- 긴급 수정은 hotfix (Worktree 절 참고).

### 자동화 (`.github/workflows/`)

| 워크플로 | 시점 | 하는 일 |
|---|---|---|
| `sprint-closing.yml` | 화 10:07 KST | `[Deploy] v.N` PR 생성·갱신, 완료·미완료·미분류 카드 목록, Discord 종료 알림 |
| `sprint-closing.yml` | develop push | 열린 배포 PR 본문만 갱신 (Discord 없음) |
| `sprint-rollover.yml` | 수 00:07 KST | 다음 스프린트가 없으면 4주치 일괄 생성, 지난 스프린트의 미완료 카드를 현재 스프린트로 이동, Discord 전환 알림(지난 스프린트 완료·릴리스 노트, 이월, 이번 스프린트) |
| `cd-prod-argocd.yml` | main push | prod 배포 후 `v.N` 태그와 Release(자동 릴리스 노트) 생성 |

예약 실행은 GitHub `schedule`을 쓰지 않고 AWS EventBridge 규칙(`sprint-closing`, `sprint-rollover`) → Lambda `assu-sprint-dispatch`만 맡는다 (`infra/sprint-dispatch/`). GitHub `schedule`은 실행이 빠지거나 16~19시간 늦게 와서 중복 알림을 만들어 지웠다(#799). EventBridge 호출은 `once` 입력을 넣어, 6일 안에 같은 실행(closing은 같은 모드)이 이미 성공했으면 건너뛴다 (재시도로 두 번 실행돼도 알림은 한 번, 주 1회 실행이라 다음 주 실행은 막지 않음). 수동 재발송은 `once`를 체크하지 않는다. 워크플로와 Lambda 모두 조직 GitHub App `assu-sprint-bot` 토큰을 쓴다.

---

## 이슈 템플릿

| 타입 | 파일 | 슬래시 커맨드 |
|------|------|---------------|
| 기능 추가 | `.github/ISSUE_TEMPLATE/feature.md` | `/feature-issue` |
| 버그 수정 | `.github/ISSUE_TEMPLATE/fix.md` | `/fix-issue` |
| 리팩토링 | `.github/ISSUE_TEMPLATE/refactor.md` | `/refactor-issue` |
| 유지보수 | `.github/ISSUE_TEMPLATE/chore.md` | `/chore-issue` |
| 긴급 수정 | `.github/ISSUE_TEMPLATE/hotfix.md` | `/hotfix-issue` |
| 테스트 | `.github/ISSUE_TEMPLATE/test.md` | — |
| 문서 | `.github/ISSUE_TEMPLATE/docs.md` | — |

---

## DB 마이그레이션 (Flyway)

스키마 변경은 `ddl-auto: validate`라서 엔티티만 고치면 기동이 실패한다. 반드시 마이그레이션 SQL을 함께 추가한다. 상세는 `docs/guide/DB마이그레이션가이드.md`.

- 위치: `src/main/resources/db/migration/`
- 이름: `V<yyyyMMddHHmm>__<snake_case_설명>.sql` (예: `V202612081530__add_store_phone_column.sql`). 버전은 파일을 만드는 시각(KST)이며 develop의 마지막 버전보다 커야 한다.
- 베이스라인은 `V202612072316__baseline.sql`. `application.yml`의 `baseline-version`과 같아야 한다.
- 머지된 마이그레이션 파일은 수정하지 않는다. 고치려면 새 파일을 추가한다.
- DDL은 `IF [NOT] EXISTS`로 작성하고, 한 파일에는 문장을 가능한 한 하나만 둔다 (MariaDB는 DDL 롤백 불가).
- `flyway_schema_history`는 직접 수정하지 않는다. 실패 복구 등 예외는 가이드의 "이력 테이블 직접 수정 규칙"을 따른다.
- PR을 오래 열어 둔 경우 머지 전에 develop을 반영하고 버전이 가장 큰지 확인한다.

---

## 테스트 가이드

- 테스트 메서드명은 **영어**로 작성.
- given/when/then 흐름이 명확한 경우 주석으로 구분.
- 테스트 DB는 H2 인메모리 (`src/test/resources/application-test.yml`).
- PR 오픈 전 `./gradlew test` 실행 확인.

```java
@Test
void createReview_whenValidRequest_thenSuccess() {
    // given
    ...
    // when
    ...
    // then
    ...
}
```
