#!/usr/bin/env bash
set -euo pipefail

OWNER="ASSU-dev"
REPO="ASSU_BE"
PROJECT_NUMBER=3
SPRINT_FIELD="스프린트"

usage() {
  echo "사용법: $0 <issue-number> <current|next|later>" >&2
  exit 1
}

[ $# -eq 2 ] || usage
ISSUE="$1"
WHEN="$2"
case "$WHEN" in current|next|later) ;; *) usage ;; esac

ITEM_ID=$(gh project item-add "$PROJECT_NUMBER" --owner "$OWNER" \
  --url "https://github.com/$OWNER/$REPO/issues/$ISSUE" --format json --jq .id) || {
  echo "프로젝트 등록 실패. project 권한이 없다면: gh auth refresh -s project" >&2
  exit 1
}

if [ "$WHEN" = "later" ]; then
  echo "#$ISSUE → 프로젝트에 등록 (스프린트 미지정)"
  exit 0
fi

TODAY=$(TZ=Asia/Seoul date +%F)

PROJECT_JSON=$(gh api graphql \
  -f query='query($org:String!,$number:Int!,$field:String!){organization(login:$org){projectV2(number:$number){id field(name:$field){... on ProjectV2IterationField{id configuration{iterations{id title startDate duration}}}}}}}' \
  -f org="$OWNER" -F number="$PROJECT_NUMBER" -f field="$SPRINT_FIELD" \
  --jq '.data.organization.projectV2')

TARGET=$(jq -r --arg today "$TODAY" --arg when "$WHEN" '
  [.field.configuration.iterations[]
    | .end = ((.startDate | strptime("%Y-%m-%d") | mktime) + .duration * 86400 | strftime("%Y-%m-%d"))]
  | sort_by(.startDate)
  | if $when == "current"
      then map(select(.startDate <= $today and $today < .end))
      else map(select(.startDate > $today))
    end
  | first // empty
  | "\(.id)\t\(.title)\t\(.startDate)"' <<<"$PROJECT_JSON")

if [ -z "$TARGET" ]; then
  echo "#$ISSUE → 프로젝트에는 등록했지만 $WHEN 스프린트가 없습니다. Sprint Rollover 워크플로 실행 여부를 확인하세요." >&2
  exit 1
fi

IFS=$'\t' read -r ITERATION_ID TITLE START <<<"$TARGET"

gh project item-edit \
  --project-id "$(jq -r .id <<<"$PROJECT_JSON")" \
  --id "$ITEM_ID" \
  --field-id "$(jq -r .field.id <<<"$PROJECT_JSON")" \
  --iteration-id "$ITERATION_ID" >/dev/null

echo "#$ISSUE → $TITLE ($START 시작)"
