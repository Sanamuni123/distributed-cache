import http from 'k6/http';
import { check, sleep } from 'k6';

// Load test against the coordinator's public API. Mixes writes (20%) and
// reads (80%) against a rotating key set, so most reads hit already-cached
// keys while some go to keys that were just evicted (LRU cache-node capacity
// is intentionally small in this scenario to force real eviction traffic).
//
// Run with: k6 run --env BASE_URL=http://localhost:8080 load-test/k6-script.js

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const KEY_SPACE = 200;

export const options = {
    scenarios: {
        ramping: {
            executor: 'ramping-vus',
            startVUs: 0,
            stages: [
                { duration: '30s', target: 20 },
                { duration: '1m', target: 80 },
                { duration: '30s', target: 0 },
            ],
        },
    },
    thresholds: {
        http_req_duration: ['p(95)<500'],
        http_req_failed: ['rate<0.05'],
    },
};

export default function () {
    const key = `k6-key-${Math.floor(Math.random() * KEY_SPACE)}`;

    if (Math.random() < 0.2) {
        const payload = JSON.stringify({ value: `v-${Date.now()}` });
        const res = http.put(`${BASE_URL}/api/v1/cache/${key}`, payload, {
            headers: { 'Content-Type': 'application/json' },
        });
        check(res, { 'put: status is 200': (r) => r.status === 200 });
    } else {
        const res = http.get(`${BASE_URL}/api/v1/cache/${key}`);
        check(res, { 'get: status is 200 or 404': (r) => r.status === 200 || r.status === 404 });
    }

    sleep(0.2);
}
