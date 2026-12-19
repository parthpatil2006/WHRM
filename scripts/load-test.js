import http from 'k6/http';
import { check, sleep } from 'k6';

export const options = {
  vus: 50,
  duration: '30s',
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<2000'],
  },
};

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const EMAIL = __ENV.DEMO_EMAIL || 'patient@demo.whrm';
const PASSWORD = __ENV.DEMO_PASSWORD || 'Demo@Patient123';
const EMERGENCY_TOKEN = __ENV.EMERGENCY_TOKEN || '';

export function setup() {
  const loginRes = http.post(
    `${BASE_URL}/api/v1/auth/login`,
    JSON.stringify({ email: EMAIL, password: PASSWORD }),
    { headers: { 'Content-Type': 'application/json' } }
  );
  const body = loginRes.json();
  return { accessToken: body ? body.accessToken : '' };
}

export default function (data) {
  const authHeaders = {
    Authorization: `Bearer ${data.accessToken}`,
  };

  const profileRes = http.get(`${BASE_URL}/api/v1/patients/me/profile`, { headers: authHeaders });
  check(profileRes, { 'profile 200': (r) => r.status === 200 });

  const recordsRes = http.get(`${BASE_URL}/api/v1/patients/me/records`, { headers: authHeaders });
  check(recordsRes, { 'records 200': (r) => r.status === 200 });

  const consentsRes = http.get(`${BASE_URL}/api/v1/consent/patient/active`, { headers: authHeaders });
  check(consentsRes, { 'consents 200': (r) => r.status === 200 });

  const healthRes = http.get(`${BASE_URL}/actuator/health`);
  check(healthRes, { 'health 200': (r) => r.status === 200 });

  if (EMERGENCY_TOKEN) {
    const emgRes = http.get(`${BASE_URL}/api/v1/emergency/${EMERGENCY_TOKEN}`);
    check(emgRes, { 'emergency 200 or 429': (r) => r.status === 200 || r.status === 429 });
  }

  sleep(0.5);
}
