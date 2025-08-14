import http from 'k6/http';
import { check } from 'k6';
import { Rate } from 'k6/metrics';
import exec from 'k6/execution';

const successRate = new Rate('success_rate');
const registrationErrors = new Rate('registration_errors');

export const options = {
  scenarios: {
    high_intensity_8k: {
      executor: 'ramping-arrival-rate',
      startRate: 10,
      timeUnit: '1s',
      stages: [
        { target: 300, duration: '5s' },
        { target: 300, duration: '10s' },
        { target: 400, duration: '5s' },
        { target: 400, duration: '5s' },
        { target: 200, duration: '5s' },
      ],
      preAllocatedVUs: 400,
      maxVUs: 800,
    },
  },

  thresholds: {
    http_req_duration: ['p(95)<3000'],
    http_req_failed: ['rate<0.01'],
  },
};
const BASE_URL = 'http://localhost:8080';
const ALL_COURSE_IDS = Array.from({ length: 300 }, (_, i) => i + 1);

export default function () {
  const studentId = (exec.scenario.iterationInTest % 8000) + 1;

  const payload = JSON.stringify({ studentId, courseIds: ALL_COURSE_IDS });
  const headers = { 'Content-Type': 'application/json' };

  const res = http.post(`${BASE_URL}/api/courses/register`, payload, { headers });

  const ok = check(res, {
    'status is 200': (r) => r.status === 200,
    'response has body': (r) => r.body && r.body.length > 0,
  });

  successRate.add(ok);
  registrationErrors.add(!ok);
}
