# CI/CD 워크플로우 가이드

ASSU 서버 repo 의 GitHub Actions 워크플로우는 **환경(dev / prod)** 과 **배포 방식(Docker EC2 / ArgoCD K3S)** 의 조합으로 분리되어 있습니다.

## 파일 구성

```text
.github/workflows/
├── ci.yml                          # develop push, develop·main 대상 PR 빌드 검증
├── cd-prod-argocd.yml              # prod → ArgoCD GitOps (활성) + v.N 태그·Release 자동 생성 (.github/release.yml 분류)
├── cd-dev-argocd.yml               # dev  → ArgoCD GitOps (활성, K3S 노드 분리 완료 후 전환)
├── sprint-closing.yml              # 화 10:07 KST [Deploy] v.N PR 생성·갱신 + Discord 종료 알림, develop push 시 배포 PR 본문 갱신, 예약·once 실행은 12시간 내 같은 모드 성공 시 건너뜀 (SPRINT_BOT_CLIENT_ID·SPRINT_BOT_PRIVATE_KEY, SPRINT_DISCORD_WEBHOOK_URL)
├── sprint-rollover.yml             # 매주 수 00:07 KST 미완료 카드 이동 + 다음 스프린트 없으면 4주치 생성 + Discord 전환 알림 (SPRINT_BOT_CLIENT_ID·SPRINT_BOT_PRIVATE_KEY, SPRINT_DISCORD_WEBHOOK_URL)
├── secret-scan.yml                 # develop·main push, PR 시 gitleaks 로 전체 git 이력의 비밀값 검사
└── unused/                         # 비활성화 보관
    ├── cd-prod-docker.yml          # prod 의 legacy 경로 (ArgoCD 안정화 전까지 rollback 용)
    └── cd-dev-docker.yml           # dev 의 legacy 경로 (기존 TEST EC2, ArgoCD 안정화 전까지 rollback 용)
```

| 파일 | 환경 | 방식 | 트리거 브랜치 | 대상 인프라 |
|---|---|---|---|---|
| `cd-prod-docker.yml` | prod | Docker Compose (legacy) | `main` | `EC2_HOST` |
| `cd-prod-argocd.yml` | prod | ArgoCD GitOps (K3S) | `main` | `assu-prod` namespace |
| `cd-dev-docker.yml` | dev | Docker Compose (legacy) | `develop` | `TEST_EC2_HOST` |
| `cd-dev-argocd.yml` | dev | ArgoCD GitOps (K3S) | `develop` | `assu-dev` namespace |

## 비활성화 컨벤션: `.github/workflows/unused/`

GitHub Actions 는 **`.github/workflows/` 직속 yml 파일만** 워크플로우로 등록합니다. 하위 폴더 파일은 워크플로우로 인식되지 않으므로, 일시적으로 끄고 싶은 파일은 `unused/` 로 옮겨 둡니다.

- Actions 탭에서 사라지고 `workflow_dispatch` 도 노출되지 않아 **실수 트리거가 원천 차단**됩니다.
- 다시 켤 때는 `git mv` 한 줄: `git mv .github/workflows/unused/foo.yml .github/workflows/foo.yml`

## Docker vs ArgoCD 동작 차이

| 항목 | Docker (`cd-*-docker.yml`) | ArgoCD (`cd-*-argocd.yml`) |
|---|---|---|
| 흐름 | DockerHub push → SSH 로 EC2 에 접속해 `docker compose pull && up` | DockerHub push → manifest repo `*/deployment.yml` 의 image 태그 갱신 커밋 → ArgoCD 가 K3S 로 자동 sync |
| 이미지 태그 | `:latest` 를 EC2 가 pull (변경점 식별은 SHA 태그로 별도 push) | `:{sha}` 로 deployment.yml 을 고정 (rollback 용이) |
| 필요 secret | `EC2_HOST` / `EC2_SSH_KEY` 또는 `TEST_EC2_HOST` / `TEST_EC2_SSH_KEY`, `SERVICE_ACCOUNT_B64`, DockerHub | `DEPLOY_BOT_CLIENT_ID` / `DEPLOY_BOT_PRIVATE_KEY` (조직 GitHub App `assu-deploy-bot`, config·manifest 접근), DockerHub |
| 배포 검증 | `/actuator/health` 폴링 + Discord 알림 | ArgoCD 가 sync / 헬스체크. 결과는 클러스터 / ArgoCD UI 에서 확인 |
| 언제 사용 | K3S 전환 전, 또는 ArgoCD 장애 시 rollback 경로 | K3S 전환 완료 후 표준 경로 |