import http from 'k6/http';
import { check, sleep } from 'k6';
import { Counter, Rate, Trend } from 'k6/metrics';

const BASE_URL = __ENV.BASE_URL || 'http://host.docker.internal:8080';
const EVENT_ID = __ENV.EVENT_ID || '33333333-3333-3333-3333-333333330001';
const USER_POOL_SIZE = Number(__ENV.USER_POOL_SIZE || 40);

const holdDuration = new Trend('gigstub_hold_duration_ms', true);
const bookDuration = new Trend('gigstub_book_duration_ms', true);
const bookingsSucceeded = new Counter('gigstub_bookings_succeeded');
const seatConflicts = new Counter('gigstub_seat_conflicts');
const rateLimited = new Counter('gigstub_rate_limited');
const holdCapReached = new Counter('gigstub_hold_cap_reached');
const unexpectedFailureRate = new Rate('gigstub_unexpected_failure_rate');

http.setResponseCallback(http.expectedStatuses(200, 201, 204, 400, 409, 429));

export const options = {
  scenarios: {
    browse_hold_and_book: {
      executor: 'ramping-vus',
      startVUs: 5,
      stages: [
        { duration: '10s', target: 25 },
        { duration: '20s', target: 50 },
        { duration: '10s', target: 0 },
      ],
      gracefulRampDown: '5s',
    },
  },
  thresholds: {
    gigstub_unexpected_failure_rate: ['rate<0.01'],
    gigstub_hold_duration_ms: ['p(95)<250'],
    gigstub_book_duration_ms: ['p(95)<500'],
  },
};

export function setup() {
  const tokens = [];
  const runId = Date.now();

  for (let i = 0; i < USER_POOL_SIZE; i++) {
    const email = `k6-${runId}-${i}@gigstub.in`;
    const res = http.post(
      `${BASE_URL}/api/auth/register`,
      JSON.stringify({
        fullName: `K6 Load User ${i}`,
        email,
        password: 'LoadTestPassword#2026',
      }),
      { headers: { 'Content-Type': 'application/json' } }
    );
    if (res.status === 201) {
      tokens.push(res.json('accessToken'));
    }
  }

  const eventsRes = http.get(`${BASE_URL}/api/events?size=10`);
  const events = eventsRes.status === 200 ? eventsRes.json('content') : [];
  const eventIds = events.length > 0 ? events.map((e) => e.id) : [EVENT_ID];

  return { tokens, eventIds };
}

export default function (data) {
  if (!data.tokens || data.tokens.length === 0) {
    unexpectedFailureRate.add(true);
    return;
  }

  const token = data.tokens[(__VU + __ITER) % data.tokens.length];
  const eventId = data.eventIds[(__VU + __ITER) % data.eventIds.length];
  const authHeaders = {
    Authorization: `Bearer ${token}`,
    'Content-Type': 'application/json',
  };

  // 1. Fetch live seat map
  const mapRes = http.get(`${BASE_URL}/api/events/${eventId}/seats`, {
    headers: { Authorization: `Bearer ${token}` },
  });
  const mapOk = check(mapRes, { 'seat map 200': (r) => r.status === 200 });
  if (!mapOk) {
    unexpectedFailureRate.add(true);
    return;
  }

  const freeSeats = [];
  const sections = mapRes.json('sections') || [];
  for (const sec of sections) {
    for (const row of sec.rows || []) {
      for (const seat of row.seats || []) {
        if (seat.status === 'FREE') {
          freeSeats.push(seat.seatId);
        }
      }
    }
  }

  if (freeSeats.length === 0) {
    unexpectedFailureRate.add(false);
    sleep(0.2);
    return;
  }

  // Pick a seat near the front/middle to induce realistic contention
  const candidateSeatId = freeSeats[Math.floor(Math.random() * Math.min(freeSeats.length, 10))];

  // 2. Attempt atomic Redis NX seat hold
  const holdRes = http.post(
    `${BASE_URL}/api/events/${eventId}/holds`,
    JSON.stringify({ seatId: candidateSeatId }),
    { headers: authHeaders }
  );
  holdDuration.add(holdRes.timings.duration);

  if (holdRes.status === 409) {
    seatConflicts.add(1);
    unexpectedFailureRate.add(false);
    sleep(0.1);
    return;
  }
  if (holdRes.status === 429) {
    rateLimited.add(1);
    unexpectedFailureRate.add(false);
    sleep(0.5);
    return;
  }
  if (holdRes.status === 400) {
    holdCapReached.add(1);
    unexpectedFailureRate.add(false);
    sleep(0.2);
    return;
  }
  if (holdRes.status !== 200) {
    unexpectedFailureRate.add(true);
    return;
  }

  // 3. Confirm booking with idempotency key
  const idempotencyKey = `k6-${__VU}-${__ITER}-${candidateSeatId}`;
  const bookRes = http.post(
    `${BASE_URL}/api/bookings`,
    JSON.stringify({
      eventId,
      seatIds: [candidateSeatId],
      paymentMethodToken: 'tok_visa_4242',
    }),
    {
      headers: {
        ...authHeaders,
        'Idempotency-Key': idempotencyKey,
      },
    }
  );
  bookDuration.add(bookRes.timings.duration);

  if (bookRes.status === 201) {
    bookingsSucceeded.add(1);
    unexpectedFailureRate.add(false);
  } else if (bookRes.status === 409) {
    seatConflicts.add(1);
    unexpectedFailureRate.add(false);
    http.del(`${BASE_URL}/api/events/${eventId}/holds/${candidateSeatId}`, null, {
      headers: { Authorization: `Bearer ${token}` },
    });
  } else if (bookRes.status === 429) {
    rateLimited.add(1);
    unexpectedFailureRate.add(false);
    http.del(`${BASE_URL}/api/events/${eventId}/holds/${candidateSeatId}`, null, {
      headers: { Authorization: `Bearer ${token}` },
    });
    sleep(0.3);
  } else {
    unexpectedFailureRate.add(true);
  }

  sleep(0.15);
}
