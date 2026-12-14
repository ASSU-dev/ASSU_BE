import { createHmac, createSign, timingSafeEqual } from 'node:crypto';
import { SSMClient, GetParametersCommand } from '@aws-sdk/client-ssm';

const OWNER = 'ASSU-dev';
const REPO = 'ASSU_BE_ops';
const EVENT_TYPE = 'grafana-5xx';
const PARAM_PREFIX = '/assu/shared/github/AIOPS_DISPATCH_';
const SIGNATURE_HEADER = 'x-grafana-alerting-signature';
const TIMESTAMP_HEADER = 'x-grafana-alerting-timestamp';
const MAX_SKEW_SECONDS = 300;
const MAX_BODY_BYTES = 8192;
const PAYLOAD_KEYS = new Set(['state', 'uri', 'status', 'exception', 'startsAt']);
const MAX_VALUE_LENGTH = 512;
const API = 'https://api.github.com';

const ssm = new SSMClient({});
let credentials;

const base64url = (input) => Buffer.from(input).toString('base64url');
const respond = (statusCode, message) => ({ statusCode, body: message ?? '' });

function loadCredentials() {
  credentials ??= ssm
    .send(
      new GetParametersCommand({
        Names: ['CLIENT_ID', 'PRIVATE_KEY', 'HMAC_SECRET'].map((name) => `${PARAM_PREFIX}${name}`),
        WithDecryption: true,
      }),
    )
    .then(({ Parameters, InvalidParameters }) => {
      if (InvalidParameters?.length) throw new Error(`missing parameters: ${InvalidParameters.join(', ')}`);
      const value = (name) => Parameters.find((p) => p.Name === `${PARAM_PREFIX}${name}`).Value;
      return { clientId: value('CLIENT_ID'), privateKey: value('PRIVATE_KEY'), hmacSecret: value('HMAC_SECRET') };
    })
    .catch((error) => {
      credentials = undefined;
      throw error;
    });
  return credentials;
}

export function verifySignature({ rawBody, signature, timestamp, secret, nowSeconds = Math.floor(Date.now() / 1000) }) {
  if (!signature || !timestamp || !/^\d+$/.test(timestamp)) return false;
  if (Math.abs(nowSeconds - Number(timestamp)) > MAX_SKEW_SECONDS) return false;
  const expected = createHmac('sha256', secret).update(`${timestamp}:${rawBody}`).digest();
  const received = /^[0-9a-f]{64}$/i.test(signature) ? Buffer.from(signature, 'hex') : Buffer.alloc(0);
  return received.length === expected.length && timingSafeEqual(received, expected);
}

export function parseDispatch(rawBody) {
  let parsed;
  try {
    parsed = JSON.parse(rawBody);
  } catch {
    return null;
  }
  const { event_type: eventType, client_payload: payload, ...rest } = parsed ?? {};
  if (eventType !== EVENT_TYPE || Object.keys(rest).length) return null;
  if (!payload || typeof payload !== 'object' || Array.isArray(payload)) return null;
  for (const [key, value] of Object.entries(payload)) {
    if (!PAYLOAD_KEYS.has(key) || typeof value !== 'string' || value.length > MAX_VALUE_LENGTH) return null;
  }
  return { event_type: EVENT_TYPE, client_payload: payload };
}

function createAppJwt(clientId, privateKey) {
  const now = Math.floor(Date.now() / 1000);
  const header = base64url(JSON.stringify({ alg: 'RS256', typ: 'JWT' }));
  const payload = base64url(JSON.stringify({ iat: now - 60, exp: now + 540, iss: clientId }));
  const signature = createSign('RSA-SHA256').update(`${header}.${payload}`).sign(privateKey, 'base64url');
  return `${header}.${payload}.${signature}`;
}

async function github(path, { method = 'GET', token, body } = {}) {
  const res = await fetch(`${API}${path}`, {
    method,
    headers: {
      Accept: 'application/vnd.github+json',
      Authorization: `Bearer ${token}`,
      'X-GitHub-Api-Version': '2022-11-28',
      'User-Agent': 'assu-aiops-dispatch',
    },
    body: body && JSON.stringify(body),
  });
  if (!res.ok) throw new Error(`${method} ${path} -> ${res.status} ${await res.text()}`);
  return res.status === 204 ? null : res.json();
}

async function createDispatchToken({ clientId, privateKey }) {
  const jwt = createAppJwt(clientId, privateKey);
  const installation = await github(`/repos/${OWNER}/${REPO}/installation`, { token: jwt });
  const { token } = await github(`/app/installations/${installation.id}/access_tokens`, {
    method: 'POST',
    token: jwt,
    body: { repositories: [REPO], permissions: { contents: 'write' } },
  });
  return token;
}

export async function handler(event) {
  if (event?.requestContext?.http?.method !== 'POST') return respond(405);
  const rawBody = event.isBase64Encoded ? Buffer.from(event.body ?? '', 'base64').toString('utf8') : (event.body ?? '');
  if (Buffer.byteLength(rawBody) > MAX_BODY_BYTES) return respond(413);

  const creds = await loadCredentials();
  const headers = event.headers ?? {};
  const signed = verifySignature({
    rawBody,
    signature: headers[SIGNATURE_HEADER],
    timestamp: headers[TIMESTAMP_HEADER],
    secret: creds.hmacSecret,
  });
  if (!signed) {
    console.log(
      JSON.stringify({
        rejected: 'signature',
        timestamp: headers[TIMESTAMP_HEADER] ?? null,
        sourceIp: event.requestContext.http.sourceIp,
      }),
    );
    return respond(401);
  }

  const dispatch = parseDispatch(rawBody);
  if (!dispatch) {
    console.log(JSON.stringify({ rejected: 'payload' }));
    return respond(400);
  }

  const token = await createDispatchToken(creds);
  try {
    await github(`/repos/${OWNER}/${REPO}/dispatches`, { method: 'POST', token, body: dispatch });
  } finally {
    await github('/installation/token', { method: 'DELETE', token }).catch(() => {});
  }
  console.log(JSON.stringify({ dispatched: EVENT_TYPE, uri: dispatch.client_payload.uri, status: dispatch.client_payload.status }));
  return respond(204);
}
