import type {
  AdminSalesDashboard,
  ApiErrorPayload,
  AuthResponse,
  BookingResponse,
  EventDetail,
  EventStatus,
  EventSummary,
  PageResponse,
  SeatHoldResponse,
  SeatMapResponse,
  UserProfile,
  VenueSummary,
} from '../types/api';

const BASE_URL = (import.meta.env.VITE_API_BASE_URL ?? '').replace(/\/$/, '');
const TOKEN_STORAGE_KEY = 'gigstub_access_token';

export class ApiClientError extends Error {
  status: number;
  code: string;
  details?: Record<string, string>;

  constructor(status: number, code: string, message: string, details?: Record<string, string>) {
    super(message);
    this.status = status;
    this.code = code;
    this.details = details;
  }
}

export function getStoredToken(): string | null {
  return localStorage.getItem(TOKEN_STORAGE_KEY);
}

export function setStoredToken(token: string | null): void {
  if (token) {
    localStorage.setItem(TOKEN_STORAGE_KEY, token);
  } else {
    localStorage.removeItem(TOKEN_STORAGE_KEY);
  }
}

async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const token = getStoredToken();
  const headers = new Headers(init.headers);
  if (!headers.has('Content-Type') && init.body) {
    headers.set('Content-Type', 'application/json');
  }
  if (token && !headers.has('Authorization')) {
    headers.set('Authorization', `Bearer ${token}`);
  }

  const response = await fetch(`${BASE_URL}${path}`, {
    ...init,
    headers,
  });

  if (response.status === 204) {
    return undefined as T;
  }

  const text = await response.text();
  const parsed = text ? JSON.parse(text) : null;

  if (!response.ok) {
    const err = parsed as ApiErrorPayload | null;
    throw new ApiClientError(
      response.status,
      err?.code ?? 'REQUEST_FAILED',
      err?.message ?? `Request failed (${response.status})`,
      err?.details
    );
  }

  return parsed as T;
}

export function seatStreamUrl(eventId: string): string {
  return `${BASE_URL}/api/events/${eventId}/seats/stream`;
}

export const api = {
  register: (body: { fullName: string; email: string; password: string }) =>
    request<AuthResponse>('/api/auth/register', { method: 'POST', body: JSON.stringify(body) }),

  login: (body: { email: string; password: string }) =>
    request<AuthResponse>('/api/auth/login', { method: 'POST', body: JSON.stringify(body) }),

  me: () => request<UserProfile>('/api/auth/me'),

  listEvents: (params: {
    q?: string;
    city?: string;
    fromDate?: string;
    toDate?: string;
    page?: number;
    size?: number;
  }) => {
    const sp = new URLSearchParams();
    if (params.q) sp.set('q', params.q);
    if (params.city) sp.set('city', params.city);
    if (params.fromDate) sp.set('fromDate', params.fromDate);
    if (params.toDate) sp.set('toDate', params.toDate);
    if (params.page !== undefined) sp.set('page', String(params.page));
    if (params.size !== undefined) sp.set('size', String(params.size));
    const qs = sp.toString();
    return request<PageResponse<EventSummary>>(`/api/events${qs ? `?${qs}` : ''}`);
  },

  getEvent: (idOrSlug: string) => request<EventDetail>(`/api/events/${encodeURIComponent(idOrSlug)}`),

  listVenues: () => request<VenueSummary[]>('/api/venues'),

  getSeatMap: (eventId: string) => request<SeatMapResponse>(`/api/events/${eventId}/seats`),

  holdSeat: (eventId: string, seatId: string) =>
    request<SeatHoldResponse>(`/api/events/${eventId}/holds`, {
      method: 'POST',
      body: JSON.stringify({ seatId }),
    }),

  releaseSeat: (eventId: string, seatId: string) =>
    request<void>(`/api/events/${eventId}/holds/${seatId}`, { method: 'DELETE' }),

  createBooking: (
    idempotencyKey: string,
    body: { eventId: string; seatIds: string[]; paymentMethodToken: string }
  ) =>
    request<BookingResponse>('/api/bookings', {
      method: 'POST',
      headers: { 'Idempotency-Key': idempotencyKey },
      body: JSON.stringify(body),
    }),

  myBookings: () => request<BookingResponse[]>('/api/bookings/me'),

  cancelBooking: (bookingId: string) =>
    request<BookingResponse>(`/api/bookings/${bookingId}/cancel`, { method: 'POST' }),

  cancelTicket: (ticketId: string) =>
    request<BookingResponse>(`/api/tickets/${ticketId}/cancel`, { method: 'POST' }),

  adminListEvents: () => request<EventSummary[]>('/api/admin/events'),

  adminCreateVenue: (body: {
    name: string;
    city: string;
    address: string;
    sections: Array<{
      name: string;
      code: string;
      rows: Array<{ rowLabel: string; seatCount: number }>;
    }>;
  }) => request<VenueSummary>('/api/admin/venues', { method: 'POST', body: JSON.stringify(body) }),

  adminCreateEvent: (body: {
    venueId: string;
    title: string;
    artistLineup: string;
    genre: string;
    description: string;
    posterTag: string;
    eventDate: string;
    doorsOpenAt: string;
    status: EventStatus;
    priceTiers: Array<{ sectionId: string; tierName: string; pricePaise: number }>;
  }) => request<EventDetail>('/api/admin/events', { method: 'POST', body: JSON.stringify(body) }),

  adminUpdateEventStatus: (eventId: string, status: EventStatus) =>
    request<EventDetail>(`/api/admin/events/${eventId}/status`, {
      method: 'PATCH',
      body: JSON.stringify({ status }),
    }),

  adminSales: () => request<AdminSalesDashboard>('/api/admin/sales'),
};
