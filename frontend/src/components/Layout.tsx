import { useState, type ReactNode } from 'react';
import { Link, NavLink, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';
import { CloseIcon, MenuIcon } from './Icons';
import styles from './Layout.module.css';

export function Layout({ children }: { children: ReactNode }) {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const [menuOpen, setMenuOpen] = useState(false);

  const handleLogout = () => {
    logout();
    setMenuOpen(false);
    navigate('/');
  };

  return (
    <div className={styles.shell}>
      <header className={styles.masthead}>
        <div className={styles.mastheadInner}>
          <div className={styles.brandGroup}>
            <Link to="/" className={styles.brandLink} onClick={() => setMenuOpen(false)}>
              <span className={styles.overprintMark} aria-hidden="true">
                <span className={styles.overprintRed} />
                <span className={styles.overprintBlue} />
              </span>
              <span className={styles.wordmark}>GIGSTUB</span>
            </Link>
            <span className={styles.editionTag}>SOUTH CIRCUIT · CHN / BLR / HYD</span>
          </div>

          <button
            type="button"
            className={styles.mobileToggle}
            aria-label="Toggle navigation"
            onClick={() => setMenuOpen((prev) => !prev)}
          >
            {menuOpen ? <CloseIcon /> : <MenuIcon />}
          </button>

          <nav className={`${styles.nav} ${menuOpen ? styles.navOpen : ''}`}>
            <NavLink
              to="/"
              end
              className={({ isActive }) =>
                `${styles.navLink} ${isActive ? styles.navLinkActive : ''}`
              }
              onClick={() => setMenuOpen(false)}
            >
              Shows
            </NavLink>

            <NavLink
              to="/tickets"
              className={({ isActive }) =>
                `${styles.navLink} ${isActive ? styles.navLinkActive : ''}`
              }
              onClick={() => setMenuOpen(false)}
            >
              My Tickets
            </NavLink>

            {user?.role === 'ADMIN' && (
              <NavLink
                to="/admin"
                className={({ isActive }) =>
                  `${styles.navLink} ${isActive ? styles.navLinkActive : ''}`
                }
                onClick={() => setMenuOpen(false)}
              >
                Admin Desk
              </NavLink>
            )}

            {user ? (
              <>
                <span className={styles.userChip}>
                  {user.fullName.split(' ')[0].toUpperCase()} · {user.role}
                </span>
                <button type="button" className={styles.logoutBtn} onClick={handleLogout}>
                  Sign Out
                </button>
              </>
            ) : (
              <Link to="/auth" className={styles.authBtn} onClick={() => setMenuOpen(false)}>
                Sign In
              </Link>
            )}
          </nav>
        </div>
      </header>

      <main className={styles.main}>{children}</main>

      <footer className={styles.footer}>
        <div className={styles.footerInner}>
          <span>GIGSTUB BOX OFFICE · ATOMIC REDIS NX + POSTGRES 16</span>
          <span>
            <a href="/swagger-ui.html" target="_blank" rel="noreferrer" className={styles.footerLink}>
              OPENAPI / SWAGGER
            </a>
          </span>
        </div>
      </footer>
    </div>
  );
}
