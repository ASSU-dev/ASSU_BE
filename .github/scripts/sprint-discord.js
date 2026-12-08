const OWNER = 'ASSU-dev';
const REPO = 'ASSU_BE';
const ONCE_WINDOW_HOURS = 12;

const cleanTitle = (title) => (title ?? '(제목 없음)').replace(/^\[[^\]]*\]\s*/, '');
const cardRef = ({ content }) => (content?.url ? `[#${content.number}](${content.url}) ` : '');
const assigneeLogins = ({ content }) => (content?.assignees?.nodes ?? []).map((node) => node.login);
const displayName = (members, login) => members[login]?.name ?? login;
const assigneeNames = (members, item) => assigneeLogins(item).map((login) => displayName(members, login)).join(', ');
const shortDate = (iso) => iso.slice(5).replace('-', '/');
const byNumber = (a, b) => (a.content?.number ?? 0) - (b.content?.number ?? 0);

const discordCard = (members, item, fallback = '', suffix = '') => {
  const names = assigneeNames(members, item) || fallback;
  return `- ${cardRef(item)}${cleanTitle(item.content?.title)}${names ? ` / ${names}` : ''}${suffix}`;
};

function listSection(title, items, limit, toLine) {
  if (items.length === 0) {
    return [];
  }
  const hidden = items.length - limit;
  return ['', title, ...items.slice(0, limit).map(toLine), ...(hidden > 0 ? [`외 ${hidden}건`] : [])];
}

function parseMembers(core, json) {
  if (!json) {
    return {};
  }
  try {
    return JSON.parse(json);
  } catch (error) {
    core.warning('SPRINT_MEMBERS JSON을 읽지 못해 GitHub 아이디로 표시합니다.');
    return {};
  }
}

async function notifyDiscord(core, webhookUrl, payload, muteMentions = false) {
  if (!webhookUrl) {
    core.warning('SPRINT_DISCORD_WEBHOOK_URL이 없어 Discord 알림을 건너뜁니다.');
    return;
  }
  const response = await fetch(webhookUrl, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ ...payload, allowed_mentions: { parse: muteMentions ? [] : ['users'] } }),
  });
  if (!response.ok) {
    throw new Error(`Discord 알림 실패: ${response.status} ${await response.text()}`);
  }
}

async function skipIfRecentlySucceeded({ github, core, workflowFile, runName, runId }) {
  const since = new Date(Date.now() - ONCE_WINDOW_HOURS * 60 * 60 * 1000).toISOString();
  const { data } = await github.rest.actions.listWorkflowRuns({
    owner: OWNER,
    repo: REPO,
    workflow_id: workflowFile,
    status: 'success',
    created: `>=${since}`,
    per_page: 50,
  });
  const previous = data.workflow_runs.find((run) => run.id !== runId && run.display_title === runName);
  if (previous) {
    core.info(`once: ${ONCE_WINDOW_HOURS}시간 안에 "${runName}" 실행이 이미 성공해 건너뜁니다 (${previous.html_url}).`);
  }
  return Boolean(previous);
}

module.exports = {
  OWNER,
  REPO,
  cleanTitle,
  assigneeLogins,
  shortDate,
  byNumber,
  discordCard,
  listSection,
  parseMembers,
  notifyDiscord,
  skipIfRecentlySucceeded,
};
