import { useEffect, useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { api } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import type { EventStatus } from '../types/api';
import { formatInr, formatShowDate } from '../utils/format';
import styles from './AdminPage.module.css';

interface DraftSection {
  name: string;
  code: string;
  rowLabel: string;
  seatCount: number;
}

export function AdminPage() {
  const { user } = useAuth();
  const queryClient = useQueryClient();

  const isAdmin = user?.role === 'ADMIN';

  const salesQuery = useQuery({
    queryKey: ['adminSales'],
    queryFn: () => api.adminSales(),
    enabled: isAdmin,
  });

  const venuesQuery = useQuery({
    queryKey: ['venues'],
    queryFn: () => api.listVenues(),
    enabled: isAdmin,
  });

  // Create Venue state
  const [venueName, setVenueName] = useState('');
  const [venueCity, setVenueCity] = useState('Chennai');
  const [venueAddress, setVenueAddress] = useState('');
  const [sections, setSections] = useState<DraftSection[]>([
    { name: 'Front Pit', code: 'PIT', rowLabel: 'A', seatCount: 8 },
    { name: 'Floor', code: 'FLR', rowLabel: 'B', seatCount: 10 },
  ]);
  const [venueMsg, setVenueMsg] = useState<string | null>(null);
  const [venueErr, setVenueErr] = useState<string | null>(null);

  // Create Event state
  const [selectedVenueId, setSelectedVenueId] = useState('');
  const [eventTitle, setEventTitle] = useState('');
  const [artistLineup, setArtistLineup] = useState('');
  const [genre, setGenre] = useState('Indie Rock');
  const [posterTag, setPosterTag] = useState("TOUR '27");
  const [description, setDescription] = useState('');
  const [eventDateLocal, setEventDateLocal] = useState('2027-04-10T19:30');
  const [doorsLocal, setDoorsLocal] = useState('2027-04-10T18:15');
  const [eventStatus, setEventStatus] = useState<EventStatus>('PUBLISHED');
  const [tierPricesInr, setTierPricesInr] = useState<Record<string, number>>({});
  const [eventMsg, setEventMsg] = useState<string | null>(null);
  const [eventErr, setEventErr] = useState<string | null>(null);

  const selectedVenue = venuesQuery.data?.find((v) => v.id === selectedVenueId) ?? venuesQuery.data?.[0];

  useEffect(() => {
    if (!selectedVenueId && venuesQuery.data && venuesQuery.data.length > 0) {
      setSelectedVenueId(venuesQuery.data[0].id);
    }
  }, [selectedVenueId, venuesQuery.data]);

  useEffect(() => {
    if (!selectedVenue) return;
    setTierPricesInr((prev) => {
      const next: Record<string, number> = { ...prev };
      selectedVenue.sections.forEach((sec, idx) => {
        if (!next[sec.id]) {
          next[sec.id] = idx === 0 ? 1999 : idx === 1 ? 1399 : 899;
        }
      });
      return next;
    });
  }, [selectedVenue]);

  const createVenueMutation = useMutation({
    mutationFn: () =>
      api.adminCreateVenue({
        name: venueName,
        city: venueCity,
        address: venueAddress,
        sections: sections.map((s) => ({
          name: s.name,
          code: s.code,
          rows: [{ rowLabel: s.rowLabel, seatCount: Number(s.seatCount) }],
        })),
      }),
    onSuccess: (venue) => {
      setVenueErr(null);
      setVenueMsg(`Created venue "${venue.name}" (${venue.capacity} seats)`);
      setVenueName('');
      setVenueAddress('');
      setSelectedVenueId(venue.id);
      queryClient.invalidateQueries({ queryKey: ['venues'] });
    },
    onError: (err) => {
      setVenueMsg(null);
      setVenueErr(err instanceof Error ? err.message : 'Could not create venue');
    },
  });

  const createEventMutation = useMutation({
    mutationFn: () => {
      if (!selectedVenue) throw new Error('Select a venue first');
      return api.adminCreateEvent({
        venueId: selectedVenue.id,
        title: eventTitle,
        artistLineup,
        genre,
        description,
        posterTag,
        eventDate: new Date(eventDateLocal).toISOString(),
        doorsOpenAt: new Date(doorsLocal).toISOString(),
        status: eventStatus,
        priceTiers: selectedVenue.sections.map((sec) => ({
          sectionId: sec.id,
          tierName: sec.name,
          pricePaise: Math.max(100, Math.round((tierPricesInr[sec.id] ?? 999) * 100)),
        })),
      });
    },
    onSuccess: (created) => {
      setEventErr(null);
      setEventMsg(`Published "${created.title}" (${created.totalCapacity} seats)`);
      setEventTitle('');
      setArtistLineup('');
      setDescription('');
      queryClient.invalidateQueries({ queryKey: ['adminSales'] });
      queryClient.invalidateQueries({ queryKey: ['events'] });
    },
    onError: (err) => {
      setEventMsg(null);
      setEventErr(err instanceof Error ? err.message : 'Could not create event');
    },
  });

  const statusMutation = useMutation({
    mutationFn: ({ eventId, status }: { eventId: string; status: EventStatus }) =>
      api.adminUpdateEventStatus(eventId, status),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['adminSales'] });
      queryClient.invalidateQueries({ queryKey: ['events'] });
    },
  });

  if (!isAdmin) {
    return (
      <div className={styles.panel}>
        <h1 className={styles.title}>ADMIN PROMOTER DESK</h1>
        <p>Sign in with an ADMIN account (e.g. admin@gigstub.in) to manage venues, shows, and sales.</p>
        <Link to="/auth?next=/admin" className={styles.smallBtn}>
          Go to Sign In
        </Link>
      </div>
    );
  }

  const handleVenueSubmit = (e: FormEvent) => {
    e.preventDefault();
    createVenueMutation.mutate();
  };

  const handleEventSubmit = (e: FormEvent) => {
    e.preventDefault();
    createEventMutation.mutate();
  };

  return (
    <div>
      <div className={styles.head}>
        <h1 className={styles.title}>PROMOTER PRESS &amp; SALES DESK</h1>
        <p style={{ margin: '0.35rem 0 0' }}>
          Create venues with custom row layouts, launch priced shows, and monitor live box-office sales.
        </p>
      </div>

      <section className={styles.kpiGrid} aria-label="Sales overview">
        <div className={styles.kpiCard}>
          <span className={styles.kpiLabel}>Gross Box Office</span>
          <span className={styles.kpiValue}>
            {salesQuery.data ? formatInr(salesQuery.data.totalRevenuePaise) : '—'}
          </span>
        </div>
        <div className={styles.kpiCard}>
          <span className={styles.kpiLabel}>Confirmed Stubs</span>
          <span className={styles.kpiValue}>{salesQuery.data?.totalConfirmedTickets ?? '—'}</span>
        </div>
        <div className={styles.kpiCard}>
          <span className={styles.kpiLabel}>Cancelled Stubs</span>
          <span className={styles.kpiValue}>{salesQuery.data?.totalCancelledTickets ?? '—'}</span>
        </div>
        <div className={styles.kpiCard}>
          <span className={styles.kpiLabel}>Active Bills</span>
          <span className={styles.kpiValue}>{salesQuery.data?.totalEvents ?? '—'}</span>
        </div>
      </section>

      <div className={styles.panels}>
        <section className={styles.panel}>
          <h2 className={styles.panelTitle}>CREATE VENUE &amp; SEAT LAYOUT</h2>
          <form className={styles.formGrid} onSubmit={handleVenueSubmit}>
            <div className={styles.row2}>
              <div className={styles.field}>
                <label className={styles.label} htmlFor="venue-name">
                  Venue Name
                </label>
                <input
                  id="venue-name"
                  className={styles.input}
                  required
                  value={venueName}
                  onChange={(e) => setVenueName(e.target.value)}
                  placeholder="Sir Mutha Concert Hall"
                />
              </div>
              <div className={styles.field}>
                <label className={styles.label} htmlFor="venue-city">
                  City
                </label>
                <select
                  id="venue-city"
                  className={styles.select}
                  value={venueCity}
                  onChange={(e) => setVenueCity(e.target.value)}
                >
                  <option value="Chennai">Chennai</option>
                  <option value="Bengaluru">Bengaluru</option>
                  <option value="Hyderabad">Hyderabad</option>
                </select>
              </div>
            </div>

            <div className={styles.field}>
              <label className={styles.label} htmlFor="venue-addr">
                Address
              </label>
              <input
                id="venue-addr"
                className={styles.input}
                required
                value={venueAddress}
                onChange={(e) => setVenueAddress(e.target.value)}
                placeholder="Shenstone Park, Chetpet, Chennai"
              />
            </div>

            <div className={styles.subBox}>
              <div className={styles.subHead}>
                <span>Sections &amp; Rows</span>
                <button
                  type="button"
                  className={styles.smallBtn}
                  onClick={() =>
                    setSections((prev) => [
                      ...prev,
                      {
                        name: `Deck ${prev.length + 1}`,
                        code: `D${prev.length + 1}`,
                        rowLabel: String.fromCharCode(65 + prev.length),
                        seatCount: 8,
                      },
                    ])
                  }
                >
                  + Add Section
                </button>
              </div>

              {sections.map((sec, idx) => (
                <div key={idx} className={styles.row2}>
                  <input
                    className={styles.input}
                    required
                    value={sec.name}
                    placeholder="Section Name"
                    onChange={(e) =>
                      setSections((prev) =>
                        prev.map((item, i) => (i === idx ? { ...item, name: e.target.value } : item))
                      )
                    }
                  />
                  <div style={{ display: 'flex', gap: '0.4rem' }}>
                    <input
                      className={styles.input}
                      style={{ width: '72px' }}
                      required
                      value={sec.code}
                      placeholder="CODE"
                      onChange={(e) =>
                        setSections((prev) =>
                          prev.map((item, i) => (i === idx ? { ...item, code: e.target.value } : item))
                        )
                      }
                    />
                    <input
                      className={styles.input}
                      style={{ width: '54px' }}
                      required
                      value={sec.rowLabel}
                      placeholder="Row"
                      onChange={(e) =>
                        setSections((prev) =>
                          prev.map((item, i) => (i === idx ? { ...item, rowLabel: e.target.value } : item))
                        )
                      }
                    />
                    <input
                      className={styles.input}
                      style={{ width: '68px' }}
                      type="number"
                      min={1}
                      max={40}
                      required
                      value={sec.seatCount}
                      onChange={(e) =>
                        setSections((prev) =>
                          prev.map((item, i) =>
                            i === idx ? { ...item, seatCount: Number(e.target.value) } : item
                          )
                        )
                      }
                    />
                  </div>
                </div>
              ))}
            </div>

            {venueMsg && <div className={styles.noticeOk}>{venueMsg}</div>}
            {venueErr && <div className={styles.noticeErr}>{venueErr}</div>}

            <button type="submit" className={styles.submitBtn} disabled={createVenueMutation.isPending}>
              {createVenueMutation.isPending ? 'Saving Venue...' : 'Save Venue Layout'}
            </button>
          </form>
        </section>

        <section className={styles.panel}>
          <h2 className={styles.panelTitle}>PRESS NEW EVENT BILL</h2>
          <form className={styles.formGrid} onSubmit={handleEventSubmit}>
            <div className={styles.field}>
              <label className={styles.label} htmlFor="ev-venue">
                Venue
              </label>
              <select
                id="ev-venue"
                className={styles.select}
                value={selectedVenue?.id ?? ''}
                onChange={(e) => setSelectedVenueId(e.target.value)}
              >
                {venuesQuery.data?.map((v) => (
                  <option key={v.id} value={v.id}>
                    {v.name} ({v.city} · {v.capacity} seats)
                  </option>
                ))}
              </select>
            </div>

            <div className={styles.row2}>
              <div className={styles.field}>
                <label className={styles.label} htmlFor="ev-title">
                  Event Title
                </label>
                <input
                  id="ev-title"
                  className={styles.input}
                  required
                  value={eventTitle}
                  onChange={(e) => setEventTitle(e.target.value)}
                  placeholder="Skrat: Madras Garage Volume IV"
                />
              </div>
              <div className={styles.field}>
                <label className={styles.label} htmlFor="ev-tag">
                  Poster Tag
                </label>
                <input
                  id="ev-tag"
                  className={styles.input}
                  required
                  value={posterTag}
                  onChange={(e) => setPosterTag(e.target.value)}
                />
              </div>
            </div>

            <div className={styles.row2}>
              <div className={styles.field}>
                <label className={styles.label} htmlFor="ev-lineup">
                  Artist Lineup
                </label>
                <input
                  id="ev-lineup"
                  className={styles.input}
                  required
                  value={artistLineup}
                  onChange={(e) => setArtistLineup(e.target.value)}
                  placeholder="Skrat + Chaos + Tangents"
                />
              </div>
              <div className={styles.field}>
                <label className={styles.label} htmlFor="ev-genre">
                  Genre
                </label>
                <input
                  id="ev-genre"
                  className={styles.input}
                  required
                  value={genre}
                  onChange={(e) => setGenre(e.target.value)}
                />
              </div>
            </div>

            <div className={styles.row2}>
              <div className={styles.field}>
                <label className={styles.label} htmlFor="ev-doors">
                  Doors Open
                </label>
                <input
                  id="ev-doors"
                  type="datetime-local"
                  className={styles.input}
                  required
                  value={doorsLocal}
                  onChange={(e) => setDoorsLocal(e.target.value)}
                />
              </div>
              <div className={styles.field}>
                <label className={styles.label} htmlFor="ev-date">
                  Showtime
                </label>
                <input
                  id="ev-date"
                  type="datetime-local"
                  className={styles.input}
                  required
                  value={eventDateLocal}
                  onChange={(e) => setEventDateLocal(e.target.value)}
                />
              </div>
            </div>

            <div className={styles.field}>
              <label className={styles.label} htmlFor="ev-desc">
                Bill Notes
              </label>
              <textarea
                id="ev-desc"
                rows={2}
                className={styles.textarea}
                required
                value={description}
                onChange={(e) => setDescription(e.target.value)}
                placeholder="Two-hour full-rig live recording..."
              />
            </div>

            {selectedVenue && (
              <div className={styles.subBox}>
                <div className={styles.subHead}>
                  <span>Section Price Tiers (INR ₹)</span>
                  <select
                    className={styles.select}
                    value={eventStatus}
                    onChange={(e) => setEventStatus(e.target.value as EventStatus)}
                  >
                    <option value="PUBLISHED">PUBLISHED</option>
                    <option value="DRAFT">DRAFT</option>
                  </select>
                </div>
                {selectedVenue.sections.map((sec) => (
                  <div key={sec.id} className={styles.row2}>
                    <span className="mono" style={{ alignSelf: 'center', fontSize: '0.82rem' }}>
                      [{sec.code}] {sec.name}
                    </span>
                    <input
                      type="number"
                      min={100}
                      className={styles.input}
                      value={tierPricesInr[sec.id] ?? 999}
                      onChange={(e) =>
                        setTierPricesInr((prev) => ({
                          ...prev,
                          [sec.id]: Number(e.target.value),
                        }))
                      }
                    />
                  </div>
                ))}
              </div>
            )}

            {eventMsg && <div className={styles.noticeOk}>{eventMsg}</div>}
            {eventErr && <div className={styles.noticeErr}>{eventErr}</div>}

            <button type="submit" className={styles.submitBtn} disabled={createEventMutation.isPending}>
              {createEventMutation.isPending ? 'Publishing Show...' : 'Publish Show'}
            </button>
          </form>
        </section>
      </div>

      <section className={styles.tableWrap} aria-label="Per-event sales breakdown">
        <table className={styles.table}>
          <thead>
            <tr>
              <th>Show</th>
              <th>City / Venue</th>
              <th>Date</th>
              <th>Status</th>
              <th>Sold / Cap</th>
              <th>Revenue</th>
            </tr>
          </thead>
          <tbody>
            {salesQuery.data?.events.map((row) => (
              <tr key={row.eventId}>
                <td>
                  <Link to={`/events/${row.slug}`} style={{ fontWeight: 700, textDecoration: 'underline' }}>
                    {row.title}
                  </Link>
                </td>
                <td>
                  {row.city} · {row.venueName}
                </td>
                <td className="mono">{formatShowDate(row.eventDate)}</td>
                <td>
                  <select
                    className={styles.select}
                    value={row.status}
                    disabled={statusMutation.isPending}
                    onChange={(e) =>
                      statusMutation.mutate({
                        eventId: row.eventId,
                        status: e.target.value as EventStatus,
                      })
                    }
                  >
                    <option value="PUBLISHED">PUBLISHED</option>
                    <option value="DRAFT">DRAFT</option>
                    <option value="CANCELLED">CANCELLED</option>
                  </select>
                </td>
                <td className="mono">
                  {row.confirmedTickets} / {row.totalCapacity}
                </td>
                <td className="mono">{formatInr(row.revenuePaise)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </section>
    </div>
  );
}
