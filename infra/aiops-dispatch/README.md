# aiops-dispatch

Grafana의 prod 5xx 알람을 ASSU_BE_ops `repository_dispatch(grafana-5xx)`로 바꿔 `aiops-analyze.yml`을 깨우는 Lambda. 예전에는 Contact point가 팀원 개인 PAT로 GitHub를 직접 불렀다. Grafana webhook에는 고정 헤더만 넣을 수 있어 1시간짜리 App 토큰을 쓸 수 없으므로, 서명 검증과 토큰 발급을 이 함수가 맡는다 (#794).

```text
Grafana Contact point "AIOps GitHub" (HMAC-SHA256 서명, timestamp 포함)
  └▶ Lambda Function URL assu-aiops-dispatch (AuthType NONE)
       1. 서명·timestamp(±300초) 검증, 실패 401
       2. event_type grafana-5xx, client_payload 키(state·uri·status·exception·startsAt)·문자열 512자 이하만 허용, 실패 400
       3. Parameter Store의 App 키로 토큰 발급 (ASSU_BE_ops, contents:write, 1시간) → dispatch → 즉시 폐기
```

| 항목 | 값 |
|---|---|
| GitHub App | `assu-aiops-dispatch-bot` (ASSU_BE_ops에만 설치, Contents read/write, Webhook 없음) |
| Parameter Store | `/assu/shared/github/AIOPS_DISPATCH_CLIENT_ID`, `AIOPS_DISPATCH_PRIVATE_KEY`, `AIOPS_DISPATCH_HMAC_SECRET` (뒤 둘은 SecureString) |
| Lambda | `assu-aiops-dispatch` (nodejs24.x, arm64, 256MB, 예약 동시성 2, 외부 의존성 없음) |
| 공개 주소 | Function URL (AuthType NONE). 누구나 호출할 수 있어 서명 검증이 유일한 인증이다 |
| IAM 역할 | `assu-aiops-dispatch-lambda` (위 파라미터 3개 읽기 + 로그) |
| 로그 | CloudWatch `/aws/lambda/assu-aiops-dispatch` (90일 보관). 거부는 `rejected`, 성공은 `dispatched`로 남고 키·토큰·서명은 남기지 않는다 |

## 배포

```bash
./infra/aiops-dispatch/deploy.sh
```

역할·함수·예약 동시성·Function URL·호출 권한을 만들거나 갱신한다. 여러 번 실행해도 된다. 기본 프로필은 `assu-admin`. 마지막 줄에 Function URL을 출력한다.

## Grafana Contact point 설정

`AIOps GitHub` (webhook)

| 항목 | 값 |
|---|---|
| URL | 위 Function URL |
| HTTP method | POST |
| Authorization | 비움 |
| HMAC Secret | Parameter Store `AIOPS_DISPATCH_HMAC_SECRET` 값 (Grafana에 암호화 저장) |
| HMAC Header | 비움 (기본값 `X-Grafana-Alerting-Signature`) |
| HMAC Timestamp Header | `X-Grafana-Alerting-Timestamp` |
| Custom payload | 그대로 (`event_type`·`client_payload` 템플릿) |

## 확인

Grafana → Alerting → Contact points → `AIOps GitHub` → Test. 테스트 알림에는 `uri` 라벨이 없어서 ops 워크플로가 이슈 없이 바로 끝난다. ops Actions에 `repository_dispatch` 실행이 생기고 Lambda 로그에 `dispatched`가 남으면 정상.

서명 없이 호출하면 401이어야 한다.

```bash
curl -s -o /dev/null -w '%{http_code}\n' -X POST "$FUNCTION_URL" -d '{}'
```

## 키 교체

1. App 설정 → Private keys → Generate
2. Parameter Store `AIOPS_DISPATCH_PRIVATE_KEY` 갱신 (`--overwrite --value file://<pem>`)
3. Contact point Test로 확인 후 옛 키 삭제, 로컬 pem 삭제

HMAC secret을 바꿀 때는 Parameter Store와 Contact point를 같이 바꾼다. 함수는 따뜻한 동안 값을 캐시하므로 `deploy.sh`를 다시 실행해 새로 띄운다.
