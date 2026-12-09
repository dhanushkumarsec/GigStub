export type UserRole = 'USER' | 'ADMIN';
export type EventStatus = 'DRAFT' | 'PUBLISHED' | 'CANCELLED' | 'COMPLETED';
export type SeatAvailability = 'FREE' | 'HELD' | 'BOOKED' | 'MINE';
export type BookingStatus = 'PENDING' | 'CONFIRMED' | 'FAILED' | 'CANCELLED' | 'EXPIRED';
export type TicketStatus = 'PENDING' | 'CONFIRMED' | 'CANCELLED' | 'FAILED' | 'EXPIRED';
export type PaymentStatus = 'INITIATED' | 'SUCCEEDED' | 'FAILED' | 'REFUNDED';

export interface UserProfile {
  id: string;
  email: string;
  fullName: string;
  role: UserRole;
}

export interface AuthResponse {
  accessToken: string;
  tokenType: string;
  expiresInMs: number;
  user: UserProfile;
}

export interface VenueSection {
  id: string;
  name: string;
  code: string;
  displayOrder: number;
}

export interface VenueSummary {
  id: string;
  name: string;
  city: string;
  address: string;
  capacity: number;
  sections: VenueSection[];
}

export interface PriceTier {
  id: string;
  sectionId: string;
  sectionName: string;
  sectionCode: string;
  tierName: string;
  pricePaise: number;
  currency: string;
}

export interface EventSummary {
  id: string;
  slug: string;
  title: string;
  artistLineup: string;
  genre: string;
  posterTag: string;
  eventDate: string;
  doorsOpenAt: string;
  status: EventStatus;
  venueId: string;
  venueName: string;
  city: string;
  minPricePaise: number;
  maxPricePaise: number;
  totalCapacity: number;
  availableSeats: number;
}

export interface EventDetail {
  id: string;
  slug: string;
  title: string;
  artistLineup: string;
  genre: string;
  description: string;
  posterTag: string;
  eventDate: string;
  doorsOpenAt: string;
  status: EventStatus;
  venue: VenueSummary;
  priceTiers: PriceTier[];
  availableSeats: number;
  totalCapacity: number;
}

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  hasNext: boolean;
  hasPrevious: boolean;
}

export interface SeatNode {
  seatId: string;
  seatCode: string;
  seatNumber: number;
  status: SeatAvailability;
}

export interface RowSeats {
  rowLabel: string;
  seats: SeatNode[];
}

export interface SectionSeats {
  sectionId: string;
  sectionName: string;
  sectionCode: string;
  tierName: string;
  pricePaise: number;
  currency: string;
  rows: RowSeats[];
}

export interface SeatMapResponse {
  eventId: string;
  holdExpiresInSeconds: number;
  myHeldSeatIds: string[];
  sections: SectionSeats[];
}

export interface SeatHoldResponse {
  eventId: string;
  heldSeatIds: string[];
  expiresInSeconds: number;
  expiresAt: string;
}

export interface TicketDto {
  id: string;
  ticketCode: string;
  seatId: string;
  seatCode: string;
  sectionName: string;
  rowLabel: string;
  seatNumber: number;
  pricePaise: number;
  status: TicketStatus;
  qrPayload: string;
  cancelledAt: string | null;
}

export interface BookingResponse {
  id: string;
  bookingCode: string;
  eventId: string;
  eventSlug: string;
  eventTitle: string;
  artistLineup: string;
  venueName: string;
  city: string;
  eventDate: string;
  doorsOpenAt: string;
  status: BookingStatus;
  paymentStatus: PaymentStatus;
  gatewayRef: string | null;
  totalPaise: number;
  currency: string;
  confirmedAt: string | null;
  cancelledAt: string | null;
  createdAt: string;
  tickets: TicketDto[];
}

export interface AdminSalesDashboard {
  totalRevenuePaise: number;
  totalConfirmedTickets: number;
  totalCancelledTickets: number;
  totalEvents: number;
  events: Array<{
    eventId: string;
    slug: string;
    title: string;
    city: string;
    venueName: string;
    eventDate: string;
    status: EventStatus;
    totalCapacity: number;
    confirmedTickets: number;
    remainingSeats: number;
    revenuePaise: number;
  }>;
}

export interface ApiErrorPayload {
  status: number;
  code: string;
  message: string;
  timestamp: string;
  details?: Record<string, string>;
}
