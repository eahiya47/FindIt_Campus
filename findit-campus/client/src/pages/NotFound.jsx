import { Link } from 'react-router-dom';

export default function NotFound() {
  return (
    <div className="empty-state">
      <h3>Page not found</h3>
      <p>That page doesn't exist, or the link might be out of date.</p>
      <Link to="/" className="btn">Back to the board</Link>
    </div>
  );
}
