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
              ... on Issue { number title url }
              ... on PullRequest { number title url }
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

function buildDiscordMessage({ sprint, done, notDone, pr, version, aheadBy }) {
  const title = sprint ? `🏁 **${sprint.title} 종료일** (${sprint.startDate} ~ ${sprint.endDate})` : '🏁 **스프린트 종료일**';
  const lines = [title];
  if (pr) {
    lines.push(`배포 PR: [Deploy] ${version} (커밋 ${aheadBy}개) ${pr.html_url}`);
  } else {
    lines.push('develop과 main이 같아 배포 PR을 만들지 않았습니다.');
  }
  lines.push(`완료 ${done.length} / 미완료 ${notDone.length}`);
  if (notDone.length) {
    lines.push('미완료 (flag로 끄거나 배포 미루기 협의):', ...notDone.map(cardLine));
  }
  const message = lines.join('\n');
  return message.length > DISCORD_LIMIT ? `${message.slice(0, DISCORD_LIMIT)}\n…` : message;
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

async function notifyDiscord(core, webhookUrl, content) {
  if (!webhookUrl) {
    core.warning('SPRINT_DISCORD_WEBHOOK_URL이 없어 Discord 알림을 건너뜁니다.');
    return;
  }
  const response = await fetch(webhookUrl, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ content }),
  });
  if (!response.ok) {
    core.warning(`Discord 알림 실패: ${response.status}`);
  }
}

module.exports = async ({ github, core, dryRun = false, today, webhookUrl }) => {
  const todayIso = today ?? toIso(new Date(Date.now() + KST_OFFSET_MS));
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

  if (dryRun) {
    core.info(`dry run: PR·Discord 없이 결과만 출력합니다.\n\n[Deploy] ${version}\n${body}`);
    core.info(`\nDiscord:\n${buildDiscordMessage({ sprint, done, notDone, pr: aheadBy > 0 ? { html_url: '(PR URL)' } : null, version, aheadBy })}`);
    return;
  }

  let pr = null;
  if (aheadBy > 0) {
    const result = await upsertDeployPr(github, { version, body });
    pr = result.pr;
    core.info(`${result.updated ? '갱신' : '생성'}: ${pr.html_url}`);
  }
  await notifyDiscord(core, webhookUrl, buildDiscordMessage({ sprint, done, notDone, pr, version, aheadBy }));
};
