const {
  OWNER: ORG,
  REPO,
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
const FIRST_SPRINT_START = '2026-12-01';
const CADENCE_START = '2026-12-09';
const CADENCE_FIRST_NUMBER = 2;
const SPRINT_DAYS = 7;
const BATCH_SIZE = 4;
const DAY_MS = 24 * 60 * 60 * 1000;
const KST_OFFSET_MS = 9 * 60 * 60 * 1000;
const IN_PROGRESS_STATUS = 'In Progress';
const WORKFLOW_FILE = 'sprint-rollover.yml';
const RUN_NAME = 'Sprint Rollover';
const CARD_LIMIT = 20;
const EMBED_LIMIT = 4000;
const COLOR_START = 0x3b82f6;

const PROJECT_QUERY = `
  query($org: String!, $number: Int!, $field: String!, $after: String) {
    organization(login: $org) {
      projectV2(number: $number) {
        id
        url
        field(name: $field) {
          ... on ProjectV2IterationField {
            id
            configuration {
              iterations { id title startDate duration }
              completedIterations { id title startDate duration }
            }
          }
        }
        items(first: 100, after: $after) {
          pageInfo { hasNextPage endCursor }
          nodes {
            id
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

const UPDATE_FIELD_MUTATION = `
  mutation($fieldId: ID!, $config: ProjectV2IterationFieldConfigurationInput!) {
    updateProjectV2Field(input: { fieldId: $fieldId, iterationConfiguration: $config }) {
      projectV2Field {
        ... on ProjectV2IterationField {
          configuration {
            iterations { id startDate }
            completedIterations { id startDate }
          }
        }
      }
    }
  }
`;

const SET_ITERATION_MUTATION = `
  mutation($projectId: ID!, $itemId: ID!, $fieldId: ID!, $iterationId: String!) {
    updateProjectV2ItemFieldValue(input: {
      projectId: $projectId, itemId: $itemId, fieldId: $fieldId,
      value: { iterationId: $iterationId }
    }) { projectV2Item { id } }
  }
`;

const toDate = (iso) => new Date(`${iso}T00:00:00Z`);
const toIso = (date) => date.toISOString().slice(0, 10);
const addDays = (iso, days) => toIso(new Date(toDate(iso).getTime() + days * DAY_MS));
const sprintNumberOf = (iso) =>
  iso < CADENCE_START
    ? 1
    : Math.floor((toDate(iso) - toDate(CADENCE_START)) / (SPRINT_DAYS * DAY_MS)) + CADENCE_FIRST_NUMBER;
const sprintStartOf = (number) =>
  number < CADENCE_FIRST_NUMBER ? FIRST_SPRINT_START : addDays(CADENCE_START, (number - CADENCE_FIRST_NUMBER) * SPRINT_DAYS);
const kstDateOf = (timestamp) => toIso(new Date(new Date(timestamp).getTime() + KST_OFFSET_MS));
const itemLabel = (item) =>
  item.content?.number ? `#${item.content.number}` : item.content?.title ?? item.id;

async function findLatestRelease(github) {
  try {
    const { data } = await github.rest.repos.getLatestRelease({ owner: ORG, repo: REPO });
    return data;
  } catch (error) {
    if (error.status === 404) {
      return null;
    }
    throw error;
  }
}

function buildTransitionPayload({ items, members, projectUrl, currentNumber, carryOver, createdNumbers, release }) {
  const currentStart = sprintStartOf(currentNumber);
  const currentEnd = addDays(sprintStartOf(currentNumber + 1), -1);
  const currentTitle = `스프린트 ${currentNumber}`;
  const previousNumber = currentNumber - 1;
  const previousStart = previousNumber >= 1 ? sprintStartOf(previousNumber) : null;
  const previousDone = items.filter(
    (item) => previousStart && item.sprint?.startDate === previousStart && item.status?.name === DONE_STATUS,
  );
  const currentCards = items.filter((item) => item.sprint?.startDate === currentStart);
  const planned = currentCards.filter((item) => item.status?.name !== DONE_STATUS).sort(byNumber);
  const alreadyDone = currentCards.length - planned.length;
  const releaseDate = release ? kstDateOf(release.published_at ?? release.created_at) : null;
  const releaseNote =
    releaseDate && releaseDate >= addDays(currentStart, -1) && releaseDate <= currentStart
      ? `[${release.tag_name} 릴리스 노트](${release.html_url})`
      : '배포 없음';
  const board = `[스프린트 보드](${projectUrl})`;
  const created = createdNumbers.length
    ? `🗓 스프린트 ${createdNumbers[0]}${createdNumbers.length > 1 ? `~${createdNumbers[createdNumbers.length - 1]}` : ''} 생성 · ${board}`
    : board;
  const description = [
    ...(previousStart ? [`**📦 스프린트 ${previousNumber}** 완료 ${previousDone.length}건 · ${releaseNote}`] : []),
    ...listSection(`**↪️ 이월 ${carryOver.length}건**`, [...carryOver].sort(byNumber), CARD_LIMIT, (item) =>
      discordCard(members, item),
    ),
    ...listSection(`**📋 ${currentTitle} ${planned.length}건**`, planned, CARD_LIMIT, (item) =>
      discordCard(members, item, '', item.status?.name === IN_PROGRESS_STATUS ? ' · 진행 중' : ''),
    ),
    '',
    created,
  ]
    .join('\n')
    .slice(0, EMBED_LIMIT);
  const period = `${shortDate(currentStart)} ~ ${shortDate(currentEnd)}`;
  return {
    embeds: [
      {
        title: previousStart
          ? `🔄 스프린트 ${previousNumber} 마감 → ${currentTitle} 시작 · ${period}`
          : `🚀 ${currentTitle} 시작 · ${period}`,
        url: projectUrl,
        color: COLOR_START,
        description,
        fields: [
          { name: '이월', value: `${carryOver.length}건`, inline: true },
          { name: '예정', value: `${planned.length}건`, inline: true },
          { name: '이미 완료', value: `${alreadyDone}건`, inline: true },
        ],
      },
    ],
  };
}

async function loadProject(github) {
  let after = null;
  let project = null;
  const items = [];
  do {
    const { organization } = await github.graphql(PROJECT_QUERY, {
      org: ORG,
      number: PROJECT_NUMBER,
      field: SPRINT_FIELD,
      after,
    });
    project = organization.projectV2;
    items.push(...project.items.nodes);
    after = project.items.pageInfo.hasNextPage ? project.items.pageInfo.endCursor : null;
  } while (after);
  return { project, items };
}

module.exports = async ({ github, core, dryRun = false, today, once = false, runId, webhookUrl, membersJson }) => {
  if (once && (await skipIfRecentlySucceeded({ github, core, workflowFile: WORKFLOW_FILE, runName: RUN_NAME, runId }))) {
    return;
  }
  const todayIso = today ?? toIso(new Date(Date.now() + KST_OFFSET_MS));
  const currentNumber = Math.max(1, sprintNumberOf(todayIso));
  const currentStart = sprintStartOf(currentNumber);
  const nextStart = sprintStartOf(currentNumber + 1);
  core.info(`기준일 ${todayIso} → 현재 스프린트 ${currentNumber} (${currentStart} 시작)`);

  const { project, items } = await loadProject(github);
  const field = project.field;
  if (!field?.id) {
    throw new Error(`프로젝트에 반복 필드 "${SPRINT_FIELD}"가 없습니다.`);
  }

  const existing = [...field.configuration.completedIterations, ...field.configuration.iterations];
  const existingStarts = new Set(existing.map((it) => it.startDate));
  const batchStarts = existingStarts.has(nextStart)
    ? []
    : Array.from({ length: BATCH_SIZE }, (_, i) => sprintStartOf(currentNumber + 1 + i));
  const missingStarts = [currentStart, ...batchStarts].filter((start) => !existingStarts.has(start));

  const carryOver = items.filter(
    (item) => item.sprint?.startDate && item.sprint.startDate < currentStart && item.status?.name !== DONE_STATUS,
  );

  core.info(`추가할 스프린트: ${missingStarts.join(', ') || '없음'}`);
  core.info(`이동할 미완료 카드: ${carryOver.map(itemLabel).join(', ') || '없음'}`);

  const members = parseMembers(core, membersJson);
  const payload = buildTransitionPayload({
    items,
    members,
    projectUrl: project.url,
    currentNumber,
    carryOver,
    createdNumbers: missingStarts.filter((start) => start !== currentStart).map(sprintNumberOf),
    release: await findLatestRelease(github),
  });

  if (dryRun) {
    core.info(`dry run: 변경하지 않습니다.\n\nDiscord:\n${JSON.stringify(payload, null, 2)}`);
    return;
  }

  const startToId = new Map(existing.map((it) => [it.startDate, it.id]));

  if (missingStarts.length > 0) {
    const iterations = [
      ...existing.map((it) => ({ title: it.title, startDate: it.startDate, duration: it.duration })),
      ...missingStarts.map((start) => ({
        title: `스프린트 ${sprintNumberOf(start)}`,
        startDate: start,
        duration: SPRINT_DAYS,
      })),
    ].sort((a, b) => a.startDate.localeCompare(b.startDate));

    const result = await github.graphql(UPDATE_FIELD_MUTATION, {
      fieldId: field.id,
      config: { startDate: iterations[0].startDate, duration: SPRINT_DAYS, iterations },
    });
    const updated = result.updateProjectV2Field.projectV2Field.configuration;
    startToId.clear();
    [...updated.completedIterations, ...updated.iterations].forEach((it) => startToId.set(it.startDate, it.id));
    core.info(`스프린트 ${missingStarts.map((s) => sprintNumberOf(s)).join(', ')} 생성`);
  }

  const carryOverIds = new Set(carryOver.map((item) => item.id));
  const assignments = items
    .filter((item) => item.sprint?.startDate)
    .map((item) => {
      const targetStart = carryOverIds.has(item.id) ? currentStart : item.sprint.startDate;
      const needsUpdate = missingStarts.length > 0 || carryOverIds.has(item.id);
      return { item, targetStart, needsUpdate };
    })
    .filter(({ needsUpdate }) => needsUpdate);

  for (const { item, targetStart } of assignments) {
    const iterationId = startToId.get(targetStart);
    if (!iterationId) {
      core.warning(`${itemLabel(item)}: ${targetStart} 시작 스프린트를 찾지 못해 건너뜁니다.`);
      continue;
    }
    await github.graphql(SET_ITERATION_MUTATION, {
      projectId: project.id,
      itemId: item.id,
      fieldId: field.id,
      iterationId,
    });
  }
  core.info(`카드 ${assignments.length}개 스프린트 지정 완료`);
  await notifyDiscord(core, webhookUrl, payload);
};
