# sprint-dispatch

EventBridge 예약 규칙이 ASSU_BE 스프린트 워크플로를 `workflow_dispatch`로 깨우는 Lambda. GitHub 예약 실행(`schedule`)이 늦거나 빠질 때를 대비한 외부 호출이다 (#782).

```text
EventBridge 규칙 sprint-closing (화 10:07 KST)  ┐
EventBridge 규칙 sprint-rollover (수 00:07 KST) ┴▶ Lambda assu-sprint-dispatch ─▶ POST /repos/ASSU-dev/ASSU_BE/actions/workflows/<workflow>/dispatches
                                                     └ Parameter Store의 App 키로 토큰 발급 (ASSU_BE, actions:write, 1시간) → 호출 후 즉시 폐기
```

| 항목 | 값 |
|---|---|
| GitHub App | `assu-sprint-bot` (ASSU_BE에만 설치) |
| Parameter Store | `/assu/shared/github/SPRINT_BOT_APP_ID`, `/assu/shared/github/SPRINT_BOT_PRIVATE_KEY` |
| Lambda | `assu-sprint-dispatch` (nodejs24.x, arm64, 256MB, 외부 의존성 없음) |
| IAM 역할 | `assu-sprint-dispatch-lambda` (위 파라미터 2개 읽기 + 로그) |
| 허용 워크플로 | `sprint-closing.yml`, `sprint-rollover.yml` |
| 로그 | CloudWatch `/aws/lambda/assu-sprint-dispatch` (90일 보관) |

## 배포

```bash
./infra/sprint-dispatch/deploy.sh
```

역할·함수·규칙 대상을 만들거나 갱신한다. 여러 번 실행해도 된다. 기본 프로필은 `assu-admin`.

## 수동 호출 (dry run)

```bash
aws --profile assu-admin lambda invoke --function-name assu-sprint-dispatch --cli-binary-format raw-in-base64-out --payload '{"workflow":"sprint-closing.yml","ref":"develop","inputs":{"mode":"closing","dry_run":"true"}}' /dev/stdout
```

## 키 교체

1. App 설정 → Private keys → Generate
2. Parameter Store `SPRINT_BOT_PRIVATE_KEY` 갱신 (`--overwrite --value file://<pem>`)
3. ASSU_BE Actions Secret `SPRINT_BOT_PRIVATE_KEY` 갱신 (워크플로는 `SPRINT_BOT_CLIENT_ID`·`SPRINT_BOT_PRIVATE_KEY`를 씀)
4. 위 dry run 호출과 Actions에서 sprint 워크플로 dry run 확인 후 옛 키 삭제, 로컬 pem 삭제
