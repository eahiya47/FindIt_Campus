import { useEffect, useState } from 'react';
import { Link, NavLink, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { api } from '../api/client';

const POLL_MS = 15000;

function initials(name) {
  if (!name) return '?';
  const parts = name.trim().split(/\s+/);
  return parts.slice(0, 2).map((p) => p[0]).join('').toUpperCase();
}

export default function NavBar() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const [summary, setSummary] = useState({ pendingAsFinder: 0, unreadTotal: 0 });
  const [openReports, setOpenReports] = useState(0);

  useEffect(() => {
    if (!user) {
      setSummary({ pendingAsFinder: 0, unreadTotal: 0 });
      return;
    }
    let cancelled = false;

    function poll() {
      api
        .myClaims()
        .then((data) => {
          if (!cancelled) setSummary(data.summary);
        })
        .catch(() => {});
    }

    poll();
    const interval = setInterval(poll, POLL_MS);
    return () => {
      cancelled = true;
      clearInterval(interval);
    };
  }, [user]);

  useEffect(() => {
    if (!user || !user.isAdmin) {
      setOpenReports(0);
      return;
    }
    let cancelled = false;

    function poll() {
      api
        .getAdminStats()
        .then((data) => {
          if (!cancelled) setOpenReports(data.openReports);
        })
        .catch(() => {});
    }

    poll();
    const interval = setInterval(poll, POLL_MS);
    return () => {
      cancelled = true;
      clearInterval(interval);
    };
  }, [user]);

  function handleLogout() {
    logout();
    navigate('/');
  }

  const badgeCount = summary.pendingAsFinder + summary.unreadTotal;
  const linkClass = ({ isActive }) => `nav-link${isActive ? ' active' : ''}`;

  return (
    <header className="navbar">
      <div className="navbar-inner">
        <Link to="/" className="brand">
          <span className="brand-icon" aria-hidden="true">
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round">
              <circle cx="11" cy="11" r="8" />
              <path d="m21 21-4.3-4.3" />
            </svg>
          </span>
          <span>FindIt Campus</span>
        </Link>

        <nav className="nav-links" aria-label="Primary">
          <NavLink to="/" end className={linkClass}>Board</NavLink>
          {user && <NavLink to="/mine" className={linkClass}>My posts</NavLink>}
          {user && (
            <NavLink to="/inbox" className={linkClass}>
              Inbox
              {badgeCount > 0 && <span className="nav-badge">{badgeCount}</span>}
            </NavLink>
          )}
          {user && user.isAdmin && (
            <NavLink to="/admin" className={linkClass}>
              Admin
              {openReports > 0 && <span className="nav-badge">{openReports}</span>}
            </NavLink>
          )}
          {user && <Link to="/new" className="nav-cta">+ New post</Link>}

          <span className="nav-divider" aria-hidden="true" />

          {user ? (
            <>
              <span className="user-pill" title={`Trust score: ${user.trustScore ?? 0}`}>
                <span className="user-avatar">{initials(user.name)}</span>
                <span>{user.name}</span>
              </span>
              <button type="button" className="btn-ghost" onClick={handleLogout}>
                Log out
              </button>
            </>
          ) : (
            <>
              <NavLink to="/login" className={linkClass}>Log in</NavLink>
              <Link to="/signup" className="nav-cta">Sign up</Link>
            </>
          )}
        </nav>
      </div>
    </header>
  );
}
