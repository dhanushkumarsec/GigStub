import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { api } from '../api/client';
import { ArrowRightIcon, CalendarIcon, PinIcon, SearchIcon, TicketIcon } from '../components/Icons';
import { formatInr, formatShowDate, formatShowTime } from '../utils/format';
import styles from './ShowsPage.module.css';

const CITIES = ['', 'Chennai', 'Bengaluru', 'Hyderabad'] as const;
const TILT_CLASSES = [styles.tiltA, styles.tiltB, styles.tiltC, styles.tiltD];

export function ShowsPage() {
  const [search, setSearch] = useState('');
  const [city, setCity] = useState('');
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');
  const [page, setPage] = useState(0);

  const queryParams = {
    q: search.trim() || undefined,
    city: city || undefined,
    fromDate: fromDate ? new Date(`${fromDate}T00:00:00`).toISOString() : undefined,
    toDate: toDate ? new Date(`${toDate}T23:59:59`).toISOString() : undefined,
    page,
    size: 6,
  };

  const { data, isLoading, isError, error, refetch } = useQuery({
    queryKey: ['events', queryParams],
    queryFn: () => api.listEvents(queryParams),
  });

  const handleCitySelect = (selectedCity: string) => {
    setCity(selectedCity);
    setPage(0);
  };

  const resetFilters = () => {
    setSearch('');
    setCity('');
    setFromDate('');
    setToDate('');
    setPage(0);
  };

  return (
    <div>
      <section className={styles.billboard}>
        <div>
          <h1 className={styles.billboardTitle}>SOUTHERN CIRCUIT CONCERT BILLS</h1>
          <p className={styles.billboardCopy}>
            Hand-picked rooms across Chennai, Bengaluru, and Hyderabad. Lock your square on the
            floor map for five minutes while you settle the stub — zero double-bookings, instant
            QR dispatch.
          </p>
        </div>

        <div className={styles.billboardLedger}>
          <div className={styles.overprintStampWrap} aria-hidden="true">
            <span className={styles.stampBlockSignal}>SCREEN PRINTED</span>
            <span className={styles.stampBlockCobalt}>BOX OFFICE &apos;27</span>
          </div>

          <div className={styles.ledgerStats}>
            <div className={styles.ledgerCell}>
              <span className={styles.ledgerLabel}>Shows</span>
              <span className={styles.ledgerValue}>{data?.totalElements ?? '—'}</span>
            </div>
            <div className={styles.ledgerCell}>
              <span className={styles.ledgerLabel}>Cities</span>
              <span className={styles.ledgerValue}>03</span>
            </div>
            <div className={styles.ledgerCell}>
              <span className={styles.ledgerLabel}>Hold TTL</span>
              <span className={styles.ledgerValue}>05M</span>
            </div>
          </div>
        </div>
      </section>

      <section className={styles.filters} aria-label="Filter shows">
        <div className={styles.fieldGroup}>
          <label className={styles.fieldLabel} htmlFor="show-search">
            Artist, Venue, or Genre
          </label>
          <div className={styles.searchWrap}>
            <SearchIcon />
            <input
              id="show-search"
              type="search"
              className={styles.searchInput}
              placeholder="Agam, Humming Tree, Hip-Hop..."
              value={search}
              onChange={(e) => {
                setSearch(e.target.value);
                setPage(0);
              }}
            />
          </div>
        </div>

        <div className={styles.fieldGroup}>
          <label className={styles.fieldLabel} htmlFor="from-date">
            From Date
          </label>
          <input
            id="from-date"
            type="date"
            className={styles.dateInput}
            value={fromDate}
            onChange={(e) => {
              setFromDate(e.target.value);
              setPage(0);
            }}
          />
        </div>

        <div className={styles.fieldGroup}>
          <label className={styles.fieldLabel} htmlFor="to-date">
            To Date
          </label>
          <input
            id="to-date"
            type="date"
            className={styles.dateInput}
            value={toDate}
            onChange={(e) => {
              setToDate(e.target.value);
              setPage(0);
            }}
          />
        </div>

        <button type="button" className={styles.resetBtn} onClick={resetFilters}>
          Clear
        </button>

        <div className={styles.cityBar}>
          {CITIES.map((c) => {
            const label = c || 'All Cities';
            const active = city === c;
            return (
              <button
                key={label}
                type="button"
                className={`${styles.cityPill} ${active ? styles.cityPillActive : ''}`}
                onClick={() => handleCitySelect(c)}
              >
                {label}
              </button>
            );
          })}
        </div>
      </section>

      {isLoading && (
        <div className={styles.posterGrid} aria-label="Loading shows">
          {Array.from({ length: 6 }).map((_, idx) => (
            <div key={idx} className={styles.skeletonCard} />
          ))}
        </div>
      )}

      {isError && (
        <div className={styles.stateBox} role="alert">
          <h2 className={styles.stateTitle}>BOX OFFICE FEED INTERRUPTED</h2>
          <p>{error instanceof Error ? error.message : 'Could not fetch event schedule.'}</p>
          <button type="button" className={styles.retryBtn} onClick={() => refetch()}>
            Retry Press Feed
          </button>
        </div>
      )}

      {!isLoading && !isError && data && data.content.length === 0 && (
        <div className={styles.stateBox}>
          <h2 className={styles.stateTitle}>NO BILLS MATCH THIS FILTER</h2>
          <p>Try widening the date range or switching back to all southern circuit cities.</p>
          <button type="button" className={styles.retryBtn} onClick={resetFilters}>
            Show All Gigs
          </button>
        </div>
      )}

      {!isLoading && !isError && data && data.content.length > 0 && (
        <>
          <div className={styles.posterGrid}>
            {data.content.map((ev, index) => (
              <article
                key={ev.id}
                className={`${styles.posterCard} ${TILT_CLASSES[index % TILT_CLASSES.length]}`}
              >
                <div>
                  <div className={styles.cardHeader}>
                    <div className={styles.tagOverprint}>
                      <span className={styles.tagPrimary}>{ev.posterTag}</span>
                      <span className={styles.tagAccent} aria-hidden="true" />
                    </div>
                    <span className={styles.cityBadge}>{ev.city}</span>
                  </div>

                  <h2 className={styles.posterTitle}>{ev.title}</h2>
                  <p className={styles.lineup}>{ev.artistLineup}</p>

                  <div className={styles.metaStack}>
                    <div className={styles.metaRow}>
                      <CalendarIcon />
                      <span>
                        {formatShowDate(ev.eventDate)} · {formatShowTime(ev.eventDate)}
                      </span>
                    </div>
                    <div className={styles.metaRow}>
                      <PinIcon />
                      <span>{ev.venueName}</span>
                    </div>
                    <div className={styles.metaRow}>
                      <TicketIcon />
                      <span>
                        {ev.availableSeats} / {ev.totalCapacity} SEATS LEFT · {ev.genre.toUpperCase()}
                      </span>
                    </div>
                  </div>
                </div>

                <div className={styles.cardFooter}>
                  <div>
                    <span className={styles.priceLabel}>Stub Range</span>
                    <span className={styles.priceValue}>
                      {formatInr(ev.minPricePaise)} – {formatInr(ev.maxPricePaise)}
                    </span>
                  </div>

                  <Link to={`/events/${ev.slug}`} className={styles.stubCta}>
                    Pick Seats <ArrowRightIcon />
                  </Link>
                </div>
              </article>
            ))}
          </div>

          <div className={styles.pagination}>
            <button
              type="button"
              className={styles.pageBtn}
              disabled={!data.hasPrevious}
              onClick={() => setPage((p) => Math.max(0, p - 1))}
            >
              Prev Bill
            </button>
            <span>
              PAGE {data.page + 1} OF {Math.max(1, data.totalPages)} · {data.totalElements} SHOWS
            </span>
            <button
              type="button"
              className={styles.pageBtn}
              disabled={!data.hasNext}
              onClick={() => setPage((p) => p + 1)}
            >
              Next Bill
            </button>
          </div>
        </>
      )}
    </div>
  );
}
