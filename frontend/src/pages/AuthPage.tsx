import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { useSession } from '../auth/SessionContext';
import { Logo } from '../components/Layout';
import { SUPPORT_EMAIL, SUPPORT_MAILTO } from '../config';
import { ApiError } from '../services/api';

export default function AuthPage() {
  const { login, register } = useSession();
  const [mode, setMode] = useState<'login' | 'register'>('login');
  const [email, setEmail] = useState('');
  const [name, setName] = useState('');
  const [password, setPassword] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

  async function submit(e: FormEvent) {
    e.preventDefault();
    if (busy) return;
    setBusy(true);
    setError(null);
    setFieldErrors({});
    try {
      if (mode === 'login') await login(email.trim(), password);
      else await register(email.trim(), name.trim(), password);
    } catch (err) {
      if (err instanceof ApiError) { setError(err.message); setFieldErrors(err.fieldErrors ?? {}); }
      else setError('Something went wrong. Please try again.');
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="auth">
      <section className="auth-art" aria-hidden="true">
        <Logo />
        <h1>Answers you can <mark>verify</mark>.</h1>
        <p>Upload your documents. Ask in plain language. Every answer points to the exact page it came from — and when the documents don’t say, KnowSphere tells you so.</p>
        <ul>
          <li>Private by design: your documents stay in your spaces.</li>
          <li>Cited answers, never invented ones.</li>
          <li>PDF, Word and text files.</li>
        </ul>
      </section>
      <section className="auth-card">
        <h2>{mode === 'login' ? 'Welcome back' : 'Create your account'}</h2>
        <form onSubmit={submit} noValidate>
          {mode === 'register' && (
            <label>Your name
              <input value={name} onChange={(e) => setName(e.target.value)} autoComplete="name" maxLength={80} required />
              {fieldErrors.displayName && <span className="field-error">{fieldErrors.displayName}</span>}
            </label>
          )}
          <label>E-mail
            <input type="email" value={email} onChange={(e) => setEmail(e.target.value)} autoComplete="email" maxLength={254} required />
            {fieldErrors.email && <span className="field-error">{fieldErrors.email}</span>}
          </label>
          <label>Password
            <input type="password" value={password} onChange={(e) => setPassword(e.target.value)} maxLength={72}
              autoComplete={mode === 'login' ? 'current-password' : 'new-password'} required />
            {mode === 'register' && <span className="hint">At least 10 characters, with letters and numbers.</span>}
            {fieldErrors.password && <span className="field-error">{fieldErrors.password}</span>}
          </label>
          {error && <div className="notice notice-error" role="alert">{error}</div>}
          <button className="btn btn-primary" disabled={busy || !email || !password || (mode === 'register' && !name)}>
            {busy ? 'Please wait…' : mode === 'login' ? 'Sign in' : 'Create account'}
          </button>
        </form>
        <p className="switch">
          {mode === 'login' ? 'New here?' : 'Already registered?'}{' '}
          <button className="link" onClick={() => { setMode(mode === 'login' ? 'register' : 'login'); setError(null); setFieldErrors({}); }}>
            {mode === 'login' ? 'Create an account' : 'Sign in'}
          </button>
        </p>
        <p className="muted small">Trouble signing in? <Link to="/help">Contact support</Link> or write to <a href={SUPPORT_MAILTO}>{SUPPORT_EMAIL}</a>.</p>
      </section>
    </div>
  );
}
