const {
  OWNER,
  REPO,
  assigneeLogins,
  shortDate,
  byNumber,
  discordCard,
  listSection,
  parseMembers,
  notifyDiscord,
  skipIfRecentlySucceeded,
} = require('./sprint-discord.js');

const PROJECT_NUMBER = 3;
const SPRINT_FIELD = '스프린트';
const STATUS_FIELD = 'Status';
const DONE_STATUS = 'Done';
const BASE_BRANCH = 'main';
const HEAD_BRANCH = 'develop';
const DEPLOY_LABEL = '🚀 deploy';
const DAY_MS = 24 * 60 * 60 * 1000;
const KST_OFFSET_MS = 9 * 60 * 60 * 1000;
const DONE_LIMIT = 20;
const UNTRIAGED_LIMIT = 20;
const EMBED_LIMIT = 4000;
const WORKFLOW_FILE = 'sprint-closing.yml';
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
              ... on Issue { number title url state repository { name } assignees(first: 5) { nodes { login } } }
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
const kstToday = () => toIso(new Date(Date.now() + KST_OFFSET_MS));
const SPRINT_END_WEEKDAY = 2;
const lastSprintEnd = (iso) => addDays(iso, -((toDate(iso).getUTCDay() - SPRINT_END_WEEKDAY + 7) % 7));
const cardLine = ({ content }) =>
  content?.number ? `- #${content.number} ${content.title}` : `- ${content?.title ?? '(제목 없음)'}`;

async function loadSprint(github, anchorIso) {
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

  const boardIssues = items.filter((item) => item.content?.repository?.name === REPO);
  const boardIssueNumbers = new Set(boardIssues.map((item) => item.content.number));
  const backlogCount = boardIssues.filter((item) => item.content.state === 'OPEN' && !item.sprint?.startDate).length;
  const sprint = (project.field?.configuration.iterations ?? []).find(
    (it) => it.startDate <= anchorIso && anchorIso < addDays(it.startDate, it.duration),
  );
  const base = { projectUrl: project.url, boardIssueNumbers, backlogCount };
  if (!sprint) {
    return { ...base, sprint: null, done: [], notDone: [] };
  }
  const cards = items.filter((item) => item.sprint?.startDate === sprint.startDate);
  return {
    ...base,
    sprint: { ...sprint, endDate: addDays(sprint.startDate, sprint.duration - 1) },
    done: cards.filter((item) => item.status?.name === DONE_STATUS),
    notDone: cards.filter((item) => item.status?.name !== DONE_STATUS),
  };
}

async function loadUntriaged(github, boardIssueNumbers) {
  const issues = await github.paginate(github.rest.issues.listForRepo, {
    owner: OWNER,
    repo: REPO,
    state: 'open',
    sort: 'created',
    direction: 'asc',
    per_page: 100,
  });
  return issues
    .filter((issue) => !issue.pull_request && !boardIssueNumbers.has(issue.number))
    .map((issue) => ({
      content: {
        number: issue.number,
        title: issue.title,
        url: issue.html_url,
        assignees: { nodes: issue.assignees.map(({ login }) => ({ login })) },
      },
    }));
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

async function findOpenDeployPr(github) {
  const { data } = await github.rest.pulls.list({
    owner: OWNER,
    repo: REPO,
    state: 'open',
    base: BASE_BRANCH,
    head: `${OWNER}:${HEAD_BRANCH}`,
  });
  return data[0] ?? null;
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
    '- 이 PR은 sprint-closing 워크플로가 생성하고, develop에 push될 때마다 본문을 갱신합니다.',
  ].join('\n');
}

const deployLabel = (pr) => (pr.title ?? '').replace(/^\[Deploy\]\s*/, 'Deploy ');

function buildDescription({ done, notDone, untriaged, backlogCount, members, projectUrl }) {
  const pendingNote = 'flag로 끄거나 배포 미루기 협의';
  const head = notDone.length
    ? [`**⏳ 미완료** — ${pendingNote}`, ...[...notDone].sort(byNumber).map((item) => discordCard(members, item))]
    : ['**⏳ 미완료** 없음'];
  const board = `[스프린트 보드](${projectUrl})`;
  const footer = ['', backlogCount > 0 ? `🗂 백로그 ${backlogCount}건 (스프린트 미지정) · ${board}` : board];
  const sortedDone = [...done].sort(byNumber);
  const render = (doneLimit, untriagedLimit) =>
    [
      ...head,
      ...listSection('**✅ 완료**', sortedDone, doneLimit, (item) => discordCard(members, item)),
      ...listSection(
        `**📥 미분류 ${untriaged.length}건** — 담당자·스프린트 정하기`,
        untriaged,
        untriagedLimit,
        (item) => discordCard(members, item, '담당자 없음'),
      ),
      ...footer,
    ].join('\n');

  let doneLimit = Math.min(DONE_LIMIT, sortedDone.length);
  let untriagedLimit = Math.min(UNTRIAGED_LIMIT, untriaged.length);
  let description = render(doneLimit, untriagedLimit);
  while (description.length > EMBED_LIMIT && (doneLimit > 0 || untriagedLimit > 0)) {
    if (untriagedLimit > 0) {
      untriagedLimit -= 1;
    } else {
      doneLimit -= 1;
    }
    description = render(doneLimit, untriagedLimit);
  }
  return description.slice(0, EMBED_LIMIT);
}

function deployField({ pr, aheadBy }) {
  if (pr) {
    return { name: '배포 PR', value: `[${deployLabel(pr)}](${pr.html_url})`, inline: true };
  }
  return { name: '배포 PR', value: aheadBy > 0 ? '없음' : '없음 (develop = main)', inline: true };
}

function buildDiscordPayload({ sprint, done, notDone, untriaged, backlogCount, pr, aheadBy, members, projectUrl }) {
  const mentionIds = [...new Set(notDone.flatMap(assigneeLogins))]
    .map((login) => members[login]?.discordId)
    .filter(Boolean);
  return {
    content: mentionIds.length ? `미완료 담당 ${mentionIds.map((id) => `<@${id}>`).join(' ')}` : undefined,
    embeds: [
      {
        title: sprint
          ? `🏁 ${sprint.title} 종료 · ${shortDate(sprint.startDate)} ~ ${shortDate(sprint.endDate)}`
          : '🏁 스프린트 종료',
        url: pr?.html_url,
        color: notDone.length ? COLOR_PENDING : COLOR_DONE,
        description: buildDescription({ done, notDone, untriaged, backlogCount, members, projectUrl }),
        fields: [
          deployField({ pr, aheadBy }),
          { name: '커밋', value: `${aheadBy}개`, inline: true },
          {
            name: '완료 / 미완료 / 미분류',
            value: `${done.length} / ${notDone.length} / ${untriaged.length}`,
            inline: true,
          },
        ],
      },
    ],
  };
}

async function upsertDeployPr(github, { version, body }) {
  const open = await findOpenDeployPr(github);
  const title = `[Deploy] ${version}`;
  const pr = open
    ? (await github.rest.pulls.update({ owner: OWNER, repo: REPO, pull_number: open.number, body })).data
    : (await github.rest.pulls.create({ owner: OWNER, repo: REPO, base: BASE_BRANCH, head: HEAD_BRANCH, title, body })).data;
  await github.rest.issues.addLabels({ owner: OWNER, repo: REPO, issue_number: pr.number, labels: [DEPLOY_LABEL] });
  return { pr, updated: Boolean(open) };
}

async function loadState(github, today) {
  const anchorIso = lastSprintEnd(today ?? kstToday());
  const sprintState = await loadSprint(github, anchorIso);
  const untriaged = await loadUntriaged(github, sprintState.boardIssueNumbers);
  const { data: compare } = await github.rest.repos.compareCommits({
    owner: OWNER,
    repo: REPO,
    base: BASE_BRANCH,
    head: HEAD_BRANCH,
  });
  const aheadBy = compare.ahead_by;
  return { anchorIso, ...sprintState, untriaged, aheadBy, body: buildBody({ ...sprintState, aheadBy }) };
}

async function refreshBody({ github, core, dryRun, today }) {
  const open = await findOpenDeployPr(github);
  if (!open) {
    core.info('열린 배포 PR이 없어 갱신하지 않습니다.');
    return;
  }
  const { body, done, notDone } = await loadState(github, today);
  if (dryRun) {
    core.info(`dry run: ${open.html_url} 본문 미리보기\n\n${body}`);
    return;
  }
  await github.rest.pulls.update({ owner: OWNER, repo: REPO, pull_number: open.number, body });
  core.info(`본문 갱신: ${open.html_url} (완료 ${done.length} / 미완료 ${notDone.length})`);
}

module.exports = async ({
  github,
  core,
  mode = 'closing',
  dryRun = false,
  notifyOnly = false,
  muteMentions = false,
  once = false,
  runId,
  today,
  webhookUrl,
  membersJson,
}) => {
  if (once && (await skipIfRecentlySucceeded({ github, core, workflowFile: WORKFLOW_FILE, runName: `Sprint Closing · ${mode}`, runId }))) {
    return;
  }

  if (mode === 'refresh') {
    await refreshBody({ github, core, dryRun, today });
    return;
  }

  const members = parseMembers(core, membersJson);
  const state = await loadState(github, today);
  const { sprint, done, notDone, untriaged, backlogCount, aheadBy, body, projectUrl } = state;
  core.info(
    `[${mode}] 기준 ${state.anchorIso} → ${sprint ? sprint.title : '스프린트 없음'}, 완료 ${done.length} / 미완료 ${notDone.length} / 미분류 ${untriaged.length} / 백로그 ${backlogCount}`,
  );
  const payload = (pr) =>
    buildDiscordPayload({ sprint, done, notDone, untriaged, backlogCount, pr, aheadBy, members, projectUrl });

  if (dryRun) {
    const version = await nextVersion(github);
    core.info(`dry run: PR·Discord 없이 결과만 출력합니다.\n\n[Deploy] ${version}\n${body}`);
    const preview = aheadBy > 0 ? { title: `[Deploy] ${version}`, html_url: 'https://example.com/pr' } : null;
    core.info(`\nDiscord:\n${JSON.stringify(payload(preview), null, 2)}`);
    return;
  }

  let pr = await findOpenDeployPr(github);
  if (notifyOnly) {
    core.info(`notify only: PR을 건드리지 않고 알림만 보냅니다 (${pr ? pr.html_url : '배포 PR 없음'}).`);
  } else if (pr) {
    pr = (await github.rest.pulls.update({ owner: OWNER, repo: REPO, pull_number: pr.number, body })).data;
    core.info(`갱신: ${pr.html_url}`);
  } else if (aheadBy > 0) {
    const result = await upsertDeployPr(github, { version: await nextVersion(github), body });
    pr = result.pr;
    core.info(`${result.updated ? '갱신' : '생성'}: ${pr.html_url}`);
  }
  await notifyDiscord(core, webhookUrl, payload(pr), muteMentions);
};
