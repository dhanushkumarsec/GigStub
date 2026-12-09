import { useState, type FormEvent } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { api } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import styles from './AuthPage.module.css';

export function AuthPage() {
  const [mode, setMode] = useState<'login' | 'register'>('login');
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  const { setSession } = useAuth();
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const nextPath = searchParams.get('next') || '/';

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setError(null);
    setSubmitting(true);
    try {
      const res =
        mode === 'login'
          ? await api.login({ email, password })
          : await api.register({ fullName, email, password });
      setSession(res);
      navigate(nextPath, { replace: true });
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Authentication failed');
    } finally {
      setSubmitting(false);
    }
  };

  const quickFill = (demoEmail: string, demoPassword: string) => {
    setMode('login');
    setEmail(demoEmail);
    setPassword(demoPassword);
    setError(null);
  };

  return (
    <div className={styles.wrap}>
      <div className={styles.tabs}>
        <button
          type="button"
          className={`${styles.tabBtn} ${mode === 'login' ? styles.tabActive : ''}`}
          onClick={() => {
            setMode('login');
            setError(null);
          }}
        >
          Sign In
        </button>
        <button
          type="button"
          className={`${styles.tabBtn} ${mode === 'register' ? styles.tabActive : ''}`}
          onClick={() => {
            setMode('register');
            setError(null);
          }}
        >
          Create Account
        </button>
      </div>

      <h1 className={styles.heading}>
        {mode === 'login' ? 'BOX OFFICE SIGN IN' : 'NEW LISTENER PASS'}
      </h1>
      <p className={styles.sub}>
        {mode === 'login'
          ? 'Sign in to hold seats for five minutes and issue QR stubs.'
          : 'Create a GigStub pass to lock floor seats and manage ticket stubs.'}
      </p>

      <form className={styles.form} onSubmit={handleSubmit}>
        {mode === 'register' && (
          <div className={styles.field}>
            <label className={styles.label} htmlFor="full-name">
              Full Name
            </label>
            <input
              id="full-name"
              type="text"
              required
              minLength={2}
              className={styles.input}
              value={fullName}
              onChange={(e) => setFullName(e.target.value)}
              placeholder="Meenakshi Sundaram"
            />
          </div>
        )}

        <div className={styles.field}>
          <label className={styles.label} htmlFor="auth-email">
            Email Address
          </label>
          <input
            id="auth-email"
            type="email"
            required
            className={styles.input}
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            placeholder="listener@gigstub.in"
          />
        </div>

        <div className={styles.field}>
          <label className={styles.label} htmlFor="auth-password">
            Password
          </label>
          <input
            id="auth-password"
            type="password"
            required
            minLength={8}
            className={styles.input}
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            placeholder="Minimum 8 characters"
          />
        </div>

        {error && (
          <div className={styles.errorBox} role="alert">
            {error}
          </div>
        )}

        <button type="submit" className={styles.submitBtn} disabled={submitting}>
          {submitting ? 'Authenticating...' : mode === 'login' ? 'Enter Box Office' : 'Issue Pass'}
        </button>
      </form>

      <div className={styles.demoBox}>
        <p className={styles.demoTitle}>Seeded Demo Credentials (One-Click Fill)</p>
        <div className={styles.demoRow}>
          <button
            type="button"
            className={styles.demoBtn}
            onClick={() => quickFill('fan@gigstub.in', 'Fan@GigStub2026!')}
          >
            Fan (USER)
          </button>
          <button
            type="button"
            className={styles.demoBtn}
            onClick={() => quickFill('admin@gigstub.in', 'Admin@GigStub2026!')}
          >
            Promoter (ADMIN)
          </button>
        </div>
      </div>
    </div>
  );
}
