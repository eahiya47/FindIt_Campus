import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api } from '../api/client';

export default function MyPosts() {
  const [posts, setPosts] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [busyId, setBusyId] = useState(null);

  function refresh() {
    setLoading(true);
    api.myPosts()
      .then((data) => setPosts(data.posts))
      .catch((err) => setError(err.message))
      .finally(() => setLoading(false));
  }

  useEffect(refresh, []);

  async function handleDelete(id) {
    if (!window.confirm('Delete this post?')) return;
    setBusyId(id);
    setError('');
    try {
      await api.deletePost(id);
      refresh();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusyId(null);
    }
  }

  return (
    <div>
      <div className="page-header">
        <h2>My posts</h2>
        <Link to="/new" className="btn">+ New post</Link>
      </div>
      {error && <p className="error">{error}</p>}
      {loading ? (
        <div className="card"><p className="muted" style={{ margin: 0 }}>Loading your posts...</p></div>
      ) : posts.length === 0 ? (
        <div className="empty-state">
          <h3>No posts yet</h3>
          <p>Report a lost or found item on campus to see it tracked here.</p>
          <Link to="/new" className="btn">+ Report an item</Link>
        </div>
      ) : (
        <ul className="list-cards">
          {posts.map((post) => (
            <li key={post.id} className="list-row-card">
              <div className="list-row-main">
                <span className={`badge badge-${post.type.toLowerCase()}`}>{post.type}</span>
                <Link to={`/posts/${post.id}`} className="list-row-title">{post.title}</Link>
                <span className={`status-pill status-${post.status.toLowerCase()}`}>{post.status}</span>
              </div>
              <div className="list-row-actions">
                <Link to={`/posts/${post.id}`} className="btn small secondary">View</Link>
                {post.status !== 'CLAIMED' && (
                  <button
                    className="danger small"
                    onClick={() => handleDelete(post.id)}
                    disabled={busyId === post.id}
                  >
                    Delete
                  </button>
                )}
              </div>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
