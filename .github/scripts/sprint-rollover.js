const ORG = 'ASSU-dev';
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

const PROJECT_QUERY = `
  query($org: String!, $number: Int!, $field: String!, $after: String) {
    organization(login: $org) {
      projectV2(number: $number) {
        id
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
              ... on Issue { number title }
              ... on PullRequest { number title }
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
const itemLabel = (item) =>
  item.content?.number ? `#${item.content.number}` : item.content?.title ?? item.id;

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

module.exports = async ({ github, core, dryRun = false, today }) => {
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

  if (dryRun) {
    core.info('dry run: 변경하지 않습니다.');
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
};
