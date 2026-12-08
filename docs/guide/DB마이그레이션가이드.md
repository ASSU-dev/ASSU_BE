# DB 마이그레이션 가이드

> 최종 수정: 2026-12-08 · 수정자: eeeeeaaan

DB 스키마는 Flyway로 관리한다. 더 이상 `ddl-auto: update`로 테이블·컬럼이 자동 생성되지 않는다. 엔티티를 바꾸면 **마이그레이션 SQL을 같이 작성**해야 한다.

## 핵심 규칙
- 엔티티의 테이블·컬럼·인덱스·제약을 바꾸는 PR에는 마이그레이션 파일이 반드시 포함된다.
- 마이그레이션이 없으면 앱이 기동할 때 `ddl-auto: validate`에서 실패한다. CI의 MariaDB 테스트(`FlywayEmptyDatabaseMigrationTest`)도 같은 이유로 실패한다.
- 이미 develop에 머지된 마이그레이션 파일은 수정하지 않는다. 고치려면 새 파일을 추가한다. 체크섬이 달라지면 기동이 실패한다.

## 파일 규칙
- 위치: `src/main/resources/db/migration/`
- 이름: `V<yyyyMMddHHmm>__<snake_case_설명>.sql`
  - 예: `V202612081530__add_store_phone_column.sql`
- 버전은 파일을 만드는 시각(KST, 분 단위)이다. develop에 있는 마지막 버전보다 커야 한다. 이미 머지된 버전보다 작으면 `out-of-order: false` 설정 때문에 기동이 실패한다.
- 베이스라인 `V202612072316__baseline.sql`은 Flyway 도입 시점(2026-12-07)의 prod 스키마다.
- 한 파일에는 하나의 목적만 담는다. MariaDB는 DDL을 롤백하지 못하므로 문장은 가능한 한 하나만 둔다. 여러 문장 중 중간에 실패하면 앞 문장만 반영된 채 남는다.

## 작성 절차
1. 엔티티를 수정한다.
2. 현재 시각 버전으로 SQL 파일을 만들고 변경 DDL을 작성한다.
3. `./gradlew test`를 실행한다. `FlywayEmptyDatabaseMigrationTest`는 빈 MariaDB에서 마이그레이션을 모두 실행한 뒤 엔티티와 일치하는지 검증한다. Docker가 켜져 있어야 한다.
4. 컬럼·테이블 이름은 엔티티 매핑과 정확히 일치시킨다.

```sql
ALTER TABLE store ADD COLUMN IF NOT EXISTS phone_num varchar(20) NULL;
```

## DDL 작성 규칙
`ddl-auto: update` 시절이나 긴급 대응으로 DDL이 이미 DB에 반영돼 있을 수 있다. 예를 들어 dev에는 컬럼이 있는데 prod에는 없는 경우다. 이력에는 없고 DB에만 반영된 DDL을 다시 실행하면 `Duplicate column name`, `Table already exists`로 마이그레이션이 실패한다. 그래서 **DDL은 다시 실행해도 안전하게** 작성한다.

| 작업 | 작성 방식 |
|---|---|
| 컬럼 추가 | `ALTER TABLE t ADD COLUMN IF NOT EXISTS ...` |
| 테이블 생성 | `CREATE TABLE IF NOT EXISTS ...` |
| 인덱스 생성 | `CREATE INDEX IF NOT EXISTS ...` |
| 컬럼·테이블·인덱스 삭제 | `... DROP COLUMN IF EXISTS`, `DROP TABLE IF EXISTS`, `DROP INDEX IF EXISTS` |
| 컬럼 타입 변경 | `MODIFY COLUMN ...` (여러 번 실행해도 결과가 같다) |
| 데이터 `UPDATE`·`INSERT` | `WHERE` 조건이나 `INSERT IGNORE`로 중복 반영을 막는다 |

- `IF NOT EXISTS`는 이미 있는 대상의 정의가 같은지는 확인하지 않는다. 타입이 다르면 건너뛴 채 마이그레이션은 성공하지만, 앱 기동의 `validate`에서 걸린다. 의도한 안전장치다.

## 번호 충돌 주의
버전이 분 단위 시각이라 번호가 겹칠 가능성은 낮다. 다만 같은 분에 만든 두 PR은 둘 다 머지된 뒤 `Found more than one migration with version` 오류로 기동하지 못한다. 또한 PR을 오래 열어 두면 그 사이 머지된 다른 마이그레이션보다 버전이 작아질 수 있으니, 머지 전에 develop을 반영하고 버전이 가장 크도록 파일 이름을 다시 정한다.

- develop에 머지하기 직전에 `git fetch origin develop`으로 최신 마이그레이션 번호를 확인한다.
- 먼저 머지된 PR이 같은 번호를 썼다면 내 파일 번호를 올리고 develop을 머지한 뒤 테스트를 다시 실행한다.
- `out-of-order`는 꺼져 있다. 이미 적용된 번호보다 작은 번호는 뒤늦게 추가하지 않는다.

## 배포 시 동작
| 대상 DB | 동작 |
|---|---|
| Flyway 도입 전부터 있던 DB (이력 테이블 없음) | 첫 기동 때 `flyway_schema_history`를 만들고 버전 `202612072316`을 baseline으로 기록한다. 베이스라인 SQL은 실행하지 않고 그보다 큰 버전의 마이그레이션만 적용한다. |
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
| `Duplicate column name`, `Table already exists` | DDL이 이미 반영된 DB에서 다시 실행됐다. 파일을 `IF NOT EXISTS`로 고쳐 다시 올린다. (DDL 작성 규칙 참고) |
| 마이그레이션이 실행 중 실패해 이력에 `success = 0`이 남았다 | 아래 "이력 테이블 직접 수정 규칙"의 중간 실패 절차를 따른다. |
| 로컬 DB를 처음부터 다시 만들고 싶다 | 스키마를 비우고(`DROP DATABASE` 후 `CREATE DATABASE`) 앱을 다시 실행한다. |

## 이력 테이블 직접 수정 규칙
`flyway_schema_history`는 적용한 마이그레이션의 이력(버전, 체크섬, 성공 여부)이다. **이력 줄을 지우고 다시 머지하는 것은 그 마이그레이션이 DB에 실제로 반영되지 않았을 때만 안전하다.** 이력만 지우면 DB는 그대로인데 Flyway는 아직 적용하지 않은 것으로 알고 같은 SQL을 다시 실행한다.

현재 상태는 이렇게 확인한다.

```sql
SELECT installed_rank, version, description, success FROM flyway_schema_history ORDER BY installed_rank;
```

### 상황별 대처
| 상황 | DB에 반영됐나 | 대처 |
|---|---|---|
| 같은 버전 파일이 둘 이상 | 아니요. Flyway가 실행 전에 검증하다 멈춘다 | DB는 건드리지 않는다. 나중에 머지된 파일의 번호를 올린다. |
| 이미 적용된 번호보다 작은 번호가 추가됨 | 큰 번호만 적용됨 | 파일 번호를 가장 큰 번호 + 1로 올린다. |
| 적용된 파일을 수정함 (`checksum mismatch`) | 예, 이전 내용으로 | 파일을 되돌리고 변경은 새 파일로 추가한다. |
| 적용된 마이그레이션이 잘못된 내용 | 예 | 이력을 지우지 않고 고치는 새 마이그레이션을 추가한다. |
| 실행 중 실패 (`success = 0`) | 일부만 반영될 수 있음 | 아래 중간 실패 절차 |

### 중간 실패 절차
1. DB에서 파일의 어느 문장까지 실제로 반영됐는지 확인한다.
2. 반영된 부분은 직접 되돌린다. 되돌리지 않으면 다시 실행할 때 `already exists`로 또 실패한다.
3. `success = 0`인 이력 줄을 정리한다. Flyway `repair`를 쓰거나 해당 줄만 삭제한다.
4. 고친 파일을 다시 배포한다.

### 직접 수정해도 되는 경우
- **dev**: 실제로 반영되지 않은 마이그레이션이면 이력 줄을 지우고 다시 머지할 수 있다. 처음부터 되돌리려면 prod → dev 동기화를 실행한 뒤 dev를 재시작한다.
- **prod**: 이력 테이블을 수정하기 전에 백업을 받고 팀의 확인을 거친다. 어떤 줄을 왜 지우는지 PR이나 이슈에 남긴다.

## 변경 이력
| 날짜 | 수정자 | 내용 |
|---|---|---|
| 2026-12-08 | eeeeeaaan | 버전 표기를 yyyyMMddHHmm 타임스탬프로 변경 (#739) |
| 2026-12-08 | eeeeeaaan | DDL 재실행 안전 규칙과 이력 테이블 직접 수정 규칙 추가 (#739) |
| 2026-12-07 | eeeeeaaan | Flyway 도입에 따른 마이그레이션 가이드 작성 (#739) |
