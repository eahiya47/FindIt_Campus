import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api/client';
import { useAuth } from '../context/AuthContext';
import PostCard from '../components/PostCard';
import { CATEGORIES } from '../constants';
import { useDebouncedValue } from '../hooks/useDebouncedValue';

const DEFAULT_FILTERS = { type: '', q: '', category: '', location: '', from: '', to: '', sort: 'newest' };

export default function Board() {
  const { user } = useAuth();
  const [filters, setFilters] = useState(DEFAULT_FILTERS);
  const [posts, setPosts] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const debouncedQ = useDebouncedValue(filters.q, 300);
  const debouncedLocation = useDebouncedValue(filters.location, 300);

  function setField(field, value) {
    setFilters((f) => ({ ...f, [field]: value }));
  }

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError('');
    api
      .listPosts({
        type: filters.type,
        category: filters.category,
        from: filters.from,
        to: filters.to,
        sort: filters.sort,
        q: debouncedQ,
        location: debouncedLocation,
      })
      .then((data) => {
        if (!cancelled) setPosts(data.posts);
      })
      .catch((err) => {
        if (!cancelled) setError(err.message);
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [filters.type, filters.category, filters.from, filters.to, filters.sort, debouncedQ, debouncedLocation]);

  const hasActiveFilters = Object.keys(DEFAULT_FILTERS).some(
    (key) => key !== 'sort' && filters[key] !== DEFAULT_FILTERS[key]
  );

  return (
    <div>
      <section className="board-hero">
        <div>
          <h1>Campus Lost &amp; Found</h1>
          <p>Browse active items, match lost belongings automatically, and verify claims securely.</p>
        </div>
        {user ? (
          <Link to="/new" className="btn">+ Report an item</Link>
        ) : (
          <Link to="/signup" className="btn">Sign up to post</Link>
        )}
      </section>

      <div className="board-controls">
        <div className="controls-top">
          <div className="tabs" role="tablist" aria-label="Post type">
            <button type="button" className={filters.type === '' ? 'active' : ''} onClick={() => setField('type', '')}>
              All items
            </button>
            <button type="button" className={filters.type === 'LOST' ? 'active' : ''} onClick={() => setField('type', 'LOST')}>
              Lost
            </button>
            <button type="button" className={filters.type === 'FOUND' ? 'active' : ''} onClick={() => setField('type', 'FOUND')}>
              Found
            </button>
          </div>
          {!loading && (
            <span className="muted" style={{ fontSize: 13 }}>
              {posts.length} {posts.length === 1 ? 'item' : 'items'} shown
            </span>
          )}
        </div>

        <div className="filters">
          <input
            placeholder="Search title or description..."
            value={filters.q}
            onChange={(e) => setField('q', e.target.value)}
          />
          <select value={filters.category} onChange={(e) => setField('category', e.target.value)}>
            <option value="">All categories</option>
            {CATEGORIES.map((c) => <option key={c} value={c}>{c}</option>)}
          </select>
          <input
            placeholder="Filter by location..."
            value={filters.location}
            onChange={(e) => setField('location', e.target.value)}
          />
        </div>

        <div className="filters">
          <label className="inline-label">
            From
            <input type="date" value={filters.from} onChange={(e) => setField('from', e.target.value)} />
          </label>
          <label className="inline-label">
            To
            <input type="date" value={filters.to} onChange={(e) => setField('to', e.target.value)} />
          </label>
          <select value={filters.sort} onChange={(e) => setField('sort', e.target.value)}>
            <option value="newest">Newest first</option>
            <option value="oldest">Oldest first</option>
          </select>
          {hasActiveFilters && (
            <button type="button" className="link-button" onClick={() => setFilters(DEFAULT_FILTERS)}>
              Clear filters
            </button>
          )}
        </div>
      </div>

      {error && <p className="error">{error}</p>}
      {loading ? (
        <div className="empty-state">
          <p className="muted" style={{ margin: 0 }}>Loading campus posts...</p>
        </div>
      ) : posts.length === 0 ? (
        <div className="empty-state">
          <h3>No matching items yet</h3>
          <p>
            {hasActiveFilters
              ? 'Try widening your filters or clearing the search query.'
              : 'Be the first to report a lost or found item on campus.'}
          </p>
          {hasActiveFilters ? (
            <button type="button" className="secondary" onClick={() => setFilters(DEFAULT_FILTERS)}>
              Reset filters
            </button>
          ) : (
            <Link to={user ? '/new' : '/signup'} className="btn">
              {user ? '+ Report an item' : 'Create an account'}
            </Link>
          )}
        </div>
      ) : (
        <div className="post-grid">
          {posts.map((post) => <PostCard key={post.id} post={post} />)}
        </div>
      )}
    </div>
  );
}
