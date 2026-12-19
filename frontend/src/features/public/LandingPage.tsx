import { useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { homePathForRole, useAuth } from '../../lib/auth';

export function LandingPage() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const [emgToken, setEmgToken] = useState('');

  const handleEmergencyLookup = (e: FormEvent) => {
    e.preventDefault();
    if (emgToken.trim()) {
      navigate(`/emergency/${encodeURIComponent(emgToken.trim())}`);
    }
  };

  return (
    <div className="space-y-12 py-6">
      <section className="rounded-2xl border border-slate-200 bg-white p-8 shadow-sm sm:p-12">
        <div className="max-w-3xl space-y-5">
          <span className="inline-block rounded-full bg-teal-50 px-3 py-1 text-xs font-semibold text-teal-800 border border-teal-200">
            World Health Record Management
          </span>
          <h1 className="text-3xl font-bold tracking-tight text-slate-900 sm:text-4xl">
            One Lifetime Health Record. Consent-First &amp; Emergency Ready.
          </h1>
          <p className="text-base leading-relaxed text-slate-600 sm:text-lg">
            WHRM issues every patient a unique lifetime WHRM ID, encrypts sensitive personal data
            at rest with AES-256-GCM, and keeps full control of medical access in the patient&apos;s
            hands—while providing instant critical-only QR access in emergencies.
          </p>

          <div className="flex flex-wrap gap-3 pt-2">
            {user ? (
              <Link
                to={homePathForRole(user.role)}
                className="rounded-lg bg-teal-700 px-5 py-2.5 text-sm font-semibold text-white hover:bg-teal-800 focus:outline-none focus:ring-2 focus:ring-teal-600"
              >
                Go to Your Dashboard
              </Link>
            ) : (
              <>
                <Link
                  to="/login"
                  className="rounded-lg bg-teal-700 px-5 py-2.5 text-sm font-semibold text-white hover:bg-teal-800 focus:outline-none focus:ring-2 focus:ring-teal-600"
                >
                  Sign In (Demo Accounts Available)
                </Link>
                <Link
                  to="/register"
                  className="rounded-lg border border-slate-300 bg-white px-5 py-2.5 text-sm font-semibold text-slate-800 hover:bg-slate-100 focus:outline-none focus:ring-2 focus:ring-teal-600"
                >
                  Create Account
                </Link>
              </>
            )}
          </div>
        </div>
      </section>

      <section className="grid gap-6 md:grid-cols-3">
        <div className="rounded-xl border border-slate-200 bg-white p-6">
          <h2 className="text-base font-semibold text-slate-900">Patients</h2>
          <p className="mt-2 text-sm text-slate-600">
            Manage allergies, chronic conditions, medications, and versioned medical documents.
            Approve or revoke doctor consent at any time and print your emergency QR card.
          </p>
        </div>
        <div className="rounded-xl border border-slate-200 bg-white p-6">
          <h2 className="text-base font-semibold text-slate-900">Verified Doctors</h2>
          <p className="mt-2 text-sm text-slate-600">
            Look up patients by WHRM ID, submit time-bound full or selective consent requests, view
            authorized records, or invoke audited break-glass access in emergencies.
          </p>
        </div>
        <div className="rounded-xl border border-slate-200 bg-white p-6">
          <h2 className="text-base font-semibold text-slate-900">Administrators</h2>
          <p className="mt-2 text-sm text-slate-600">
            Verify medical registrations, review emergency &amp; break-glass events, search the
            append-only audit log, and monitor system health.
          </p>
        </div>
      </section>

      <section className="rounded-xl border border-amber-200 bg-amber-50 p-6">
        <h2 className="text-base font-semibold text-amber-950">First Responder Emergency QR Lookup</h2>
        <p className="mt-1 text-sm text-amber-900">
          Have a patient&apos;s emergency QR token? View critical blood group, allergies, chronic
          conditions, ongoing medications, and emergency contact details without signing in.
        </p>
        <form onSubmit={handleEmergencyLookup} className="mt-4 flex flex-wrap gap-3">
          <label htmlFor="landing-emg-token" className="sr-only">
            Emergency QR Token
          </label>
          <input
            id="landing-emg-token"
            type="text"
            value={emgToken}
            onChange={(e) => setEmgToken(e.target.value)}
            placeholder="Paste emergency token..."
            className="w-full max-w-md rounded-lg border border-amber-300 bg-white px-3.5 py-2 text-sm text-slate-900 focus:border-teal-600 focus:outline-none focus:ring-2 focus:ring-teal-600"
          />
          <button
            type="submit"
            className="rounded-lg bg-amber-800 px-4 py-2 text-sm font-semibold text-white hover:bg-amber-900 focus:outline-none focus:ring-2 focus:ring-amber-700"
          >
            View Emergency Card
          </button>
        </form>
      </section>
    </div>
  );
}

export function NotFoundPage() {
  return (
    <div className="mx-auto max-w-lg py-16 text-center">
      <h1 className="text-3xl font-bold text-slate-900">Page Not Found</h1>
      <p className="mt-2 text-sm text-slate-600">
        The requested route does not exist.
      </p>
      <Link
        to="/"
        className="mt-6 inline-block rounded-lg bg-teal-700 px-4 py-2 text-sm font-semibold text-white hover:bg-teal-800"
      >
        Return Home
      </Link>
    </div>
  );
}
