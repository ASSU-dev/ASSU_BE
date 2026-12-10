import { createSign } from 'node:crypto';
import { SSMClient, GetParametersCommand } from '@aws-sdk/client-ssm';

const OWNER = 'ASSU-dev';
const REPO = 'ASSU_BE';
const PARAM_PREFIX = '/assu/shared/github/SPRINT_BOT_';
const ALLOWED_WORKFLOWS = new Set(['sprint-closing.yml', 'sprint-rollover.yml']);
const API = 'https://api.github.com';

const ssm = new SSMClient({});

const base64url = (input) => Buffer.from(input).toString('base64url');

async function loadAppCredentials() {
  const { Parameters, InvalidParameters } = await ssm.send(
    new GetParametersCommand({
      Names: [`${PARAM_PREFIX}APP_ID`, `${PARAM_PREFIX}PRIVATE_KEY`],
      WithDecryption: true,
    }),
  );
  if (InvalidParameters?.length) throw new Error(`missing parameters: ${InvalidParameters.join(', ')}`);
  const byName = Object.fromEntries(Parameters.map((p) => [p.Name, p.Value]));
  return { appId: byName[`${PARAM_PREFIX}APP_ID`], privateKey: byName[`${PARAM_PREFIX}PRIVATE_KEY`] };
}

function createAppJwt(appId, privateKey) {
  const now = Math.floor(Date.now() / 1000);
  const header = base64url(JSON.stringify({ alg: 'RS256', typ: 'JWT' }));
  const payload = base64url(JSON.stringify({ iat: now - 60, exp: now + 540, iss: appId }));
  const signature = createSign('RSA-SHA256').update(`${header}.${payload}`).sign(privateKey, 'base64url');
  return `${header}.${payload}.${signature}`;
}

async function github(path, { method = 'GET', token, scheme = 'Bearer', body } = {}) {
  const res = await fetch(`${API}${path}`, {
    method,
    headers: {
      Accept: 'application/vnd.github+json',
      Authorization: `${scheme} ${token}`,
      'X-GitHub-Api-Version': '2022-11-28',
      'User-Agent': 'assu-sprint-dispatch',
    },
    body: body && JSON.stringify(body),
  });
  if (!res.ok) throw new Error(`${method} ${path} -> ${res.status} ${await res.text()}`);
  return res.status === 204 ? null : res.json();
}

async function createDispatchToken() {
  const { appId, privateKey } = await loadAppCredentials();
  const jwt = createAppJwt(appId, privateKey);
  const installation = await github(`/repos/${OWNER}/${REPO}/installation`, { token: jwt });
  const { token } = await github(`/app/installations/${installation.id}/access_tokens`, {
    method: 'POST',
    token: jwt,
    body: { repositories: [REPO], permissions: { actions: 'write' } },
  });
  return token;
}

export async function handler(event) {
  const { workflow, ref = 'develop', inputs = {} } = event ?? {};
  if (!ALLOWED_WORKFLOWS.has(workflow)) throw new Error(`workflow not allowed: ${workflow}`);

  const token = await createDispatchToken();
  try {
    await github(`/repos/${OWNER}/${REPO}/actions/workflows/${workflow}/dispatches`, {
      method: 'POST',
      token,
      body: { ref, inputs },
    });
  } finally {
    await github('/installation/token', { method: 'DELETE', token }).catch(() => {});
  }
  console.log(JSON.stringify({ dispatched: workflow, ref, inputs }));
  return { dispatched: workflow };
}
