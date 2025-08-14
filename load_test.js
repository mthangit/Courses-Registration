import http from 'k6/http';
import { check } from 'k6';
import { Rate, Counter } from 'k6/metrics';

const successRate = new Rate('success_rate');
const registrationErrors = new Rate('registration_errors');
const totalRequests = new Counter('total_requests');

export const options = {
  scenarios: {
    stress_100_students: {
      executor: 'shared-iterations',
      vus: 100,
      iterations: 8000,
      maxDuration: '1m',
    },
  },
  thresholds: {
    http_req_duration: ['p(95)<1000', 'p(99)<2000'],
    success_rate: ['rate>0.95'],
    registration_errors: ['rate<0.05'],
  },
};

const BASE_URL = 'http://localhost:8080';

const FIXED_COURSE_IDS = Array.from({ length: 3 }, (_, i) => i + 1);
console.log('🔧 Fixed course IDs:', FIXED_COURSE_IDS.join(', '));
export default function () {
  const studentId = __VU;

  const actualStudentId = ((studentId - 1) % 100) + 1;

  const payload = JSON.stringify({
    studentId: actualStudentId,
    courseIds: FIXED_COURSE_IDS,
  });

  const headers = {
    'Content-Type': 'application/json',
  };

  const response = http.post(`${BASE_URL}/api/courses/register`, payload, { headers });

  const isSuccess = check(response, {
    'status is 200': (r) => r.status === 200,
    'response has body': (r) => r.body && r.body.length > 0,
  });

  successRate.add(isSuccess);
  registrationErrors.add(!isSuccess);
  totalRequests.add(1);

  if (!isSuccess) {
    console.error(`❌ Student ${actualStudentId} failed - Status: ${response.status}`);
  }
}
