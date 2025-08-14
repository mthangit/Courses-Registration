import http from 'k6/http';
import { check } from 'k6';
import { Rate } from 'k6/metrics';

const successRate = new Rate('success_rate');
const registrationErrors = new Rate('registration_errors');

export const options = {
  scenarios: {
    distributed_16k_5min: {
      executor: 'constant-arrival-rate',
      rate: 54,
      timeUnit: '1s',
      duration: '5m',
      preAllocatedVUs: 100,
      maxVUs: 200,
    },
  },
  thresholds: {
    http_req_duration: ['p(95)<3000'],
    http_req_failed: ['rate<0.01'],
  },
};

const BASE_URL = 'http://localhost:8080';
const COURSE_IDS = Array.from({ length: 50 }, (_, i) => i + 1);

export default function () {
  const studentId = Math.floor(Math.random() * 8000) + 1;
  const courseCount = Math.floor(Math.random() * 10) + 1;
  const selectedCourses = COURSE_IDS.slice(0, courseCount);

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
