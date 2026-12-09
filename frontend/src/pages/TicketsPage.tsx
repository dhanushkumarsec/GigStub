import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { ArrowRightIcon } from '../components/Icons';
import { QrStubCode } from '../components/QrStubCode';
import { formatInr, formatShowDate, formatShowTime } from '../utils/format';
import styles from './TicketsPage.module.css';

export function TicketsPage() {
  const { user } = useAuth();
  const queryClient = useQueryClient();
  const [actionError, setActionError] = useState<string | null>(null);

  const bookingsQuery = useQuery({
    queryKey: ['myBookings', user?.id],
    queryFn: () => api.myBookings(),
    enabled: Boolean(user),
  });

  const cancelBookingMutation = useMutation({
    mutationFn: (bookingId: string) => api.cancelBooking(bookingId),
    onSuccess: () => {
      setActionError(null);
      queryClient.invalidateQueries({ queryKey: ['myBookings'] });
      queryClient.invalidateQueries({ queryKey: ['seatMap'] });
      queryClient.invalidateQueries({ queryKey: ['events'] });
    },
    onError: (err) => setActionError(err instanceof Error ? err.message : 'Cancellation failed'),
  });

  const cancelTicketMutation = useMutation({
    mutationFn: (ticketId: string) => api.cancelTicket(ticketId),
    onSuccess: () => {
      setActionError(null);
      queryClient.invalidateQueries({ queryKey: ['myBookings'] });
      queryClient.invalidateQueries({ queryKey: ['seatMap'] });
      queryClient.invalidateQueries({ queryKey: ['events'] });
    },
    onError: (err) => setActionError(err instanceof Error ? err.message : 'Ticket cancellation failed'),
  });

  if (!user) {
    return (
      <div className={styles.stateBox}>
        <h1 className={styles.pageTitle}>SIGN IN TO OPEN YOUR STUB WALLET</h1>
        <p>Your confirmed QR tickets and cancellation controls live here once signed in.</p>
        <Link to="/auth?next=/tickets" className={styles.primaryLink}>
          Sign In <ArrowRightIcon />
        </Link>
      </div>
    );
  }

  return (
    <div>
      <div className={styles.pageHead}>
        <div>
          <h1 className={styles.pageTitle}>MY TICKET STUBS</h1>
          <p style={{ margin: '0.35rem 0 0' }}>
            Present the ink QR stub at venue doors. Individual tickets or full bookings can be
            cancelled up until showtime.
          </p>
        </div>
        <Link to="/" className={styles.primaryLink} style={{ marginTop: 0 }}>
          Browse More Shows <ArrowRightIcon />
        </Link>
      </div>

      {actionError && (
        <div className={styles.errorBox} role="alert">
          {actionError}
        </div>
      )}

      {bookingsQuery.isLoading && (
        <div className={styles.stateBox}>Loading your ticket ledger...</div>
      )}

      {bookingsQuery.isError && (
        <div className={styles.errorBox} role="alert">
          {bookingsQuery.error instanceof Error
            ? bookingsQuery.error.message
            : 'Could not load your bookings.'}
        </div>
      )}

      {bookingsQuery.data && bookingsQuery.data.length === 0 && (
        <div className={styles.stateBox}>
          <h2 style={{ fontSize: '2rem', marginBottom: '0.4rem' }}>NO STUBS PRINTED YET</h2>
          <p>Grab a square on any Chennai, Bengaluru, or Hyderabad floor map to issue your first QR stub.</p>
          <Link to="/" className={styles.primaryLink}>
            Explore Live Shows <ArrowRightIcon />
          </Link>
        </div>
      )}

      {bookingsQuery.data?.map((booking) => {
        const statusCls =
          booking.status === 'CONFIRMED'
            ? styles.statusStamp
            : booking.status === 'CANCELLED'
            ? `${styles.statusStamp} ${styles.statusCancelled}`
            : `${styles.statusStamp} ${styles.statusSignal}`;

        return (
          <section key={booking.id} className={styles.bookingGroup}>
            <div className={styles.bookingHeader}>
              <div className={styles.bookingMeta}>
                <strong>{booking.bookingCode}</strong>
                <span className={statusCls}>{booking.status}</span>
                <span>PAYMENT: {booking.paymentStatus}</span>
                {booking.gatewayRef && <span>REF: {booking.gatewayRef}</span>}
                <span>TOTAL: {formatInr(booking.totalPaise)}</span>
              </div>

              {booking.status === 'CONFIRMED' && (
                <button
                  type="button"
                  className={styles.cancelAllBtn}
                  disabled={cancelBookingMutation.isPending}
                  onClick={() => cancelBookingMutation.mutate(booking.id)}
                >
                  Cancel Whole Booking
                </button>
              )}
            </div>

            <div className={styles.ticketList}>
              {booking.tickets.map((ticket) => {
                const isCancelled = ticket.status !== 'CONFIRMED';
                return (
                  <article
                    key={ticket.id}
                    className={`${styles.ticketStub} ${isCancelled ? styles.ticketCancelled : ''}`}
                  >
                    <div className={styles.ticketMain}>
                      <div className={styles.ticketTopRow}>
                        <div>
                          <Link to={`/events/${booking.eventSlug}`}>
                            <h2 className={styles.ticketEventTitle}>{booking.eventTitle}</h2>
                          </Link>
                          <p className={styles.ticketLineup}>{booking.artistLineup}</p>
                        </div>
                        <span
                          className={`${styles.statusStamp} ${
                            ticket.status === 'CONFIRMED'
                              ? ''
                              : ticket.status === 'CANCELLED'
                              ? styles.statusCancelled
                              : styles.statusSignal
                          }`}
                        >
                          {ticket.status}
                        </span>
                      </div>

                      <div className={styles.ticketDetailsGrid}>
                        <div>
                          <span className={styles.detailLabel}>Venue / City</span>
                          <span className={styles.detailValue}>
                            {booking.venueName} ({booking.city})
                          </span>
                        </div>
                        <div>
                          <span className={styles.detailLabel}>Showtime</span>
                          <span className={styles.detailValue}>
                            {formatShowDate(booking.eventDate)} · {formatShowTime(booking.eventDate)}
                          </span>
                        </div>
                        <div>
                          <span className={styles.detailLabel}>Seat</span>
                          <span className={styles.detailValue}>
                            {ticket.seatCode} · {ticket.sectionName}
                          </span>
                        </div>
                        <div>
                          <span className={styles.detailLabel}>Stub Price</span>
                          <span className={styles.detailValue}>{formatInr(ticket.pricePaise)}</span>
                        </div>
                      </div>
                    </div>

                    <div className={styles.stubRight}>
                      <QrStubCode value={ticket.qrPayload} size={102} />
                      <span className={styles.ticketCode}>{ticket.ticketCode}</span>
                      {ticket.status === 'CONFIRMED' && (
                        <button
                          type="button"
                          className={styles.cancelTicketBtn}
                          disabled={cancelTicketMutation.isPending}
                          onClick={() => cancelTicketMutation.mutate(ticket.id)}
                        >
                          Cancel Stub
                        </button>
                      )}
                    </div>
                  </article>
                );
              })}
            </div>
          </section>
        );
      })}
    </div>
  );
}
