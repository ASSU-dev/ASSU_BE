# sprint-dispatch

EventBridge 예약 규칙이 ASSU_BE 스프린트 워크플로를 `workflow_dispatch`로 깨우는 Lambda. 스프린트 워크플로의 유일한 예약 트리거다. GitHub 예약 실행(`schedule`)은 빠지거나 크게 늦어 중복 알림을 만들어 지웠다(#799) (#782).

```text
EventBridge 규칙 sprint-closing (화 10:07 KST)  ┐
EventBridge 규칙 sprint-rollover (수 00:07 KST) ┴▶ Lambda assu-sprint-dispatch ─▶ POST /repos/ASSU-dev/ASSU_BE/actions/workflows/<workflow>/dispatches
                                                     └ Parameter Store의 App 키로 토큰 발급 (ASSU_BE, actions:write, 1시간) → 호출 후 즉시 폐기

CloudWatch 알람 3개 ─▶ SNS assu-sprint-dispatch-alarm ─▶ Lambda assu-sprint-alarm-notify ─▶ Discord 스프린트 채널
```

| 항목 | 값 |
|---|---|
| GitHub App | `assu-sprint-bot` (ASSU_BE에만 설치) |
| Parameter Store | `/assu/shared/github/SPRINT_BOT_APP_ID`, `/assu/shared/github/SPRINT_BOT_PRIVATE_KEY` |
| Lambda | `assu-sprint-dispatch` (nodejs24.x, arm64, 256MB, 외부 의존성 없음) |
| IAM 역할 | `assu-sprint-dispatch-lambda` (위 파라미터 2개 읽기 + 로그) |
| 허용 워크플로 | `sprint-closing.yml`, `sprint-rollover.yml` |
| 로그 | CloudWatch `/aws/lambda/assu-sprint-dispatch` (90일 보관) |

## 실패 알람

GitHub `schedule` 백업을 지웠으므로(#799) 예약 호출이 실패하면 스프린트 채널로 알린다. 알람이 오면 Actions에서 실행 기록을 확인하고, 없으면 워크플로를 수동 실행한다.

| 알람 | 지표 | 잡는 실패 |
|---|---|---|
| `sprint-dispatch-lambda-errors` | `AWS/Lambda Errors` (`assu-sprint-dispatch`) | App 키 읽기, 토큰 발급, `dispatches` 호출 실패 (비동기 재시도 2회 포함) |
| `sprint-closing-failed-invocations` | `AWS/Events FailedInvocations` (`sprint-closing`) | 규칙이 Lambda를 부르지 못함 |
| `sprint-rollover-failed-invocations` | `AWS/Events FailedInvocations` (`sprint-rollover`) | 규칙이 Lambda를 부르지 못함 |

5분 합계 1 이상이면 울리고, 데이터가 없으면 정상으로 본다. 복구(OK) 알림은 보내지 않는다. 못 잡는 경우: 워크플로가 GitHub에서 실패한 경우, 규칙이 꺼져 있어 아예 호출하지 않는 경우.

웹훅 URL은 Actions Secret `SPRINT_DISCORD_WEBHOOK_URL`과 같은 값을 Parameter Store에 둔다. 처음 한 번, 값이 화면·기록에 남지 않게 입력한다.

```bash
read -rs WEBHOOK && aws --profile assu-admin --region ap-northeast-2 ssm put-parameter --name /assu/shared/discord/SPRINT_DISCORD_WEBHOOK_URL --type SecureString --value "$WEBHOOK" && unset WEBHOOK
```

## 배포

```bash
./infra/sprint-dispatch/deploy.sh
```

역할·함수·규칙 대상, 실패 알람(SNS·알림 Lambda·CloudWatch 알람)을 만들거나 갱신한다. 여러 번 실행해도 된다. 기본 프로필은 `assu-admin`.

## 수동 호출 (dry run)

```bash
aws --profile assu-admin lambda invoke --function-name assu-sprint-dispatch --cli-binary-format raw-in-base64-out --payload '{"workflow":"sprint-closing.yml","ref":"develop","inputs":{"mode":"closing","dry_run":"true"}}' /dev/stdout
```

## 키 교체

1. App 설정 → Private keys → Generate
2. Parameter Store `SPRINT_BOT_PRIVATE_KEY` 갱신 (`--overwrite --value file://<pem>`)
3. ASSU_BE Actions Secret `SPRINT_BOT_PRIVATE_KEY` 갱신 (워크플로는 `SPRINT_BOT_CLIENT_ID`·`SPRINT_BOT_PRIVATE_KEY`를 씀)
4. 위 dry run 호출과 Actions에서 sprint 워크플로 dry run 확인 후 옛 키 삭제, 로컬 pem 삭제
