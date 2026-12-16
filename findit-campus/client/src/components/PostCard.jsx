import { Link } from 'react-router-dom';

function timeAgo(dateStr) {
  const diffMs = Date.now() - new Date(dateStr).getTime();
  const days = Math.floor(diffMs / (1000 * 60 * 60 * 24));
  if (days <= 0) return 'Today';
  if (days === 1) return '1 day ago';
  return `${days} days ago`;
}

export default function PostCard({ post }) {
  return (
    <Link to={`/posts/${post.id}`} className="post-card">
      <div className="post-card-image">
        {post.images[0] ? (
          <img src={post.images[0]} alt={post.title} />
        ) : (
          <div className="post-card-placeholder">
            <svg width="28" height="28" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
              <rect width="18" height="18" x="3" y="3" rx="2" ry="2" />
              <circle cx="9" cy="9" r="2" />
              <path d="m21 15-3.086-3.086a2 2 0 0 0-2.828 0L6 21" />
            </svg>
            <span>No photo attached</span>
          </div>
        )}
        <span className={`badge badge-${post.type.toLowerCase()} post-card-overlay-badge`}>
          {post.type}
        </span>
      </div>

      <div className="post-card-body">
        <div className="post-card-meta-top">
          <span className="category-chip">{post.category}</span>
          <span className="muted" style={{ fontSize: 12 }}>{timeAgo(post.dateEvent)}</span>
        </div>

        <h3>{post.title}</h3>

        <div className="post-card-footer">
          <span className="post-card-loc">
            <svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
              <path d="M20 10c0 6-8 12-8 12s-8-6-8-12a8 8 0 0 1 16 0Z" />
              <circle cx="12" cy="10" r="3" />
            </svg>
            {post.locationText}
          </span>
          {post.owner && typeof post.owner.trustScore === 'number' && post.owner.trustScore > 0 && (
            <span className="trust-badge">★ {post.owner.trustScore}</span>
          )}
        </div>
      </div>
    </Link>
  );
}
