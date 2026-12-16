import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api/client';

export default function Inbox() {
  const [data, setData] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    api.myClaims().then(setData).catch((err) => setError(err.message));
  }, []);

  if (error) return <p className="error">{error}</p>;
  if (!data) return <div className="card"><p className="muted" style={{ margin: 0 }}>Loading inbox...</p></div>;

  return (
    <div>
      <div className="page-header">
        <h2>Inbox</h2>
      </div>

      <h3 className="section-title">Claims I've made</h3>
      {data.asClaimant.length === 0 ? (
        <div className="card"><p className="muted" style={{ margin: 0 }}>You haven't claimed anything yet.</p></div>
      ) : (
        <ul className="list-cards">
          {data.asClaimant.map((c) => (
            <li key={c.id} className="list-row-card">
              <div className="list-row-main">
                <Link to={`/posts/${c.post.id}`} className="list-row-title">{c.post.title}</Link>
                <span className={`status-pill status-${c.status.toLowerCase()}`}>{c.status}</span>
              </div>
              <div className="list-row-actions">
                {c.hasConversation && (
                  <Link to={`/chat/${c.id}`} className="btn small">
                    Chat{c.unread > 0 && <span className="unread-dot" style={{ marginLeft: 4 }}>{c.unread}</span>}
                  </Link>
                )}
              </div>
            </li>
          ))}
        </ul>
      )}

      <h3 className="section-title">Claims on my found items</h3>
      {data.asFinder.length === 0 ? (
        <div className="card"><p className="muted" style={{ margin: 0 }}>No one has claimed your found items yet.</p></div>
      ) : (
        <ul className="list-cards">
          {data.asFinder.map((c) => (
            <li key={c.id} className="list-row-card">
              <div className="list-row-main">
                <Link to={`/posts/${c.post.id}`} className="list-row-title">{c.post.title}</Link>
                <span className="muted">claimed by <strong>{c.claimant.name}</strong></span>
                <span className={`status-pill status-${c.status.toLowerCase()}`}>{c.status}</span>
              </div>
              <div className="list-row-actions">
                <Link to={`/posts/${c.post.id}`} className="btn small secondary">Review</Link>
                {c.hasConversation && (
                  <Link to={`/chat/${c.id}`} className="btn small">
                    Chat{c.unread > 0 && <span className="unread-dot" style={{ marginLeft: 4 }}>{c.unread}</span>}
                  </Link>
                )}
              </div>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
