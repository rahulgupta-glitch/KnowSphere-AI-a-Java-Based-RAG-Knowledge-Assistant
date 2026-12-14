
import { useEffect, useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { useSession } from '../auth/SessionContext';
import { Logo } from '../components/Layout';
import { SUPPORT_EMAIL, SUPPORT_MAILTO } from '../config';
import { api, ApiError } from '../services/api';

const FAQ = [
  [
    'Why did the assistant say it couldn’t find enough evidence?',
    'KnowSphere only answers from your documents. If no passage supports an answer, it says so instead of guessing. Try rephrasing, or add a document that covers the topic.'
  ],
  [
    'Which files are supported?',
    'PDF (with selectable text), Word (.docx) and plain text (.txt), up to 20 MB each. Scanned PDFs without text are not supported yet.'
  ],
  [
    'Who can see my documents?',
    'Only you, and people you explicitly add to a knowledge space. Answers are generated only from passages you have access to.'
  ],
];

export default function HelpPage({
  standalone = false
}: {
  standalone?: boolean
}) {
  const { user } = useSession();

  const [name, setName] = useState(user?.displayName ?? '');
  const [email, setEmail] = useState(user?.email ?? '');
  const [subject, setSubject] = useState('');
  const [message, setMessage] = useState('');

  const [busy, setBusy] = useState(false);
  const [sent, setSent] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] =
    useState<Record<string, string>>({});

  // FIX: Always open the Help page from the top.
  useEffect(() => {
    window.scrollTo({
      top: 0,
      left: 0,
      behavior: 'auto'
    });
  }, []);

  async function submit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();

    if (busy) return;

    setBusy(true);
    setError(null);
    setFieldErrors({});

    try {
      await api.contact({
        name: name.trim(),
        email: email.trim(),
        subject: subject.trim(),
        message: message.trim()
      });

      setSent(true);
      setSubject('');
      setMessage('');

    } catch (err) {
      setError(
        err instanceof ApiError
          ? err.message
          : 'Could not send your message.'
      );

      if (err instanceof ApiError) {
        setFieldErrors(err.fieldErrors ?? {});
      }

    } finally {
      setBusy(false);
    }
  }

  const body = (
    <div className="page narrow help-page">

      <div className="page-head">
        <div>
          <h1>Help &amp; support</h1>
          <p className="muted">
            Questions, bugs or feedback? We read every message.
          </p>
        </div>
      </div>

      <div className="card pad contact-card">

        <h2>Contact the administrator</h2>

        <p>
          E-mail us directly at{' '}
          <a href={SUPPORT_MAILTO}>
            <strong>{SUPPORT_EMAIL}</strong>
          </a>
          , or send a message here.
        </p>

        {sent ? (
          <div className="notice notice-ok" role="status">
            Thanks! Your message has been received and the administrator
            has been notified. You can also reach us at{' '}
            <a href={SUPPORT_MAILTO}>{SUPPORT_EMAIL}</a>.
          </div>
        ) : (

          <form onSubmit={submit} noValidate>

            <div className="form-row">

              <label>
                Your name

                <input
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  maxLength={80}
                  required
                />

                {fieldErrors.name && (
                  <span className="field-error">
                    {fieldErrors.name}
                  </span>
                )}
              </label>

              <label>
                Your e-mail

                <input
                  type="email"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  maxLength={254}
                  required
                />

                {fieldErrors.email && (
                  <span className="field-error">
                    {fieldErrors.email}
                  </span>
                )}
              </label>

            </div>

            <label>
              Subject

              <input
                value={subject}
                onChange={(e) => setSubject(e.target.value)}
                maxLength={150}
                required
              />

              {fieldErrors.subject && (
                <span className="field-error">
                  {fieldErrors.subject}
                </span>
              )}
            </label>

            <label>
              Message

              <textarea
                rows={6}
                value={message}
                onChange={(e) => setMessage(e.target.value)}
                maxLength={4000}
                required
              />

              <span className="hint">
                {message.length}/4000 · Please don’t include passwords
                or confidential document text.
              </span>

              {fieldErrors.message && (
                <span className="field-error">
                  {fieldErrors.message}
                </span>
              )}
            </label>

            {error && (
              <div className="notice notice-error" role="alert">
                {error} You can always e-mail{' '}
                <a href={SUPPORT_MAILTO}>{SUPPORT_EMAIL}</a>.
              </div>
            )}

            <button
              className="btn btn-primary"
              type="submit"
              disabled={
                busy ||
                !name.trim() ||
                !email.trim() ||
                !subject.trim() ||
                message.trim().length < 10
              }
            >
              {busy ? 'Sending…' : 'Send message'}
            </button>

          </form>
        )}

      </div>

      <div className="card pad">

        <h2>Quick answers</h2>

        {FAQ.map(([q, a]) => (
          <details key={q} className="faq">
            <summary>{q}</summary>
            <p>{a}</p>
          </details>
        ))}

      </div>

    </div>
  );

  if (!standalone) return body;

  return (
    <div className="shell">

      <header className="topbar">

        <Link to="/" className="brand">
          <Logo />
          <span>
            KnowSphere<em>AI</em>
          </span>
        </Link>

        <div className="topbar-right">
          <Link className="btn btn-quiet" to="/">
            ← Back to sign in
          </Link>
        </div>

      </header>

      <main className="main">
        {body}
      </main>

    </div>
  );
}
