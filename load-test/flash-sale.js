// k6 load test that simulates the flash-sale checkout spike.
// Run:  k6 run -e ORDER_URL=https://<order-app-fqdn> -e INVENTORY_URL=https://<inventory-app-fqdn> load-test/flash-sale.js
// Watch replicas scale out:  az containerapp replica list -n order-service -g <rg> -o table
import http from "k6/http";
import { check, sleep } from "k6";

const ORDER_URL = __ENV.ORDER_URL || "http://localhost:8082";
const INVENTORY_URL = __ENV.INVENTORY_URL || "http://localhost:8081";

export const options = {
  scenarios: {
    browse: {                         // shoppers refreshing the catalogue
      executor: "constant-vus", vus: 20, duration: "4m", exec: "browse"
    },
    checkout: {                       // checkout requests ramp to 150/s, then the sale cools off
      executor: "ramping-arrival-rate", exec: "checkout",
      startRate: 5, timeUnit: "1s", preAllocatedVUs: 50, maxVUs: 400,
      stages: [
        { target: 50, duration: "1m" },
        { target: 150, duration: "2m" },
        { target: 0, duration: "1m" }
      ]
    }
  },
  thresholds: {
    http_req_duration: ["p(95)<2000"],   // case-study target: < 2 s
    checks: ["rate>0.99"]
  }
};

export function browse() {
  const res = http.get(`${INVENTORY_URL}/api/products`);
  check(res, { "catalogue 200": (r) => r.status === 200 });
  sleep(1);
}

export function checkout() {
  const payload = JSON.stringify({ sku: "LUX-TEE-005", quantity: 1, customerEmail: `vu${__VU}@example.com` });
  const res = http.post(`${ORDER_URL}/api/orders`, payload, { headers: { "Content-Type": "application/json" } });
  // 201 = order placed, 409 = sold out (a correct, fast answer - not an error)
  check(res, { "order placed or sold out": (r) => r.status === 201 || r.status === 409 });
}
