import { useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  EmptyState,
  ErrorState,
  LoadingSkeleton,
  Modal,
  StatusBadge,
} from '../../components/UiStates';
import { ApiError, apiFetch } from '../../lib/api';
import type { ConsentScope, RecordType } from '../../lib/types';
import {
  useBreakGlassMutation,
  useDoctorRequests,
  useMyDoctorProfile,
  useRecentlyViewedPatients,
  useRequestConsentMutation,
} from './doctor.queries';

const RECORD_TYPES: RecordType[] = ['REPORT', 'PRESCRIPTION', 'VISIT_NOTE', 'VACCINATION'];

export function DoctorDashboard() {
  const navigate = useNavigate();
  const docProfileQ = useMyDoctorProfile();
  const requestsQ = useDoctorRequests();
  const recentQ = useRecentlyViewedPatients();
  const reqConsentMut = useRequestConsentMutation();
  const breakGlassMut = useBreakGlassMutation();

  // WhrmIdSearchBar state
  const [lookupId, setLookupId] = useState('');
  const [lookupResult, setLookupResult] = useState<{ whrmId: string; fullName: string } | null>(null);
  const [lookupError, setLookupError] = useState<string | null>(null);

  // RequestConsentForm state
  const [consentWhrmId, setConsentWhrmId] = useState('');
  const [scope, setScope] = useState<ConsentScope>('FULL');
  const [selectedTypes, setSelectedTypes] = useState<RecordType[]>(['REPORT']);
  const [durationChoice, setDurationChoice] = useState<'24' | '168' | '720' | 'custom'>('168');
  const [customExpiry, setCustomExpiry] = useState('');
  const [formMsg, setFormMsg] = useState<string | null>(null);

  // BreakGlass modal state
  const [bgOpen, setBgOpen] = useState(false);
  const [bgWhrmId, setBgWhrmId] = useState('');
  const [bgReason, setBgReason] = useState('');

  const handleLookup = async (e: FormEvent) => {
    e.preventDefault();
    setLookupError(null);
    setLookupResult(null);
    if (!lookupId.trim()) return;
    try {
      const res = await apiFetch<{ whrmId: string; fullName: string }>(
        `/api/v1/patients/lookup/${encodeURIComponent(lookupId.trim())}`,
      );
      setLookupResult(res);
      setConsentWhrmId(res.whrmId);
      setBgWhrmId(res.whrmId);
    } catch (err) {
      setLookupError(err instanceof ApiError ? err.message : 'Patient lookup failed');
    }
  };

  const handleConsentRequest = async (e: FormEvent) => {
    e.preventDefault();
    setFormMsg(null);
    try {
      await reqConsentMut.mutateAsync({
        whrmId: consentWhrmId,
        scope,
        recordTypes: scope === 'SELECTIVE' ? selectedTypes : undefined,
        durationHours: durationChoice === 'custom' ? undefined : Number(durationChoice),
        expiresAt:
          durationChoice === 'custom' && customExpiry
            ? new Date(customExpiry).toISOString()
            : undefined,
      });
      setFormMsg(`Consent request sent to ${consentWhrmId.toUpperCase()}.`);
      setConsentWhrmId('');
    } catch {
      // handled by mutation error state
    }
  };

  const handleBreakGlass = async (e: FormEvent) => {
    e.preventDefault();
    const res = await breakGlassMut.mutateAsync({ whrmId: bgWhrmId, reason: bgReason });
    setBgOpen(false);
    setBgReason('');
    navigate(`/doctor/patients/${res.patientId}`);
  };

  const activeConsents = (requestsQ.data ?? []).filter((c) => c.status === 'ACTIVE');

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-slate-900">
            Doctor Console {docProfileQ.data ? `— ${docProfileQ.data.fullName}` : ''}
          </h1>
          {docProfileQ.data && (
            <p className="text-sm text-slate-600">
              Reg #: {docProfileQ.data.registrationNumber}
              {docProfileQ.data.specialisation ? ` • ${docProfileQ.data.specialisation}` : ''}
            </p>
          )}
        </div>
        <div className="flex items-center gap-3">
          {docProfileQ.data && (
            <StatusBadge
              label={
                docProfileQ.data.verified
                  ? 'VERIFIED'
                  : docProfileQ.data.rejected
                    ? 'REJECTED'
                    : 'PENDING VERIFICATION'
              }
              tone={
                docProfileQ.data.verified
                  ? 'green'
                  : docProfileQ.data.rejected
                    ? 'red'
                    : 'amber'
              }
            />
          )}
          {docProfileQ.data?.verified && (
            <button
              type="button"
              onClick={() => setBgOpen(true)}
              className="rounded-lg bg-red-700 px-3.5 py-2 text-xs font-semibold text-white hover:bg-red-800"
            >
              Emergency Break-Glass
            </button>
          )}
        </div>
      </div>

      {docProfileQ.data && !docProfileQ.data.verified && (
        <div
          className="rounded-xl border border-amber-300 bg-amber-50 p-4 text-sm text-amber-950"
          role="alert"
        >
          Your medical registration is awaiting administrator verification. Patient lookups and
          consent requests are blocked (`403`) until an admin approves your account.
        </div>
      )}

      {/* WhrmIdSearchBar */}
      <section className="rounded-xl border border-slate-200 bg-white p-5">
        <h2 className="text-base font-semibold text-slate-900">WHRM ID Patient Lookup</h2>
        <form onSubmit={handleLookup} className="mt-3 flex flex-wrap gap-3">
          <label htmlFor="whrm-search" className="sr-only">
            Patient WHRM ID
          </label>
          <input
            id="whrm-search"
            type="text"
            placeholder="WHRM-2026-000001"
            value={lookupId}
            onChange={(e) => setLookupId(e.target.value)}
            className="w-full max-w-sm rounded-lg border border-slate-300 px-3.5 py-2 text-sm uppercase"
          />
          <button
            type="submit"
            className="rounded-lg bg-teal-700 px-4 py-2 text-sm font-semibold text-white hover:bg-teal-800"
          >
            Look Up Patient
          </button>
        </form>
        {lookupError && <p className="mt-2 text-sm text-red-700">{lookupError}</p>}
        {lookupResult && (
          <div className="mt-3 flex flex-wrap items-center justify-between gap-2 rounded-lg border border-teal-200 bg-teal-50 p-3 text-sm">
            <span>
              Found: <strong>{lookupResult.fullName}</strong> ({lookupResult.whrmId})
            </span>
            <span className="text-xs text-teal-900">
              Pre-filled in Request Consent form below.
            </span>
          </div>
        )}
      </section>

      <div className="grid gap-6 lg:grid-cols-3">
        {/* ActiveConsentPatients + PendingRequestsSent */}
        <div className="space-y-6 lg:col-span-2">
          <section className="rounded-xl border border-slate-200 bg-white p-5">
            <h2 className="text-base font-semibold text-slate-900">
              Patients With Active Consent
            </h2>
            <div className="mt-3">
              {requestsQ.isLoading && <LoadingSkeleton rows={3} />}
              {requestsQ.isError && (
                <ErrorState
                  message="Failed to load active consents"
                  onRetry={() => void requestsQ.refetch()}
                />
              )}
              {requestsQ.data && activeConsents.length === 0 && (
                <EmptyState
                  title="No active patient consents"
                  description="Look up a patient by WHRM ID and send a consent request to access their records."
                />
              )}
              {activeConsents.length > 0 && (
                <div className="space-y-2.5">
                  {activeConsents.map((c) => (
                    <div
                      key={c.id}
                      className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-slate-200 p-3.5"
                    >
                      <div>
                        <p className="text-sm font-semibold text-slate-900">
                          {c.patientName}{' '}
                          <span className="font-mono text-xs text-teal-800">{c.patientWhrmId}</span>
                        </p>
                        <p className="text-xs text-slate-600">
                          Scope: {c.scope} • Expires:{' '}
                          {c.expiresAt ? new Date(c.expiresAt).toLocaleString() : 'N/A'}
                        </p>
                      </div>
                      <Link
                        to={`/doctor/patients/${c.patientId}`}
                        state={{ patientName: c.patientName, whrmId: c.patientWhrmId }}
                        className="rounded-lg bg-teal-700 px-3 py-1.5 text-xs font-semibold text-white hover:bg-teal-800"
                      >
                        View Records
                      </Link>
                    </div>
                  ))}
                </div>
              )}
            </div>
          </section>

          <section className="rounded-xl border border-slate-200 bg-white p-5">
            <h2 className="text-base font-semibold text-slate-900">Consent Requests Sent</h2>
            <div className="mt-3">
              {requestsQ.isLoading && <LoadingSkeleton rows={3} />}
              {requestsQ.data && requestsQ.data.length === 0 && (
                <EmptyState
                  title="No requests sent yet"
                  description="Submitted consent requests appear here with real-time status."
                />
              )}
              {requestsQ.data && requestsQ.data.length > 0 && (
                <div className="overflow-x-auto">
                  <table className="w-full text-left text-xs">
                    <thead className="border-b border-slate-200 uppercase text-slate-500">
                      <tr>
                        <th className="py-2 pr-3">Patient</th>
                        <th className="py-2 pr-3">WHRM ID</th>
                        <th className="py-2 pr-3">Scope</th>
                        <th className="py-2 pr-3">Status</th>
                        <th className="py-2">Requested</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100">
                      {requestsQ.data.map((c) => (
                        <tr key={c.id}>
                          <td className="py-2 pr-3 font-medium">{c.patientName}</td>
                          <td className="py-2 pr-3 font-mono">{c.patientWhrmId}</td>
                          <td className="py-2 pr-3">{c.scope}</td>
                          <td className="py-2 pr-3">
                            <StatusBadge
                              label={c.status}
                              tone={
                                c.status === 'ACTIVE'
                                  ? 'green'
                                  : c.status === 'PENDING'
                                    ? 'amber'
                                    : 'neutral'
                              }
                            />
                          </td>
                          <td className="py-2 text-slate-600">
                            {new Date(c.requestedAt).toLocaleString()}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </div>
          </section>
        </div>

        {/* RequestConsentForm + RecentlyViewed */}
        <div className="space-y-6">
          <section className="rounded-xl border border-slate-200 bg-white p-5">
            <h2 className="text-base font-semibold text-slate-900">Request Patient Consent</h2>
            {formMsg && (
              <div className="mt-3 rounded-lg bg-emerald-50 p-2.5 text-xs text-emerald-900">
                {formMsg}
              </div>
            )}
            {reqConsentMut.isError && (
              <div className="mt-3 rounded-lg bg-red-50 p-2.5 text-xs text-red-800">
                {reqConsentMut.error instanceof Error
                  ? reqConsentMut.error.message
                  : 'Unable to send consent request'}
              </div>
            )}
            <form onSubmit={handleConsentRequest} className="mt-3 space-y-3">
              <div>
                <label htmlFor="rc-whrm" className="block text-xs font-medium text-slate-700">
                  Patient WHRM ID *
                </label>
                <input
                  id="rc-whrm"
                  required
                  placeholder="WHRM-2026-000001"
                  value={consentWhrmId}
                  onChange={(e) => setConsentWhrmId(e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm uppercase"
                />
              </div>

              <div>
                <label htmlFor="rc-scope" className="block text-xs font-medium text-slate-700">
                  Access Scope
                </label>
                <select
                  id="rc-scope"
                  value={scope}
                  onChange={(e) => setScope(e.target.value as ConsentScope)}
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
                >
                  <option value="FULL">FULL (All Record Types)</option>
                  <option value="SELECTIVE">SELECTIVE (Choose Types)</option>
                </select>
              </div>

              {scope === 'SELECTIVE' && (
                <fieldset className="space-y-1.5 rounded-lg border border-slate-200 p-2.5">
                  <legend className="px-1 text-xs font-medium text-slate-700">
                    Record Types
                  </legend>
                  {RECORD_TYPES.map((rt) => (
                    <label key={rt} className="flex items-center gap-2 text-xs text-slate-800">
                      <input
                        type="checkbox"
                        checked={selectedTypes.includes(rt)}
                        onChange={(e) => {
                          setSelectedTypes((prev) =>
                            e.target.checked ? [...prev, rt] : prev.filter((x) => x !== rt),
                          );
                        }}
                      />
                      {rt}
                    </label>
                  ))}
                </fieldset>
              )}

              <div>
                <label htmlFor="rc-dur" className="block text-xs font-medium text-slate-700">
                  Duration
                </label>
                <select
                  id="rc-dur"
                  value={durationChoice}
                  onChange={(e) =>
                    setDurationChoice(e.target.value as '24' | '168' | '720' | 'custom')
                  }
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
                >
                  <option value="24">24 Hours</option>
                  <option value="168">7 Days</option>
                  <option value="720">30 Days</option>
                  <option value="custom">Custom Expiry Date</option>
                </select>
              </div>

              {durationChoice === 'custom' && (
                <div>
                  <label htmlFor="rc-custom" className="block text-xs font-medium text-slate-700">
                    Expires At
                  </label>
                  <input
                    id="rc-custom"
                    type="datetime-local"
                    required
                    value={customExpiry}
                    onChange={(e) => setCustomExpiry(e.target.value)}
                    className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
                  />
                </div>
              )}

              <button
                type="submit"
                disabled={reqConsentMut.isPending}
                className="w-full rounded-lg bg-teal-700 py-2 text-sm font-semibold text-white hover:bg-teal-800 disabled:opacity-60"
              >
                {reqConsentMut.isPending ? 'Sending...' : 'Send Consent Request'}
              </button>
            </form>
          </section>

          <section className="rounded-xl border border-slate-200 bg-white p-5">
            <h2 className="text-base font-semibold text-slate-900">Recently Viewed Patients</h2>
            <div className="mt-3">
              {(!recentQ.data || recentQ.data.length === 0) && (
                <p className="text-xs text-slate-500">
                  Patients opened during this session appear here.
                </p>
              )}
              {recentQ.data && recentQ.data.length > 0 && (
                <ul className="space-y-2 text-xs">
                  {recentQ.data.map((rv) => (
                    <li key={rv.patientId}>
                      <Link
                        to={`/doctor/patients/${rv.patientId}`}
                        className="block rounded-lg border border-slate-200 p-2 hover:bg-slate-50"
                      >
                        <span className="font-semibold text-slate-900">{rv.name}</span>{' '}
                        <span className="font-mono text-teal-800">{rv.whrmId}</span>
                      </Link>
                    </li>
                  ))}
                </ul>
              )}
            </div>
          </section>
        </div>
      </div>

      <Modal open={bgOpen} title="Emergency Break-Glass Access" onClose={() => setBgOpen(false)}>
        <p className="text-xs text-slate-600">
          Break-glass grants immediate 2-hour FULL access, alerts the patient and emergency contacts,
          and flags an unreviewed event for admin audit.
        </p>
        {breakGlassMut.isError && (
          <p className="mt-2 text-xs text-red-700">
            {breakGlassMut.error instanceof Error ? breakGlassMut.error.message : 'Break-glass failed'}
          </p>
        )}
        <form onSubmit={handleBreakGlass} className="mt-3 space-y-3">
          <div>
            <label htmlFor="bg-whrm" className="block text-xs font-medium">Patient WHRM ID *</label>
            <input
              id="bg-whrm"
              required
              value={bgWhrmId}
              onChange={(e) => setBgWhrmId(e.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm uppercase"
            />
          </div>
          <div>
            <label htmlFor="bg-reason" className="block text-xs font-medium">
              Clinical Emergency Justification (min 5 chars) *
            </label>
            <textarea
              id="bg-reason"
              required
              minLength={5}
              rows={3}
              value={bgReason}
              onChange={(e) => setBgReason(e.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
            />
          </div>
          <div className="flex justify-end gap-2">
            <button
              type="button"
              onClick={() => setBgOpen(false)}
              className="rounded-lg border border-slate-300 px-3.5 py-2 text-xs font-medium"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={breakGlassMut.isPending}
              className="rounded-lg bg-red-700 px-4 py-2 text-xs font-semibold text-white hover:bg-red-800"
            >
              Invoke Break-Glass
            </button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
