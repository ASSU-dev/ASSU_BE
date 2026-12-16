#!/usr/bin/env bash
set -euo pipefail

PROFILE="${AWS_PROFILE:-assu-admin}"
REGION=ap-northeast-2
FUNCTION=assu-sprint-dispatch
ROLE=assu-sprint-dispatch-lambda
PARAM_PREFIX=/assu/shared/github/SPRINT_BOT_
DIR="$(cd "$(dirname "$0")" && pwd)"

aws() { command aws --profile "$PROFILE" --region "$REGION" "$@"; }

ACCOUNT=$(aws sts get-caller-identity --query Account --output text)
PARAM_ARN="arn:aws:ssm:${REGION}:${ACCOUNT}:parameter${PARAM_PREFIX}"

if ! aws iam get-role --role-name "$ROLE" >/dev/null 2>&1; then
  aws iam create-role --role-name "$ROLE" \
    --description "EventBridge sprint schedule -> GitHub workflow_dispatch (#782)" \
    --assume-role-policy-document '{"Version":"2012-10-17","Statement":[{"Effect":"Allow","Principal":{"Service":"lambda.amazonaws.com"},"Action":"sts:AssumeRole"}]}' >/dev/null
  aws iam attach-role-policy --role-name "$ROLE" \
    --policy-arn arn:aws:iam::aws:policy/service-role/AWSLambdaBasicExecutionRole
  echo "role created, waiting for IAM propagation"
  sleep 10
fi

aws iam put-role-policy --role-name "$ROLE" --policy-name read-sprint-bot-key --policy-document "$(cat <<JSON
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Effect": "Allow",
      "Action": "ssm:GetParameters",
      "Resource": ["${PARAM_ARN}APP_ID", "${PARAM_ARN}PRIVATE_KEY"]
    },
    {
      "Effect": "Allow",
      "Action": "kms:Decrypt",
      "Resource": "*",
      "Condition": {"StringEquals": {"kms:ViaService": "ssm.${REGION}.amazonaws.com"}}
    }
  ]
}
JSON
)"

ZIP=$(mktemp -d)/function.zip
(cd "$DIR" && zip -q "$ZIP" index.mjs)

if aws lambda get-function --function-name "$FUNCTION" >/dev/null 2>&1; then
  aws lambda update-function-code --function-name "$FUNCTION" --zip-file "fileb://$ZIP" >/dev/null
  aws lambda wait function-updated-v2 --function-name "$FUNCTION"
  aws lambda update-function-configuration --function-name "$FUNCTION" --memory-size 256 --timeout 20 >/dev/null
else
  aws lambda create-function --function-name "$FUNCTION" \
    --runtime nodejs24.x --handler index.handler --architectures arm64 \
    --memory-size 256 --timeout 20 \
    --role "arn:aws:iam::${ACCOUNT}:role/${ROLE}" \
    --description "Sprint schedule -> ASSU_BE workflow_dispatch via GitHub App assu-sprint-bot (#782)" \
    --zip-file "fileb://$ZIP" >/dev/null
fi
aws lambda wait function-updated-v2 --function-name "$FUNCTION"

LOG_GROUP="/aws/lambda/${FUNCTION}"
aws logs create-log-group --log-group-name "$LOG_GROUP" >/dev/null 2>&1 || true
aws logs put-retention-policy --log-group-name "$LOG_GROUP" --retention-in-days 90

FUNCTION_ARN=$(aws lambda get-function --function-name "$FUNCTION" --query Configuration.FunctionArn --output text)

route() {
  local rule=$1 input=$2
  local rule_arn
  rule_arn=$(aws events describe-rule --name "$rule" --query Arn --output text)
  local sid="events-${rule}" err
  if ! err=$(aws lambda add-permission --function-name "$FUNCTION" --statement-id "$sid" \
    --action lambda:InvokeFunction --principal events.amazonaws.com \
    --source-arn "$rule_arn" --source-account "$ACCOUNT" 2>&1 >/dev/null); then
    if [[ "$err" != *ResourceConflictException* ]]; then
      echo "$err" >&2
      exit 1
    fi
  fi
  aws lambda get-policy --function-name "$FUNCTION" --query Policy --output text \
    | python3 -c '
import json, sys
sid, rule_arn, account = sys.argv[1:]
stmt = next((s for s in json.load(sys.stdin)["Statement"] if s["Sid"] == sid), None)
ok = stmt is not None \
  and stmt["Principal"] == {"Service": "events.amazonaws.com"} \
  and stmt["Action"] == "lambda:InvokeFunction" \
  and stmt["Condition"]["ArnLike"]["AWS:SourceArn"] == rule_arn \
  and stmt["Condition"]["StringEquals"]["AWS:SourceAccount"] == account
sys.exit(0 if ok else f"invoke permission {sid} does not match {rule_arn}")
' "$sid" "$rule_arn" "$ACCOUNT"

  local targets result
  targets=$(python3 -c 'import json,sys; print(json.dumps([{"Id":"github","Arn":sys.argv[1],"Input":sys.argv[2]}]))' "$FUNCTION_ARN" "$input")
  result=$(aws events put-targets --rule "$rule" --targets "$targets" --output json)
  if [[ "$(python3 -c 'import json,sys; print(json.load(sys.stdin)["FailedEntryCount"])' <<<"$result")" != 0 ]]; then
    echo "$result" >&2
    exit 1
  fi
  aws events list-targets-by-rule --rule "$rule" --output json \
    | python3 -c '
import json, sys
rule, arn, expected = sys.argv[1:]
targets = json.load(sys.stdin)["Targets"]
ok = len(targets) == 1 and targets[0]["Arn"] == arn and json.loads(targets[0]["Input"]) == json.loads(expected)
sys.exit(0 if ok else f"{rule} targets mismatch: {targets}")
' "$rule" "$FUNCTION_ARN" "$input"
  echo "$rule -> $FUNCTION_ARN $input"
}

route sprint-closing '{"workflow":"sprint-closing.yml","ref":"develop","inputs":{"mode":"closing","once":"true"}}'
route sprint-rollover '{"workflow":"sprint-rollover.yml","ref":"develop","inputs":{"once":"true"}}'

NOTIFY_FUNCTION=assu-sprint-alarm-notify
NOTIFY_ROLE=assu-sprint-alarm-notify-lambda
TOPIC=assu-sprint-dispatch-alarm
WEBHOOK_PARAM=/assu/shared/discord/SPRINT_DISCORD_WEBHOOK_URL

if ! aws ssm get-parameter --name "$WEBHOOK_PARAM" --query Parameter.Name --output text >/dev/null 2>&1; then
  echo "Parameter Store ${WEBHOOK_PARAM}가 없습니다. README의 '실패 알람' 절을 보고 먼저 만드세요." >&2
  exit 1
fi

if ! aws iam get-role --role-name "$NOTIFY_ROLE" >/dev/null 2>&1; then
  aws iam create-role --role-name "$NOTIFY_ROLE" \
    --description "Sprint dispatch alarm -> Discord sprint channel (#799)" \
    --assume-role-policy-document '{"Version":"2012-10-17","Statement":[{"Effect":"Allow","Principal":{"Service":"lambda.amazonaws.com"},"Action":"sts:AssumeRole"}]}' >/dev/null
  aws iam attach-role-policy --role-name "$NOTIFY_ROLE" \
    --policy-arn arn:aws:iam::aws:policy/service-role/AWSLambdaBasicExecutionRole
  echo "notify role created, waiting for IAM propagation"
  sleep 10
fi

aws iam put-role-policy --role-name "$NOTIFY_ROLE" --policy-name read-sprint-webhook --policy-document "$(cat <<JSON
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Effect": "Allow",
      "Action": "ssm:GetParameter",
      "Resource": "arn:aws:ssm:${REGION}:${ACCOUNT}:parameter${WEBHOOK_PARAM}"
    },
    {
      "Effect": "Allow",
      "Action": "kms:Decrypt",
      "Resource": "*",
      "Condition": {"StringEquals": {"kms:ViaService": "ssm.${REGION}.amazonaws.com"}}
    }
  ]
}
JSON
)"

NOTIFY_ZIP=$(mktemp -d)/notify.zip
(cd "$DIR" && zip -q "$NOTIFY_ZIP" alarm-notify.mjs)

if aws lambda get-function --function-name "$NOTIFY_FUNCTION" >/dev/null 2>&1; then
  aws lambda update-function-code --function-name "$NOTIFY_FUNCTION" --zip-file "fileb://$NOTIFY_ZIP" >/dev/null
else
  aws lambda create-function --function-name "$NOTIFY_FUNCTION" \
    --runtime nodejs24.x --handler alarm-notify.handler --architectures arm64 \
    --memory-size 128 --timeout 10 \
    --role "arn:aws:iam::${ACCOUNT}:role/${NOTIFY_ROLE}" \
    --description "Sprint dispatch alarm -> Discord sprint channel (#799)" \
    --zip-file "fileb://$NOTIFY_ZIP" >/dev/null
fi
aws lambda wait function-updated-v2 --function-name "$NOTIFY_FUNCTION"

NOTIFY_LOG_GROUP="/aws/lambda/${NOTIFY_FUNCTION}"
aws logs create-log-group --log-group-name "$NOTIFY_LOG_GROUP" >/dev/null 2>&1 || true
aws logs put-retention-policy --log-group-name "$NOTIFY_LOG_GROUP" --retention-in-days 90

NOTIFY_ARN=$(aws lambda get-function --function-name "$NOTIFY_FUNCTION" --query Configuration.FunctionArn --output text)
TOPIC_ARN=$(aws sns create-topic --name "$TOPIC" --query TopicArn --output text)

if ! err=$(aws lambda add-permission --function-name "$NOTIFY_FUNCTION" --statement-id sns-alarm \
  --action lambda:InvokeFunction --principal sns.amazonaws.com \
  --source-arn "$TOPIC_ARN" --source-account "$ACCOUNT" 2>&1 >/dev/null); then
  if [[ "$err" != *ResourceConflictException* ]]; then
    echo "$err" >&2
    exit 1
  fi
fi
aws sns subscribe --topic-arn "$TOPIC_ARN" --protocol lambda --notification-endpoint "$NOTIFY_ARN" >/dev/null

alarm() {
  local name=$1 namespace=$2 metric=$3 dimension=$4 description=$5
  aws cloudwatch put-metric-alarm --alarm-name "$name" --alarm-description "$description" \
    --namespace "$namespace" --metric-name "$metric" --dimensions "$dimension" \
    --statistic Sum --period 300 --evaluation-periods 1 --threshold 1 \
    --comparison-operator GreaterThanOrEqualToThreshold --treat-missing-data notBreaching \
    --alarm-actions "$TOPIC_ARN"
  echo "alarm $name -> $TOPIC_ARN"
}

alarm sprint-dispatch-lambda-errors AWS/Lambda Errors "Name=FunctionName,Value=${FUNCTION}" \
  "Lambda ${FUNCTION}가 GitHub workflow_dispatch 호출에 실패했습니다."
alarm sprint-closing-failed-invocations AWS/Events FailedInvocations "Name=RuleName,Value=sprint-closing" \
  "EventBridge 규칙 sprint-closing(화 10:07 KST)이 Lambda를 호출하지 못했습니다."
alarm sprint-rollover-failed-invocations AWS/Events FailedInvocations "Name=RuleName,Value=sprint-rollover" \
  "EventBridge 규칙 sprint-rollover(수 00:07 KST)가 Lambda를 호출하지 못했습니다."
