import http from "k6/http";
import { check, sleep } from "k6";

// Usage: k6 run -e BASE_URL=http://localhost:8080/api/v1 tests/k6/search_load.js
const BASE = __ENV.BASE_URL || "http://localhost:8080/api/v1";

export const options = {
  stages: [
    { duration: "15s", target: 20 },
    { duration: "30s", target: 50 },
    { duration: "15s", target: 0 },
  ],
  thresholds: {
    http_req_duration: ["p(95)<500"],
    http_req_failed: ["rate<0.01"],
  },
};

export default function () {
  const res = http.get(`${BASE}/discovery/search?city=Hyderabad&limit=20`);
  check(res, {
    "status 200": (r) => r.status === 200,
    "returns results envelope": (r) => r.body && r.body.includes("results"),
  });
  sleep(0.5);
}
