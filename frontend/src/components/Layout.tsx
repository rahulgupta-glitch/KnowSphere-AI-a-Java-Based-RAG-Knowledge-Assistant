import { NavLink, Outlet } from 'react-router-dom';
import { useSession } from '../auth/SessionContext';
import { SUPPORT_EMAIL, SUPPORT_MAILTO } from '../config';

export function Logo() {
  return (
    <span className="logo" aria-hidden="true">
      <svg viewBox="0 0 32 32" width="28" height="28"><rect width="32" height="32" rx="8" fill="currentColor" /><path d="M9 8h4v7l7-7h5l-8 8.5L25 24h-5l-7-7.5V24H9z" fill="#FFD84D" /></svg>
    </span>
  );
}

export default function Layout() {
  const { user, spaces, space, setSpaceId, logout } = useSession();
  return (
    <div className="shell">
      <header className="topbar">
        <NavLink to="/" className="brand" aria-label="KnowSphere AI home"><Logo /><span>KnowSphere<em>AI</em></span></NavLink>
        <nav className="nav" aria-label="Main">
          <NavLink to="/" end>Ask</NavLink>
          <NavLink to="/library">Library</NavLink>
          {user?.role === 'ADMIN' && <NavLink to="/admin">Admin</NavLink>}
          <NavLink to="/help">Help</NavLink>
        </nav>
        <div className="topbar-right">
          {spaces.length > 0 && (
            <label className="space-picker">
              <span className="sr-only">Knowledge space</span>
              <select value={space?.id ?? ''} onChange={(e) => setSpaceId(e.target.value)} aria-label="Knowledge space">
                {spaces.map((s) => <option key={s.id} value={s.id}>{s.name}{s.role === 'MEMBER' ? ' (shared)' : ''}</option>)}
              </select>
            </label>
          )}
          <span className="who" title={user?.email}>{user?.displayName}</span>
          <button className="btn btn-quiet" onClick={logout}>Sign out</button>
        </div>
      </header>
      <main className="main"><Outlet /></main>
      <footer className="footer">
        <span>Need help or have feedback? Contact the administrator at <a href={SUPPORT_MAILTO}>{SUPPORT_EMAIL}</a> or use the <NavLink to="/help">support form</NavLink>.</span>
      </footer>
    </div>
  );
}
