# DB 마이그레이션 가이드

> 최종 수정: 2026-12-07 · 수정자: eeeeeaaan

DB 스키마는 Flyway로 관리한다. 더 이상 `ddl-auto: update`로 테이블·컬럼이 자동 생성되지 않는다. 엔티티를 바꾸면 **마이그레이션 SQL을 같이 작성**해야 한다.

## 핵심 규칙
- 엔티티의 테이블·컬럼·인덱스·제약을 바꾸는 PR에는 마이그레이션 파일이 반드시 포함된다.
- 마이그레이션이 없으면 앱이 기동할 때 `ddl-auto: validate`에서 실패한다. CI의 MariaDB 테스트(`FlywayEmptyDatabaseMigrationTest`)도 같은 이유로 실패한다.
- 이미 develop에 머지된 마이그레이션 파일은 수정하지 않는다. 고치려면 새 파일을 추가한다. 체크섬이 달라지면 기동이 실패한다.

## 파일 규칙
- 위치: `src/main/resources/db/migration/`
- 이름: `V<순번>__<snake_case_설명>.sql`
  - 예: `V2__add_store_phone_column.sql`
- 순번은 develop에 있는 **가장 큰 버전 + 1**이다. 빠진 번호나 중복 번호를 만들지 않는다.
- 베이스라인 `V1__baseline.sql`은 Flyway 도입 시점(2026-12-07)의 prod 스키마다.
- 한 파일에는 하나의 목적만 담는다.

## 작성 절차
1. 엔티티를 수정한다.
2. 다음 순번 이름으로 SQL 파일을 만들고 변경 DDL을 작성한다.
3. `./gradlew test`를 실행한다. `FlywayEmptyDatabaseMigrationTest`는 빈 MariaDB에서 마이그레이션을 모두 실행한 뒤 엔티티와 일치하는지 검증한다. Docker가 켜져 있어야 한다.
4. 컬럼·테이블 이름은 엔티티 매핑과 정확히 일치시킨다.

```sql
ALTER TABLE store ADD COLUMN phone_num varchar(20) NULL;
```

## 번호 충돌 주의
PR 두 개가 같은 순번(예: `V2`)을 만들면 파일 이름이 달라 git 충돌은 나지 않지만, 둘 다 머지된 뒤 앱이 `Found more than one migration with version 2` 오류로 기동하지 못한다. 각 PR의 CI는 자기 브랜치만 보므로 머지 전에는 잡히지 않는다.

- develop에 머지하기 직전에 `git fetch origin develop`으로 최신 마이그레이션 번호를 확인한다.
- 먼저 머지된 PR이 같은 번호를 썼다면 내 파일 번호를 올리고 develop을 머지한 뒤 테스트를 다시 실행한다.
- `out-of-order`는 꺼져 있다. 이미 적용된 번호보다 작은 번호는 뒤늦게 추가하지 않는다.

## 배포 시 동작
| 대상 DB | 동작 |
|---|---|
| Flyway 도입 전부터 있던 DB (이력 테이블 없음) | 첫 기동 때 `flyway_schema_history`를 만들고 버전 `1`을 baseline으로 기록한다. 베이스라인 SQL은 실행하지 않고 `V2` 이후 마이그레이션만 적용한다. |
| 빈 DB (로컬, 새 환경) | 베이스라인 SQL부터 모두 실행해 prod와 같은 구조를 만든다. |

- prod를 dev로 복사하는 백오피스 동기화는 `flyway_schema_history`도 함께 복사한다. 동기화 후 dev를 재시작하면 develop에만 있는 마이그레이션이 적용된다.
- 배포 중에는 구버전 파드가 같은 DB를 함께 사용한다. 컬럼 삭제·이름 변경처럼 구버전 코드가 깨지는 변경은 두 번에 나눠 배포한다.

## 문제 해결
| 증상 | 원인과 조치 |
|---|---|
| `Schema-validation: missing column/table` | 엔티티에 맞는 마이그레이션이 없다. 변경 DDL을 새 파일로 추가한다. |
| `Migration checksum mismatch` | 적용된 파일을 수정했다. 원래 내용으로 되돌리고 새 파일을 추가한다. |
| `Found more than one migration with version N` | 같은 번호의 파일이 둘 이상이다. 나중에 머지된 파일의 번호를 올린다. |
| `Detected resolved migration not applied to database` | 이미 적용된 것보다 작은 번호의 파일이 뒤늦게 추가됐다. 번호를 가장 큰 번호 + 1로 올린다. |
| 로컬 DB를 처음부터 다시 만들고 싶다 | 스키마를 비우고(`DROP DATABASE` 후 `CREATE DATABASE`) 앱을 다시 실행한다. |

## 변경 이력
| 날짜 | 수정자 | 내용 |
|---|---|---|
| 2026-12-07 | eeeeeaaan | Flyway 도입에 따른 마이그레이션 가이드 작성 (#739) |
