import { useEffect, useMemo, useRef, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api, ApiClientError, seatStreamUrl } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { ArrowRightIcon, CalendarIcon, ClockIcon, PinIcon } from '../components/Icons';
import type { BookingResponse, SeatNode } from '../types/api';
import { formatCountdown, formatInr, formatShowDate, formatShowTime } from '../utils/format';
import styles from './EventDetailPage.module.css';

export function EventDetailPage() {
  const { idOrSlug = '' } = useParams();
  const { user } = useAuth();
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  const [sseConnected, setSseConnected] = useState(false);
  const [secondsLeft, setSecondsLeft] = useState(0);
  const [actionError, setActionError] = useState<string | null>(null);
  const [paymentToken, setPaymentToken] = useState('tok_visa_4242');
  const [confirmedBooking, setConfirmedBooking] = useState<BookingResponse | null>(null);
  const idempotencyKeyRef = useRef<string>(crypto.randomUUID());

  const eventQuery = useQuery({
    queryKey: ['event', idOrSlug],
    queryFn: () => api.getEvent(idOrSlug),
    enabled: Boolean(idOrSlug),
  });

  const eventId = eventQuery.data?.id;

  const seatMapQuery = useQuery({
    queryKey: ['seatMap', eventId, user?.id ?? 'anon'],
    queryFn: () => api.getSeatMap(eventId!),
    enabled: Boolean(eventId),
  });

  // Sync hold countdown timer from server TTL
  useEffect(() => {
    if (!seatMapQuery.data) return;
    if (seatMapQuery.data.myHeldSeatIds.length === 0) {
      setSecondsLeft(0);
    } else if (seatMapQuery.data.holdExpiresInSeconds > 0) {
      setSecondsLeft(seatMapQuery.data.holdExpiresInSeconds);
    }
  }, [seatMapQuery.data]);

  // Tick 1s countdown and resync seat map when hold expires
  useEffect(() => {
    if (secondsLeft <= 0) return;
    const timer = window.setInterval(() => {
      setSecondsLeft((prev) => {
        if (prev <= 1) {
          if (eventId) {
            queryClient.invalidateQueries({ queryKey: ['seatMap', eventId] });
          }
          return 0;
        }
        return prev - 1;
      });
    }, 1000);
    return () => window.clearInterval(timer);
  }, [secondsLeft, eventId, queryClient]);

  // Real-time SSE seat updates backed by Redis Pub/Sub
  useEffect(() => {
    if (!eventId) return;
    const es = new EventSource(seatStreamUrl(eventId));

    const handleConnected = () => setSseConnected(true);
    const handleSeatUpdate = () => {
      queryClient.invalidateQueries({ queryKey: ['seatMap', eventId] });
      queryClient.invalidateQueries({ queryKey: ['event', idOrSlug] });
    };

    es.addEventListener('connected', handleConnected);
    es.addEventListener('seat-update', handleSeatUpdate);
    es.onerror = () => setSseConnected(false);

    return () => {
      es.close();
      setSseConnected(false);
    };
  }, [eventId, idOrSlug, queryClient]);

  const holdMutation = useMutation({
    mutationFn: (seatId: string) => api.holdSeat(eventId!, seatId),
    onSuccess: (res) => {
      setActionError(null);
      setConfirmedBooking(null);
      setSecondsLeft(res.expiresInSeconds);
      idempotencyKeyRef.current = crypto.randomUUID();
      queryClient.invalidateQueries({ queryKey: ['seatMap', eventId] });
    },
    onError: (err) => {
      setActionError(err instanceof Error ? err.message : 'Unable to hold seat');
      queryClient.invalidateQueries({ queryKey: ['seatMap', eventId] });
    },
  });

  const releaseMutation = useMutation({
    mutationFn: (seatId: string) => api.releaseSeat(eventId!, seatId),
    onSuccess: () => {
      setActionError(null);
      idempotencyKeyRef.current = crypto.randomUUID();
      queryClient.invalidateQueries({ queryKey: ['seatMap', eventId] });
    },
    onError: (err) => {
      setActionError(err instanceof Error ? err.message : 'Unable to release seat');
    },
  });

  const bookingMutation = useMutation({
    mutationFn: (seatIds: string[]) =>
      api.createBooking(idempotencyKeyRef.current, {
        eventId: eventId!,
        seatIds,
        paymentMethodToken: paymentToken,
      }),
    onSuccess: (booking) => {
      setActionError(null);
      setConfirmedBooking(booking);
      setSecondsLeft(0);
      idempotencyKeyRef.current = crypto.randomUUID();
      queryClient.invalidateQueries({ queryKey: ['seatMap', eventId] });
      queryClient.invalidateQueries({ queryKey: ['event', idOrSlug] });
      queryClient.invalidateQueries({ queryKey: ['myBookings'] });
    },
    onError: (err) => {
      if (err instanceof ApiClientError && err.status === 402) {
        // Payment declined: regenerate idempotency key for a clean retry after re-holding
        idempotencyKeyRef.current = crypto.randomUUID();
        queryClient.invalidateQueries({ queryKey: ['seatMap', eventId] });
      }
      setActionError(err instanceof Error ? err.message : 'Checkout failed');
    },
  });

  const heldSeatDetails = useMemo(() => {
    if (!seatMapQuery.data) return [];
    const items: Array<{ seatId: string; seatCode: string; sectionName: string; pricePaise: number }> = [];
    for (const sec of seatMapQuery.data.sections) {
      for (const row of sec.rows) {
        for (const seat of row.seats) {
          if (seat.status === 'MINE') {
            items.push({
              seatId: seat.seatId,
              seatCode: seat.seatCode,
              sectionName: sec.sectionName,
              pricePaise: sec.pricePaise,
            });
          }
        }
      }
    }
    return items;
  }, [seatMapQuery.data]);

  const totalPaise = useMemo(
    () => heldSeatDetails.reduce((acc, s) => acc + s.pricePaise, 0),
    [heldSeatDetails]
  );

  const handleSeatClick = (seat: SeatNode) => {
    if (!user) {
      navigate(`/auth?next=${encodeURIComponent(`/events/${idOrSlug}`)}`);
      return;
    }
    if (seat.status === 'FREE') {
      holdMutation.mutate(seat.seatId);
    } else if (seat.status === 'MINE') {
      releaseMutation.mutate(seat.seatId);
    }
  };

  if (eventQuery.isLoading) {
    return <div className={styles.skeletonPanel} aria-label="Loading show details" />;
  }

  if (eventQuery.isError || !eventQuery.data) {
    return (
      <div className={styles.mapPanel} role="alert">
        <h1 className={styles.title}>SHOW BILL NOT FOUND</h1>
        <p>{eventQuery.error instanceof Error ? eventQuery.error.message : 'Unable to load event.'}</p>
        <Link to="/" className={styles.backLink}>
          Back to Shows
        </Link>
      </div>
    );
  }

  const ev = eventQuery.data;

  return (
    <div>
      <Link to="/" className={styles.backLink}>
        Back to Bills
      </Link>

      <section className={styles.headerBill}>
        <div>
          <div className={styles.tagRow}>
            <span className={styles.tagSignal}>{ev.posterTag}</span>
            <span className={styles.tagCobalt}>{ev.genre}</span>
            <span className={styles.sseBadge}>
              <span className={sseConnected ? styles.sseDotLive : styles.sseDotWait} />
              {sseConnected ? 'LIVE SSE STREAM' : 'SYNCING STREAM'}
            </span>
          </div>
          <h1 className={styles.title}>{ev.title}</h1>
          <p className={styles.lineup}>{ev.artistLineup}</p>
          <p className={styles.description}>{ev.description}</p>
        </div>

        <aside className={styles.venueBox}>
          <div>
            <div className={styles.venueLine}>
              <CalendarIcon />
              <span>
                {formatShowDate(ev.eventDate)} · SHOW {formatShowTime(ev.eventDate)}
              </span>
            </div>
            <div className={styles.venueLine} style={{ marginTop: '0.45rem' }}>
              <ClockIcon />
              <span>DOORS OPEN {formatShowTime(ev.doorsOpenAt)}</span>
            </div>
            <div className={styles.venueLine} style={{ marginTop: '0.45rem' }}>
              <PinIcon />
              <span>
                {ev.venue.name}, {ev.venue.address}
              </span>
            </div>
          </div>

          <div className={styles.tierTable}>
            {ev.priceTiers.map((tier) => (
              <div key={tier.id} className={styles.tierRow}>
                <span>
                  [{tier.sectionCode}] {tier.tierName.toUpperCase()}
                </span>
                <span>{formatInr(tier.pricePaise)}</span>
              </div>
            ))}
          </div>
        </aside>
      </section>

      <div className={styles.workspace}>
        <section className={styles.mapPanel} aria-label="Interactive seat map">
          <div className={styles.stageBanner}>STAGE RIG — AUDIO FRONT</div>

          <div className={styles.legend}>
            <span className={styles.legendItem}>
              <span className={`${styles.swatch} ${styles.swatchFree}`} /> Free
            </span>
            <span className={styles.legendItem}>
              <span className={`${styles.swatch} ${styles.swatchMine}`} /> Held By You
            </span>
            <span className={styles.legendItem}>
              <span className={`${styles.swatch} ${styles.swatchHeld}`} /> Held (Other)
            </span>
            <span className={styles.legendItem}>
              <span className={`${styles.swatch} ${styles.swatchBooked}`} /> Booked
            </span>
          </div>

          {seatMapQuery.isLoading && <div className={styles.skeletonPanel} />}

          {seatMapQuery.isError && (
            <div className={styles.noticeError} role="alert">
              Could not load live seat availability.
            </div>
          )}

          {seatMapQuery.data?.sections.map((section) => (
            <div key={section.sectionId} className={styles.sectionBlock}>
              <div className={styles.sectionHead}>
                <h2 className={styles.sectionTitle}>
                  {section.sectionName} ({section.sectionCode})
                </h2>
                <span className={styles.sectionPrice}>{formatInr(section.pricePaise)}</span>
              </div>

              <div className={styles.rowsWrap}>
                {section.rows.map((row) => (
                  <div key={row.rowLabel} className={styles.seatRow}>
                    <span className={styles.rowLabel}>{row.rowLabel}</span>
                    <div className={styles.seatsLine}>
                      {row.seats.map((seat) => {
                        const cls =
                          seat.status === 'MINE'
                            ? styles.seatMine
                            : seat.status === 'HELD'
                            ? styles.seatHeld
                            : seat.status === 'BOOKED'
                            ? styles.seatBooked
                            : styles.seatFree;
                        const label = `${row.rowLabel}${seat.seatNumber}`;
                        const disabled =
                          seat.status === 'HELD' ||
                          seat.status === 'BOOKED' ||
                          holdMutation.isPending ||
                          releaseMutation.isPending;

                        return (
                          <button
                            key={seat.seatId}
                            type="button"
                            className={`${styles.seatBtn} ${cls}`}
                            disabled={disabled}
                            onClick={() => handleSeatClick(seat)}
                            title={`${seat.seatCode} · ${seat.status} · ${formatInr(section.pricePaise)}`}
                            aria-label={`Seat ${seat.seatCode} (${seat.status})`}
                          >
                            {seat.status === 'HELD' ? '' : label}
                          </button>
                        );
                      })}
                    </div>
                  </div>
                ))}
              </div>
            </div>
          ))}
        </section>

        <aside className={styles.checkoutPanel}>
          <div className={styles.checkoutTop}>
            <h2 className={styles.checkoutHeading}>YOUR STUB CART</h2>
            <span className={`${styles.timerBox} ${secondsLeft === 0 ? styles.timerIdle : ''}`}>
              <ClockIcon />
              {secondsLeft > 0 ? formatCountdown(secondsLeft) : '05:00'}
            </span>
          </div>

          {confirmedBooking ? (
            <div className={styles.successStub}>
              <h3 className={styles.successTitle}>STUB ISSUED · {confirmedBooking.bookingCode}</h3>
              <p className="mono" style={{ fontSize: '0.82rem', margin: 0 }}>
                REF: {confirmedBooking.gatewayRef} · {confirmedBooking.tickets.length} TICKET(S) ·{' '}
                {formatInr(confirmedBooking.totalPaise)}
              </p>
              <Link to="/tickets" className={styles.viewTicketsLink}>
                Open My Tickets &amp; QR <ArrowRightIcon />
              </Link>
            </div>
          ) : (
            <>
              {!user && (
                <div className={styles.noticeInfo} style={{ marginBottom: '0.9rem', marginTop: 0 }}>
                  Click any free seat to sign in and lock a 5-minute Redis NX hold (up to 6 seats).
                </div>
              )}

              {heldSeatDetails.length === 0 ? (
                <p style={{ margin: '0 0 1rem', fontSize: '0.92rem' }}>
                  No seats locked yet. Select up to 6 free squares on the venue map to begin your
                  5-minute hold countdown.
                </p>
              ) : (
                <div className={styles.seatList}>
                  {heldSeatDetails.map((s) => (
                    <div key={s.seatId} className={styles.heldItem}>
                      <span>
                        {s.seatCode} · {s.sectionName}
                      </span>
                      <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
                        <span>{formatInr(s.pricePaise)}</span>
                        <button
                          type="button"
                          className={styles.releaseBtn}
                          onClick={() => releaseMutation.mutate(s.seatId)}
                          disabled={releaseMutation.isPending}
                        >
                          Drop
                        </button>
                      </div>
                    </div>
                  ))}
                </div>
              )}

              <div className={styles.totalLine}>
                <span>TOTAL DUE (INR)</span>
                <span className={styles.totalAmount}>{formatInr(totalPaise)}</span>
              </div>

              <label className={styles.paySelectLabel} htmlFor="mock-payment-token">
                Mock Payment Gateway Mode
              </label>
              <select
                id="mock-payment-token"
                className={styles.paySelect}
                value={paymentToken}
                onChange={(e) => setPaymentToken(e.target.value)}
              >
                <option value="tok_visa_4242">UPI / Visa · Approved (tok_visa_4242)</option>
                <option value="tok_fail">Simulate Declined Card (tok_fail)</option>
                <option value="tok_timeout">Simulate Gateway Timeout (tok_timeout)</option>
              </select>

              <button
                type="button"
                className={styles.confirmBtn}
                disabled={heldSeatDetails.length === 0 || bookingMutation.isPending}
                onClick={() => bookingMutation.mutate(heldSeatDetails.map((s) => s.seatId))}
              >
                {bookingMutation.isPending
                  ? 'Settling Payment...'
                  : `Confirm & Pay ${totalPaise > 0 ? formatInr(totalPaise) : ''}`}
              </button>

              {actionError && (
                <div className={styles.noticeError} role="alert">
                  {actionError}
                </div>
              )}
            </>
          )}
        </aside>
      </div>
    </div>
  );
}
