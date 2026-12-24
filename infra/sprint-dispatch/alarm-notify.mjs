import { SSMClient, GetParameterCommand } from '@aws-sdk/client-ssm';

const WEBHOOK_PARAM = '/assu/shared/discord/SPRINT_DISCORD_WEBHOOK_URL';
const ACTIONS = 'https://github.com/ASSU-dev/ASSU_BE/actions/workflows';
const RED = 0xe5534b;

const WORKFLOWS = {
  closing: { label: 'Sprint Closing', url: `${ACTIONS}/sprint-closing.yml` },
  rollover: { label: 'Sprint Rollover', url: `${ACTIONS}/sprint-rollover.yml` },
};

const ALARMS = {
  'sprint-dispatch-lambda-errors': {
    what: 'Lambda가 GitHub에 **마감·전환 알림** 워크플로 실행을 요청하지 못했어요.',
    workflows: ['closing', 'rollover'],
  },
  'sprint-closing-failed-invocations': {
    what: 'EventBridge가 **마감 알림(화 10:07)** Lambda를 부르지 못했어요.',
    workflows: ['closing'],
  },
  'sprint-rollover-failed-invocations': {
    what: 'EventBridge가 **전환 알림(수 00:07)** Lambda를 부르지 못했어요.',
    workflows: ['rollover'],
  },
};

const ssm = new SSMClient({});
let webhookUrl;

async function loadWebhookUrl() {
  if (!webhookUrl) {
    const { Parameter } = await ssm.send(new GetParameterCommand({ Name: WEBHOOK_PARAM, WithDecryption: true }));
    webhookUrl = Parameter.Value;
  }
  return webhookUrl;
}

export function toEmbed(alarm) {
  const known = ALARMS[alarm.AlarmName] ?? { what: alarm.AlarmDescription, workflows: ['closing', 'rollover'] };
  const links = known.workflows.map((key) => `[${WORKFLOWS[key].label}](${WORKFLOWS[key].url})`).join(' · ');
  return {
    title: '🚨 스프린트 예약 호출 실패',
    description: `${known.what}\n\u200b`,
    color: RED,
    fields: [
      { name: '✅ 확인할 것', value: `1. ${links}에서 방금 실행 기록 보기\n2. 없으면 **Run workflow**로 수동 실행 (once 체크)` },
    ],
    footer: { text: alarm.AlarmName },
    timestamp: alarm.StateChangeTime,
  };
}

export async function handler(event) {
  const alarms = (event?.Records ?? [])
    .map((record) => JSON.parse(record.Sns.Message))
    .filter((alarm) => alarm.NewStateValue === 'ALARM');
  if (alarms.length === 0) return { sent: 0 };

  const url = await loadWebhookUrl();
  const res = await fetch(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ embeds: alarms.map(toEmbed), allowed_mentions: { parse: [] } }),
  });
  if (!res.ok) throw new Error(`Discord 알림 실패: ${res.status} ${await res.text()}`);
  console.log(JSON.stringify({ sent: alarms.map((a) => `${a.AlarmName}:${a.NewStateValue}`) }));
  return { sent: alarms.length };
}
