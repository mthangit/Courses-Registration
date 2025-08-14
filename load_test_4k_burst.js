import http from 'k6/http';
import { check } from 'k6';
import { Rate } from 'k6/metrics';

const successRate = new Rate('success_rate');
const registrationErrors = new Rate('registration_errors');

export const options = {
  scenarios: {
    burst_4k: {
      executor: 'shared-iterations',
      vus: 1,
      iterations: 1,
      maxDuration: '30s',
    },
  },
  thresholds: {
    http_req_duration: ['p(95)<5000'],
    http_req_failed: ['rate<0.05'],
  },
};

const BASE_URL = 'http://localhost:8080';
const COURSE_IDS = Array.from({ length: 300 }, (_, i) => i + 1);

export default function () {
  const studentId = __VU;
  const courseCount = Math.floor(Math.random() * 5) + 1;

  const payload = JSON.stringify({
    studentId: studentId,
    courseIds: COURSE_IDS,
  });

  const headers = { 'Content-Type': 'application/json' };

  const res = http.post(`${BASE_URL}/api/courses/register`, payload, { headers });

  const ok = check(res, {
    'status is 200': (r) => r.status === 200,
    'response has body': (r) => r.body && r.body.length > 0,
  });

  successRate.add(ok);
  registrationErrors.add(!ok);
}
