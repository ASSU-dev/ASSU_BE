# Assu AIOps 가이드

> 최종 수정: 2026-11-29 · 수정자: 2ghrms

prod 5xx 알림을 받아 원인 분석 이슈와 수정 PR을 만드는 봇(#661)의 구조, 사용법, 비밀값 관리, 트러블슈팅을 정리한다. 알람 규칙과 라우팅은 [모니터링가이드](모니터링가이드.md) 2-2·3-2에 있다.

---

## 1. 개요

prod에서 5xx가 나면 봇이 로그·지표와 develop 코드를 보고 **원인 분석 이슈**를 ASSU_BE에 만든다. 사람이 이슈를 보고 `aiops-fix` 라벨을 붙이면 **수정 PR**까지 만든다. 머지는 항상 사람이 한다.

```text
[1단계: 자동]
Grafana "5xx 에러 발생"(prod, 라벨 aiops=5xx)
  ├→ Discord (다른 알람과 동일)
  └→ Contact point "AIOps GitHub" → Lambda assu-aiops-dispatch(서명 검증) → ASSU_BE_ops repository_dispatch(grafana-5xx)
       aiops-analyze.yml
         1. 지문 = sha1(uri|status|exception) 앞 12자리
         2. 같은 지문의 열린 aiops 이슈가 있으면 "다시 발생" 댓글만 달고 끝 (Claude 실행 안 함)
         3. 오늘 aiops 이슈가 5개 이상이면 끝
         4. Loki ERROR·스택, 5xx 지표, 인프라 지표(재시작·up·DB 대기) 수집 → 마스킹
         5. Claude(sonnet, 최대 25턴)가 develop 코드와 대조해 원인 분류(코드/인프라/불명)
         6. ASSU_BE 이슈 생성: [FIX/#번호] 제목, 라벨 aiops·bug, 본문 끝에 aiops-fp:<지문>

[2단계: 사람 승인]
ASSU_BE 이슈에 aiops-fix 라벨
  → ASSU_BE aiops-relay.yml → ASSU_BE_ops repository_dispatch(aiops-fix)
       aiops-fix.yml
         1. 열린 aiops 이슈인지 확인, 멤버·협업자 댓글만 지시로 반영
         2. Claude가 최소 수정 + 회귀 테스트 + compileJava 확인
            (원인이 인프라/불명이거나 분석이 틀렸으면 수정하지 않고 이유를 댓글로 남김)
         3. 보호 경로(.github, build.gradle, config, manifest, Dockerfile 등)·비밀값 diff 검사
         4. fix/#번호-slug 브랜치 → develop 대상 PR → 기존 CI가 테스트
```

**왜 이렇게 나눴나**
- ASSU_BE는 공개 레포라 Actions 로그와 이슈가 모두 공개된다. 원본 로그를 다루는 분석·수정은 비공개 `ASSU_BE_ops`에서 돌리고, ASSU_BE에는 마스킹한 요약 이슈와 PR만 올린다.
- 수정은 사람이 근거를 확인한 건만 돌린다. 오탐이면 이슈만 닫으면 되고, 무거운 수정 실행이 승인 건으로 제한된다.
- 봇은 운영 비밀(`ASSU_BE_config`), AWS, 클러스터에 접근하지 않는다. 로그·지표는 Grafana Viewer 토큰으로만 읽고, 테스트는 PR CI가 돌린다.

## 2. aiops 이슈를 받았을 때

| 상황 | 할 일 |
|---|---|
| 원인 분류 `코드`, 근거가 맞음 | `aiops-fix` 라벨을 붙인다(3장). 수정 방향을 바꾸고 싶으면 라벨 전에 댓글로 적는다(멤버 댓글은 분석보다 우선) |
| 원인 분류 `인프라` | PR 대상이 아니다. 이슈의 확인 항목대로 모니터링가이드 3-3 절차로 대응하고 이슈에 조치를 남긴 뒤 닫는다 |
| `불명` / 오탐 | 닫는다. 같은 지문이 다시 나면 새 이슈가 생긴다 |
| 같은 이슈에 "다시 발생" 댓글이 쌓임 | 아직 안 고쳐졌다는 뜻이다. 우선순위를 올린다 |
| 봇 PR이 올라옴 | 일반 PR처럼 리뷰한다. CI가 테스트를 돌린다. 봇은 머지하지 않는다 |

## 3. 수정 PR 요청하기 (`aiops-fix` 라벨)

라벨만 붙이면 PR 생성까지 자동이다. 사람은 리뷰와 머지만 한다.

- 조건: 이슈가 **열려 있고** `aiops` 라벨이 있어야 한다. `aiops-fix` 라벨은 Triage 이상 권한만 붙일 수 있다. 닫힌 이슈에 붙이면 중계만 되고 ops에서 `not an open aiops issue`로 멈춘다.
- 진행 표시: 1분 안에 이슈에 "수정 작업을 시작했어요" 댓글이 달린다. 수정은 보통 1~10분 걸린다. 댓글이 안 달리면 8장을 본다.
- 결과는 넷 중 하나다.

| 결과 | 이슈에 남는 것 |
|---|---|
| PR 생성 | `fix/#번호-slug` → develop PR(이슈 연결, 회귀 테스트 포함). CI 결과를 보고 리뷰·머지 |
| 수정 안 함 | 이유 댓글. 근거가 부족하거나 인프라 원인이라고 봇이 판단한 경우 |
| 변경 없음 | "변경 사항이 없어 PR을 만들지 않았어요" 댓글 |
| 실행 실패 | 댓글 없이 ops Actions 실패. 보호 경로 변경·비밀값 diff 검출도 여기서 PR 없이 중단된다 |

- 방향 지시: 라벨을 붙이기 **전에** "이 메서드에서 null 처리" 같은 댓글을 남기면 봇이 같이 읽는다. Owner·Member·Collaborator 댓글만 읽고 외부인 댓글은 무시한다.
- 다시 시키기: 댓글로 지시를 보탠 뒤 라벨을 뗐다가 다시 붙인다. 실행마다 Claude 사용량이 든다.

## 4. 구성 요소 위치

| 구성 | 위치 |
|---|---|
| 분석·수정 워크플로, 프롬프트, 스크립트 | `ASSU-dev/ASSU_BE_ops` (비공개). 설정 표는 그 레포 README |
| 라벨 중계 워크플로 | `.github/workflows/aiops-relay.yml` (#662, 토큰 권한 최소화 #684) |
| 라벨 | `aiops`(봇 이슈 표시), `aiops-fix`(수정 승인) |
| GitHub App | `assu-be-aiops-bot`. 권한 Contents·Issues·Pull requests 쓰기만, ASSU_BE·ASSU_BE_ops에만 설치. 워크플로마다 토큰 권한을 더 좁힌다: 중계 `permission-contents: write`, analyze `permission-issues: write`, fix는 세 권한 모두 |
| 알람 규칙 | `manifest/monitoring/alerting/assu-slo.json`의 `5xx 에러 발생` (라벨 `aiops=5xx`, `by (uri, status, exception)`) |
| Grafana 라우팅 | Contact point `AIOps GitHub`(webhook → Lambda Function URL, HMAC 서명, resolved 미발송, custom payload)와 알림 정책 경로 2개. git 밖(UI/API)에서 관리한다 (모니터링가이드 2-2) |
| dispatch 중계 | Lambda `assu-aiops-dispatch` (`infra/aiops-dispatch/`). 서명 확인 후 GitHub App `assu-aiops-dispatch-bot`(ASSU_BE_ops만, Contents 쓰기)으로 1시간 토큰을 받아 dispatch하고 바로 폐기한다 (#794) |
| 실행 로그 | ops 레포 Actions. 원본 로그와 분석 과정은 여기에만 남는다(조직 멤버만 열람) |

## 5. 비밀값과 만료

| 이름 | 저장 위치 | 용도 | 만료 | 갱신 방법 |
|---|---|---|---|---|
| `CLAUDE_CODE_OAUTH_TOKEN` | ops Secret | Claude 실행(구독자 계정) | 발급일로부터 약 1년(2026-11-29 발급) | 구독자가 `claude setup-token` 재실행 → Secret 교체 |
| `GRAFANA_TOKEN` | ops Secret | Loki·Prometheus 조회 (서비스 계정 `aiops-bot`, Viewer) | **2027-07-01** | Grafana → Service accounts → `aiops-bot` → 새 토큰 → Secret 교체 → 옛 토큰 삭제 |
| `AIOPS_DISPATCH_CLIENT_ID`, `AIOPS_DISPATCH_PRIVATE_KEY` | Parameter Store `/assu/shared/github/` | Lambda가 `assu-aiops-dispatch-bot` 토큰 발급(호출마다 1시간짜리, ASSU_BE_ops·contents:write, 사용 후 폐기) | 없음 | `infra/aiops-dispatch/README.md` 키 교체 |
| `AIOPS_DISPATCH_HMAC_SECRET` | Parameter Store + Contact point `AIOps GitHub`의 HMAC Secret | Grafana 요청 서명 검증 | 없음 | 두 곳을 같이 바꾸고 `deploy.sh` 재실행 → 7장 수동 테스트 |
| `AIOPS_APP_ID`(ops), `AIOPS_CLIENT_ID`(ASSU_BE), `AIOPS_APP_PRIVATE_KEY` | ops·ASSU_BE Secret | App 토큰 발급(실행마다 1시간짜리, 레포 1개 범위, 워크플로별 필요한 권한만) | 없음 | 유출 의심 시 App 설정에서 새 키 생성 → 두 레포 Secret 교체 → 옛 키 삭제 |
| `GRAFANA_URL` | ops Variable | Grafana 주소 | - | - |

> ⚠️ Grafana 토큰이 만료되면 **알림은 Discord로만 오고 봇은 조용히 멈춘다.** 2027-06 중에 갱신한다. dispatch는 2026-12-14부터 개인 PAT 대신 App 토큰이라 만료가 없다(#794).

## 6. 제한과 비용

- 같은 지문은 이슈 하나로 모으고 Claude를 다시 띄우지 않는다. 이슈는 하루 5개까지(`DAILY_ISSUE_LIMIT`).
- 분석 1회 약 2분, 수정 1회 약 1~10분. ops는 비공개 레포라 Actions 무료 한도(월 약 2,000분 = $12 크레딧)에서 차감된다. 월 수십 회여도 10% 안쪽이다. ASSU_BE(공개)의 중계 워크플로는 무료다.
- Claude 사용량은 구독자 계정 한도를 같이 쓴다. 알림이 폭주해 봇 실행을 멈추려면 ops 레포 Actions에서 `AIOps analyze` 워크플로를 Disable한다(7장).
- 공개 레포에 올라가는 이슈 본문·제목은 마스킹(토큰·JWT·이메일·전화번호·학번·IP·키 패턴)을 한 번 더 거치고, Secret 값이 포함되면 이슈 생성을 중단한다.

## 7. 수동 테스트와 끄기

```bash
# 분석 경로 (테스트 이슈가 실제로 생기므로 확인 후 닫는다)
# Git Bash에서는 uri가 Windows 경로로 바뀌므로 MSYS_NO_PATHCONV=1 을 붙인다
MSYS_NO_PATHCONV=1 gh workflow run aiops-analyze.yml -R ASSU-dev/ASSU_BE_ops -f uri=/aiops-e2e-test -f status=500 -f exception=TestException

# 라벨 중계만 확인 (Claude 미실행, 사용량 0): 닫힌 aiops 이슈에 aiops-fix 라벨을 붙였다 뗀다
#   ASSU_BE 'AIOps fix relay' 성공 → ops 'AIOps fix'가 'not an open aiops issue'로 실패하면 정상
gh issue edit <닫힌 aiops 이슈> -R ASSU-dev/ASSU_BE --add-label aiops-fix
gh issue edit <닫힌 aiops 이슈> -R ASSU-dev/ASSU_BE --remove-label aiops-fix

# 수정 경로 (열린 aiops 이슈 번호)
gh workflow run aiops-fix.yml -R ASSU-dev/ASSU_BE_ops -f issue=<번호>

# 웹훅만 확인: Grafana → Contact points → AIOps GitHub → Test
#   테스트 알림에는 uri 라벨이 없어서 워크플로가 이슈 없이 바로 끝난다(정상)
#   Lambda 로그 /aws/lambda/assu-aiops-dispatch 에 "dispatched"가 남는다
```

- 봇만 잠시 끄기: ops 레포 Actions에서 `AIOps analyze` 워크플로를 Disable한다. Discord 5xx 알림은 그대로 온다.
  - Grafana Silence(`aiops=5xx`)는 쓰지 않는다. Discord 경로도 같은 라벨로 매칭돼서 5xx Discord 알림까지 함께 멈춘다.
- 완전히 되돌리기 (순서를 지킨다. 바꾸면 그 사이 5xx 알림이 갈 곳이 없다)
  1. manifest `assu-slo.json`에서 규칙 라벨 `aiops`를 빼고 `notification_settings.receiver: Discord`를 되돌린 뒤 머지한다.
  2. manifest Actions `Grafana Alerting Sync` 성공을 확인하고, Grafana Alerting 화면에서 `5xx 에러 발생` 규칙의 Contact point가 `Discord`인지 확인한다.
  3. 그다음 알림 정책 경로 2개를 삭제한다.

## 8. 트러블슈팅

| 증상 | 원인·확인 |
|---|---|
| 5xx 알림은 Discord에 왔는데 ops 실행이 없음 | Contact point `AIOps GitHub` 전송 실패. Grafana → Alerting → Contact points의 오류 표시와 Lambda 로그(`/aws/lambda/assu-aiops-dispatch`)를 본다. `rejected: signature`면 HMAC Secret이 Parameter Store와 다름, 오류 로그면 `assu-aiops-dispatch-bot` 설치·키 확인 |
| 5xx 알림이 Discord에만 오고 AIOps로 안 감(규칙 변경 후) | `assu-slo.json`의 5xx 규칙에서 라벨 `aiops=5xx`가 빠졌거나 `notification_settings`가 다시 들어감. 직접 지정이 있으면 정책 라우팅을 타지 않는다 |
| 실행은 있는데 `Skip non-firing`에서 끝남 | payload에 uri가 없음. 규칙 쿼리의 `by (uri, status, exception)`과 정책 group by가 바뀌지 않았는지 확인 |
| `App token` 단계 실패 | App 설치가 풀렸거나 레포 선택에서 빠짐, 또는 키 교체 후 Secret 미반영. 워크플로가 요청한 `permission-*`이 App 설치 권한에 없어도 실패한다 |
| 기능을 추가했더니 `Resource not accessible by integration` | 그 워크플로 토큰 단계의 `permission-*`에 필요한 권한이 없음. 한 줄 추가 |
| `Collect evidence`가 전부 0줄 | `GRAFANA_TOKEN` 만료(2027-07-01) 또는 Grafana 인스턴스가 잠들어 `Loading` 503 |
| `Analyze with Claude` 실패 | `CLAUDE_CODE_OAUTH_TOKEN` 만료 또는 구독 한도 소진 |
| 라벨을 붙였는데 수정이 안 돎 | ASSU_BE `AIOps fix relay` 실행 확인. 이슈에 `aiops` 라벨이 같이 있어야 하고, 라벨은 Triage 이상만 붙일 수 있다 |
| Grafana API로 Contact point 테스트 시 `endpoint has been removed` | Grafana 13부터 `/apis/notifications.alerting.grafana.app/v1beta1/namespaces/<stack 네임스페이스>/receivers/{uid}/test` 로 바뀜 |

## 변경 이력

| 날짜 | 수정자 | 내용 |
|---|---|---|
| 2026-11-29 | 2ghrms | 최초 작성: 5xx 분석 이슈 → `aiops-fix` 라벨 승인 → 수정 PR 봇 (#661, #662, #684) |
