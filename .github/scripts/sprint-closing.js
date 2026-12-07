const OWNER = 'ASSU-dev';
const REPO = 'ASSU_BE';
const PROJECT_NUMBER = 3;
const SPRINT_FIELD = '스프린트';
const STATUS_FIELD = 'Status';
const DONE_STATUS = 'Done';
const BASE_BRANCH = 'main';
const HEAD_BRANCH = 'develop';
const DEPLOY_LABEL = '🚀 deploy';
const DAY_MS = 24 * 60 * 60 * 1000;
const KST_OFFSET_MS = 9 * 60 * 60 * 1000;
const DISCORD_LIMIT = 1900;
const DONE_LIMIT = 15;
const SUPPRESS_EMBEDS = 1 << 2;
const EMBED_LIMIT = 4000;
const COLOR_DONE = 0x22c55e;
const COLOR_PENDING = 0xf59e0b;

const PROJECT_QUERY = `
  query($org: String!, $number: Int!, $field: String!, $after: String) {
    organization(login: $org) {
      projectV2(number: $number) {
        url
        field(name: $field) {
          ... on ProjectV2IterationField {
            configuration { iterations { title startDate duration } }
          }
        }
        items(first: 100, after: $after) {
          pageInfo { hasNextPage endCursor }
          nodes {
            content {
              ... on Issue { number title url assignees(first: 5) { nodes { login } } }
              ... on PullRequest { number title url assignees(first: 5) { nodes { login } } }
              ... on DraftIssue { title }
            }
            sprint: fieldValueByName(name: "${SPRINT_FIELD}") {
              ... on ProjectV2ItemFieldIterationValue { startDate }
            }
            status: fieldValueByName(name: "${STATUS_FIELD}") {
              ... on ProjectV2ItemFieldSingleSelectValue { name }
            }
          }
        }
      }
    }
  }
`;

const toDate = (iso) => new Date(`${iso}T00:00:00Z`);
const toIso = (date) => date.toISOString().slice(0, 10);
const addDays = (iso, days) => toIso(new Date(toDate(iso).getTime() + days * DAY_MS));
const cardLine = ({ content }) =>
  content?.number ? `- #${content.number} ${content.title}` : `- ${content?.title ?? '(제목 없음)'}`;

const cleanTitle = (title) => (title ?? '(제목 없음)').replace(/^\[[^\]]*\]\s*/, '');
const cardRef = ({ content }) => (content?.url ? `[#${content.number}](${content.url}) ` : '');
const assigneeLogins = ({ content }) => (content?.assignees?.nodes ?? []).map((node) => node.login);
const displayName = (members, login) => members[login]?.name ?? login;
const assigneeNames = (members, item) => assigneeLogins(item).map((login) => displayName(members, login)).join(', ');
const assigneeMentions = (members, item) =>
  assigneeLogins(item)
    .map((login) => (members[login]?.discordId ? `<@${members[login].discordId}>` : displayName(members, login)))
    .join(' ');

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

async function loadSprint(github, todayIso) {
  let after = null;
  let project = null;
  const items = [];
  do {
    const { organization } = await github.graphql(PROJECT_QUERY, {
      org: OWNER,
      number: PROJECT_NUMBER,
      field: SPRINT_FIELD,
      after,
    });
    project = organization.projectV2;
    items.push(...project.items.nodes);
    after = project.items.pageInfo.hasNextPage ? project.items.pageInfo.endCursor : null;
  } while (after);

  const sprint = (project.field?.configuration.iterations ?? []).find(
    (it) => it.startDate <= todayIso && todayIso < addDays(it.startDate, it.duration),
  );
  if (!sprint) {
    return { projectUrl: project.url, sprint: null, done: [], notDone: [] };
  }
  const cards = items.filter((item) => item.sprint?.startDate === sprint.startDate);
  return {
    projectUrl: project.url,
    sprint: { ...sprint, endDate: addDays(sprint.startDate, sprint.duration - 1) },
    done: cards.filter((item) => item.status?.name === DONE_STATUS),
    notDone: cards.filter((item) => item.status?.name !== DONE_STATUS),
  };
}

async function nextVersion(github) {
  const tags = await github.paginate(github.rest.repos.listTags, { owner: OWNER, repo: REPO, per_page: 100 });
  const numbers = tags
    .map((tag) => /^v\.(\d+)$/.exec(tag.name))
    .filter(Boolean)
    .map((match) => Number(match[1]));
  if (numbers.length === 0) {
    throw new Error('기준이 될 v.N 태그가 없습니다.');
  }
  return `v.${Math.max(...numbers) + 1}`;
}

function buildBody({ sprint, done, notDone, projectUrl, aheadBy }) {
  const sprintLine = sprint
    ? `${sprint.title} (${sprint.startDate} ~ ${sprint.endDate})`
    : '현재 진행 중인 스프린트 없음';
  return [
    '## 📝작업 내용',
    `> ${sprintLine} 종료 배포. develop → main (커밋 ${aheadBy}개)`,
    '',
    `### ✅ 완료 (${done.length})`,
    done.length ? done.map(cardLine).join('\n') : '- 없음',
    '',
    `### ⏳ 미완료 (${notDone.length})`,
    notDone.length
      ? `${notDone.map(cardLine).join('\n')}\n\n> develop에 머지된 미완료 작업은 feature flag로 끄거나, 협의 후 배포를 미룹니다.`
      : '- 없음',
    '',
    '## 비고',
    `- [스프린트 보드](${projectUrl})`,
    '- 머지 후 prod 배포가 끝나면 Release와 릴리스 노트가 자동 생성됩니다.',
    '- 이 PR은 sprint-closing 워크플로가 생성·갱신합니다.',
  ].join('\n');
}

const shortDate = (iso) => iso.slice(5).replace('-', '/');
const byNumber = (a, b) => (a.content?.number ?? 0) - (b.content?.number ?? 0);
const plainRef = ({ content }) => (content?.number ? `#${content.number} ` : '');
const discordCard = (item, suffix, ref = cardRef) =>
  `- ${ref(item)}${cleanTitle(item.content?.title)}${suffix ? ` · ${suffix}` : ''}`;

function groupByAssignee(members, items) {
  const groups = new Map();
  for (const item of [...items].sort(byNumber)) {
    const key = assigneeNames(members, item) || '담당자 없음';
    groups.set(key, [...(groups.get(key) ?? []), item]);
  }
  return [...groups.entries()].sort((a, b) => b[1].length - a[1].length);
}

function doneLines(members, done, layout, limit, ref = plainRef) {
  if (layout === 'assignee') {
    let shown = 0;
    const lines = [];
    for (const [name, items] of groupByAssignee(members, done)) {
      const visible = items.slice(0, Math.max(limit - shown, 0));
      if (visible.length === 0) break;
      shown += visible.length;
      if (items.length === 1) {
        lines.push(`**${name}** · ${ref(visible[0])}${cleanTitle(visible[0].content?.title)}`);
      } else {
        lines.push(`**${name}** (${items.length})`, ...visible.map((item) => discordCard(item, '', ref)));
      }
    }
    return { lines, hidden: done.length - shown };
  }
  const visible = [...done].sort(byNumber).slice(0, limit);
  return {
    lines: visible.map((item) => discordCard(item, assigneeNames(members, item), ref)),
    hidden: done.length - visible.length,
  };
}

function buildDiscordMessage({ sprint, done, notDone, pr, version, aheadBy, members, layout }) {
  const lines = [
    sprint
      ? `## 🏁 ${sprint.title} 종료 · ${shortDate(sprint.startDate)} ~ ${shortDate(sprint.endDate)}`
      : '## 🏁 스프린트 종료일',
    pr
      ? `**배포 PR** [Deploy ${version}](${pr.html_url}) · 커밋 ${aheadBy}개`
      : 'develop과 main이 같아 배포 PR을 만들지 않았습니다.',
    `✅ 완료 **${done.length}** · ⏳ 미완료 **${notDone.length}**`,
  ];
  if (notDone.length) {
    lines.push(
      '',
      '**⏳ 미완료** — flag로 끄거나 배포 미루기 협의',
      ...[...notDone].sort(byNumber).map((item) => discordCard(item, assigneeMentions(members, item))),
    );
  }
  const head = lines.join('\n');
  if (!done.length) {
    return head.length > DISCORD_LIMIT ? `${head.slice(0, DISCORD_LIMIT)}\n…` : head;
  }
  for (let limit = Math.min(DONE_LIMIT, done.length); limit >= 0; limit -= 1) {
    const { lines: rendered, hidden } = doneLines(members, done, layout, limit);
    const message = [head, '', '**✅ 완료**', ...rendered, ...(hidden > 0 ? [`외 ${hidden}건`] : [])].join('\n');
    if (message.length <= DISCORD_LIMIT) {
      return message;
    }
  }
  return `${head.slice(0, DISCORD_LIMIT)}\n…`;
}

function buildDiscordEmbed({ sprint, done, notDone, pr, version, aheadBy, members, layout, projectUrl }) {
  const pending = [...notDone].sort(byNumber);
  const head = pending.length
    ? ['**⏳ 미완료** — flag로 끄거나 배포 미루기 협의', ...pending.map((item) => discordCard(item, assigneeNames(members, item)))]
    : ['**⏳ 미완료** 없음'];
  const footer = `[스프린트 보드](${projectUrl})`;
  let description = [...head, '', footer].join('\n');
  for (let limit = Math.min(DONE_LIMIT, done.length); limit >= 0 && done.length; limit -= 1) {
    const { lines: rendered, hidden } = doneLines(members, done, layout, limit, cardRef);
    description = [...head, '', '**✅ 완료**', ...rendered, ...(hidden > 0 ? [`외 ${hidden}건`] : []), '', footer].join('\n');
    if (description.length <= EMBED_LIMIT) break;
  }
  const mentionIds = [...new Set(pending.flatMap(assigneeLogins))].map((login) => members[login]?.discordId).filter(Boolean);
  return {
    content: mentionIds.length ? `미완료 담당 ${mentionIds.map((id) => `<@${id}>`).join(' ')}` : undefined,
    embeds: [
      {
        title: sprint
          ? `🏁 ${sprint.title} 종료 · ${shortDate(sprint.startDate)} ~ ${shortDate(sprint.endDate)}`
          : '🏁 스프린트 종료일',
        url: pr?.html_url,
        color: pending.length ? COLOR_PENDING : COLOR_DONE,
        fields: [
          { name: '배포 PR', value: pr ? `[Deploy ${version}](${pr.html_url})` : '없음 (develop = main)', inline: true },
          { name: '커밋', value: `${aheadBy}개`, inline: true },
          { name: '완료 / 미완료', value: `${done.length} / ${notDone.length}`, inline: true },
        ],
        description: description.slice(0, EMBED_LIMIT),
      },
    ],
  };
}

async function upsertDeployPr(github, { version, body }) {
  const title = `[Deploy] ${version}`;
  const { data: open } = await github.rest.pulls.list({
    owner: OWNER,
    repo: REPO,
    state: 'open',
    base: BASE_BRANCH,
    head: `${OWNER}:${HEAD_BRANCH}`,
  });
  const pr = open[0]
    ? (await github.rest.pulls.update({ owner: OWNER, repo: REPO, pull_number: open[0].number, title, body })).data
    : (await github.rest.pulls.create({ owner: OWNER, repo: REPO, base: BASE_BRANCH, head: HEAD_BRANCH, title, body })).data;
  await github.rest.issues.addLabels({ owner: OWNER, repo: REPO, issue_number: pr.number, labels: [DEPLOY_LABEL] });
  return { pr, updated: Boolean(open[0]) };
}

async function notifyDiscord(core, webhookUrl, payload, muteMentions) {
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
    core.warning(`Discord 알림 실패: ${response.status}`);
  }
}

module.exports = async ({
  github,
  core,
  dryRun = false,
  notifyOnly = false,
  muteMentions = false,
  layout = 'number',
  style = 'text',
  today,
  webhookUrl,
  membersJson,
}) => {
  const todayIso = today ?? toIso(new Date(Date.now() + KST_OFFSET_MS));
  const members = parseMembers(core, membersJson);
  const { sprint, done, notDone, projectUrl } = await loadSprint(github, todayIso);
  core.info(`기준일 ${todayIso} → ${sprint ? sprint.title : '진행 중인 스프린트 없음'}, 완료 ${done.length} / 미완료 ${notDone.length}`);

  const { data: compare } = await github.rest.repos.compareCommits({
    owner: OWNER,
    repo: REPO,
    base: BASE_BRANCH,
    head: HEAD_BRANCH,
  });
  const aheadBy = compare.ahead_by;
  const version = await nextVersion(github);
  const body = buildBody({ sprint, done, notDone, projectUrl, aheadBy });
  core.info(`develop이 main보다 ${aheadBy}개 앞섬, 다음 버전 ${version}`);
  const payload = (pr) =>
    style === 'embed'
      ? buildDiscordEmbed({ sprint, done, notDone, pr, version, aheadBy, members, layout, projectUrl })
      : { content: buildDiscordMessage({ sprint, done, notDone, pr, version, aheadBy, members, layout }), flags: SUPPRESS_EMBEDS };

  if (dryRun) {
    core.info(`dry run: PR·Discord 없이 결과만 출력합니다.\n\n[Deploy] ${version}\n${body}`);
    core.info(`\nDiscord:\n${JSON.stringify(payload(aheadBy > 0 ? { html_url: 'https://example.com/pr' } : null), null, 2)}`);
    return;
  }

  let pr = null;
  if (notifyOnly) {
    const { data: open } = await github.rest.pulls.list({
      owner: OWNER,
      repo: REPO,
      state: 'open',
      base: BASE_BRANCH,
      head: `${OWNER}:${HEAD_BRANCH}`,
    });
    pr = open[0] ?? null;
    core.info(`notify only: PR을 건드리지 않고 알림만 보냅니다 (${pr ? pr.html_url : '열린 배포 PR 없음'}).`);
  } else if (aheadBy > 0) {
    const result = await upsertDeployPr(github, { version, body });
    pr = result.pr;
    core.info(`${result.updated ? '갱신' : '생성'}: ${pr.html_url}`);
  }
  await notifyDiscord(core, webhookUrl, payload(pr), muteMentions);
};
