import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { api } from '../api/client';
import { CATEGORIES } from '../constants';

export default function NewPost() {
  const navigate = useNavigate();
  const [type, setType] = useState('LOST');
  const [form, setForm] = useState({
    category: CATEGORIES[0],
    title: '',
    description: '',
    dateEvent: '',
    locationText: '',
    questionText: '',
    secretAnswer: '',
  });
  const [files, setFiles] = useState([]);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  function update(field, value) {
    setForm((f) => ({ ...f, [field]: value }));
  }

  async function handleSubmit(e) {
    e.preventDefault();
    setError('');
    setBusy(true);
    try {
      const data = new FormData();
      data.append('type', type);
      data.append('category', form.category);
      data.append('title', form.title);
      data.append('description', form.description);
      data.append('dateEvent', form.dateEvent);
      data.append('locationText', form.locationText);
      if (type === 'FOUND') {
        data.append('questionText', form.questionText);
        data.append('secretAnswer', form.secretAnswer);
      }
      for (const file of files) data.append('images', file);

      const res = await api.createPost(data);
      navigate(`/posts/${res.post.id}`);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="card form-card">
      <h2>Report an item</h2>
      <p className="form-subtitle">Share clear details so the item can be matched or verified quickly.</p>
      {error && <p className="error">{error}</p>}
      <form onSubmit={handleSubmit}>
        <div className="radio-row">
          <label className={`type-option ${type === 'LOST' ? 'selected-lost' : ''}`}>
            <input type="radio" checked={type === 'LOST'} onChange={() => setType('LOST')} />
            Lost item
          </label>
          <label className={`type-option ${type === 'FOUND' ? 'selected-found' : ''}`}>
            <input type="radio" checked={type === 'FOUND'} onChange={() => setType('FOUND')} />
            Found item
          </label>
        </div>

        <div className="form-grid-2">
          <label>
            Category
            <select value={form.category} onChange={(e) => update('category', e.target.value)}>
              {CATEGORIES.map((c) => <option key={c} value={c}>{c}</option>)}
            </select>
          </label>

          <label>
            {type === 'LOST' ? 'Date lost' : 'Date found'}
            <input type="date" required value={form.dateEvent} onChange={(e) => update('dateEvent', e.target.value)} />
          </label>
        </div>

        <label>
          Title
          <input
            required
            placeholder="e.g. Blue steel water bottle"
            value={form.title}
            onChange={(e) => update('title', e.target.value)}
          />
        </label>

        <label>
          Description
          <textarea
            required
            rows={3}
            placeholder="Color, brand, or visible details (keep secret verification details below for Found items)"
            value={form.description}
            onChange={(e) => update('description', e.target.value)}
          />
        </label>

        <label>
          Location
          <input
            required
            placeholder="e.g. CS building canteen, Central Library"
            value={form.locationText}
            onChange={(e) => update('locationText', e.target.value)}
          />
        </label>

        <label>
          Photos (up to 5)
          <input type="file" accept="image/*" multiple onChange={(e) => setFiles([...e.target.files])} />
          {files.length > 0 && (
            <span className="muted" style={{ fontSize: 12 }}>{files.length} photo(s) selected</span>
          )}
        </label>

        {type === 'FOUND' && (
          <div className="verification-box">
            <h4>Hidden verification question</h4>
            <p className="muted" style={{ marginTop: 0 }}>
              Only you see the secret answer. Claimants must answer this before chat unlocks.
            </p>
            <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
              <label>
                Question to ask the claimant
                <input
                  required
                  placeholder='e.g. "What is written on the inside flap?"'
                  value={form.questionText}
                  onChange={(e) => update('questionText', e.target.value)}
                />
              </label>
              <label>
                Secret answer (never shown publicly)
                <input
                  required
                  placeholder="e.g. a cat sticker"
                  value={form.secretAnswer}
                  onChange={(e) => update('secretAnswer', e.target.value)}
                />
              </label>
            </div>
          </div>
        )}

        <button type="submit" disabled={busy}>{busy ? 'Posting...' : 'Submit post'}</button>
      </form>
    </div>
  );
}
