#!/usr/bin/env bash
set -euo pipefail

PROFILE="${AWS_PROFILE:-assu-admin}"
REGION=ap-northeast-2
FUNCTION=assu-aiops-dispatch
ROLE=assu-aiops-dispatch-lambda
PARAM_PREFIX=/assu/shared/github/AIOPS_DISPATCH_
RESERVED_CONCURRENCY=2
DIR="$(cd "$(dirname "$0")" && pwd)"

aws() { command aws --profile "$PROFILE" --region "$REGION" "$@"; }

ACCOUNT=$(aws sts get-caller-identity --query Account --output text)
PARAM_ARN="arn:aws:ssm:${REGION}:${ACCOUNT}:parameter${PARAM_PREFIX}"

if ! aws iam get-role --role-name "$ROLE" >/dev/null 2>&1; then
  aws iam create-role --role-name "$ROLE" \
    --description "Grafana 5xx alert -> ASSU_BE_ops repository_dispatch (#794)" \
    --assume-role-policy-document '{"Version":"2012-10-17","Statement":[{"Effect":"Allow","Principal":{"Service":"lambda.amazonaws.com"},"Action":"sts:AssumeRole"}]}' >/dev/null
  aws iam attach-role-policy --role-name "$ROLE" \
    --policy-arn arn:aws:iam::aws:policy/service-role/AWSLambdaBasicExecutionRole
  echo "role created, waiting for IAM propagation"
  sleep 10
fi

aws iam put-role-policy --role-name "$ROLE" --policy-name read-aiops-dispatch-key --policy-document "$(cat <<JSON
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Effect": "Allow",
      "Action": "ssm:GetParameters",
      "Resource": ["${PARAM_ARN}CLIENT_ID", "${PARAM_ARN}PRIVATE_KEY", "${PARAM_ARN}HMAC_SECRET"]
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
    --description "Grafana 5xx alert -> ASSU_BE_ops repository_dispatch via GitHub App assu-aiops-dispatch-bot (#794)" \
    --zip-file "fileb://$ZIP" >/dev/null
fi
aws lambda wait function-updated-v2 --function-name "$FUNCTION"
aws lambda put-function-concurrency --function-name "$FUNCTION" \
  --reserved-concurrent-executions "$RESERVED_CONCURRENCY" >/dev/null

LOG_GROUP="/aws/lambda/${FUNCTION}"
aws logs create-log-group --log-group-name "$LOG_GROUP" >/dev/null 2>&1 || true
aws logs put-retention-policy --log-group-name "$LOG_GROUP" --retention-in-days 90

if ! aws lambda get-function-url-config --function-name "$FUNCTION" >/dev/null 2>&1; then
  aws lambda create-function-url-config --function-name "$FUNCTION" --auth-type NONE >/dev/null
fi

allow() {
  local sid=$1 action=$2 condition=$3 err
  if ! err=$(aws lambda add-permission --function-name "$FUNCTION" --statement-id "$sid" \
    --action "$action" --principal '*' "${@:4}" 2>&1 >/dev/null); then
    if [[ "$err" != *ResourceConflictException* ]]; then
      echo "$err" >&2
      exit 1
    fi
  fi
  aws lambda get-policy --function-name "$FUNCTION" --query Policy --output text \
    | python3 -c '
import json, sys
sid, action, condition = sys.argv[1:]
stmt = next((s for s in json.load(sys.stdin)["Statement"] if s["Sid"] == sid), None)
ok = stmt is not None and stmt["Action"] == action and stmt["Principal"] == "*" and json.dumps(stmt.get("Condition", {})).find(condition) >= 0
sys.exit(0 if ok else f"permission {sid} does not match {action} {condition}")
' "$sid" "$action" "$condition"
}

allow function-url-public lambda:InvokeFunctionUrl FunctionUrlAuthType --function-url-auth-type NONE
allow function-url-invoke lambda:InvokeFunction InvokedViaFunctionUrl --invoked-via-function-url

aws lambda get-function-url-config --function-name "$FUNCTION" --query '[AuthType, FunctionUrl]' --output text
