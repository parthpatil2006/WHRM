import { useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { Link } from 'react-router-dom';
import {
  EmptyState,
  ErrorState,
  LoadingSkeleton,
  Modal,
  StatusBadge,
} from '../../components/UiStates';
import { ApiError, apiFetch, downloadAuthenticatedFile } from '../../lib/api';
import {
  useConditions,
  useConsentActionMutation,
  useMedications,
  usePatientActiveConsents,
  usePatientEmergencyEvents,
  usePatientPendingConsents,
  usePatientProfile,
  usePatientRecords,
  useQrCardImage,
} from './patient.queries';

export function PatientDashboard() {
  const qc = useQueryClient();
  const profileQ = usePatientProfile();
  const recordsQ = usePatientRecords(1, 5);
  const conditionsQ = useConditions();
  const medicationsQ = useMedications();
  const activeConsentsQ = usePatientActiveConsents();
  const pendingConsentsQ = usePatientPendingConsents();
  const emergencyQ = usePatientEmergencyEvents();

  const [savedToken, setSavedToken] = useState<string | null>(() => {
    try {
      return localStorage.getItem('whrm_emergency_token');
    } catch {
      return null;
    }
  });
  const [regenModalOpen, setRegenModalOpen] = useState(false);
  const [regenError, setRegenError] = useState<string | null>(null);
  const [actionMsg, setActionMsg] = useState<string | null>(null);

  const qrQ = useQrCardImage(savedToken);
  const approveMut = useConsentActionMutation('approve');
  const rejectMut = useConsentActionMutation('reject');
  const revokeMut = useConsentActionMutation('revoke');

  if (profileQ.isLoading) {
    return <LoadingSkeleton rows={6} />;
  }

  if (profileQ.isError && profileQ.error instanceof ApiError && profileQ.error.status === 404) {
    return (
      <div className="mx-auto max-w-xl py-8">
        <EmptyState
          title="Complete your WHRM Patient Profile"
          description="Create your lifetime demographic profile to receive your WHRM ID, emergency QR card, and start uploading medical records."
          actionLabel="Create Patient Profile"
          actionTo="/dashboard/profile"
        />
      </div>
    );
  }

  if (profileQ.isError) {
    return (
      <ErrorState
        message={profileQ.error instanceof Error ? profileQ.error.message : 'Failed to load profile'}
        onRetry={() => void profileQ.refetch()}
      />
    );
  }

  const profile = profileQ.data;
  const activeMedsCount = (medicationsQ.data?.data ?? []).filter((m) => !m.endDate).length;

  const handleRegenerateQr = async () => {
    setRegenError(null);
    try {
      const res = await apiFetch<{ token: string }>(
        '/api/v1/patients/me/emergency-token/regenerate',
        { method: 'POST' },
      );
      setSavedToken(res.token);
      try {
        localStorage.setItem('whrm_emergency_token', res.token);
      } catch {
        // ignore storage errors
      }
      setRegenModalOpen(false);
      setActionMsg('Emergency QR token regenerated. Previous QR cards are now revoked.');
      void qc.invalidateQueries({ queryKey: ['patient', 'qr-card'] });
    } catch (err) {
      setRegenError(err instanceof Error ? err.message : 'Failed to regenerate token');
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-slate-900">
            Welcome, {profile?.fullName}
          </h1>
          <p className="text-sm text-slate-600">
            WHRM ID:{' '}
            <span className="font-mono font-semibold text-teal-800">{profile?.whrmId}</span>
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          <Link
            to="/dashboard/records"
            className="rounded-lg bg-teal-700 px-3.5 py-2 text-sm font-semibold text-white hover:bg-teal-800"
          >
            + Add Medical Record
          </Link>
          <button
            type="button"
            onClick={() =>
              void downloadAuthenticatedFile(
                '/api/v1/patients/me/report/pdf',
                `whrm-report-${profile?.whrmId ?? 'summary'}.pdf`,
              )
            }
            className="rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-sm font-medium text-slate-800 hover:bg-slate-100"
          >
            Download PDF Summary
          </button>
          <button
            type="button"
            onClick={() =>
              void downloadAuthenticatedFile(
                '/api/v1/patients/me/export/csv',
                `whrm-export-${profile?.whrmId ?? 'data'}.csv`,
              )
            }
            className="rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-sm font-medium text-slate-800 hover:bg-slate-100"
          >
            Export CSV
          </button>
        </div>
      </div>

      {actionMsg && (
        <div className="rounded-lg border border-emerald-200 bg-emerald-50 p-3 text-sm text-emerald-900">
          {actionMsg}
        </div>
      )}

      {/* HealthSummaryCard */}
      <section aria-label="Health Summary" className="grid gap-4 sm:grid-cols-3">
        <div className="rounded-xl border border-slate-200 bg-white p-5">
          <p className="text-xs font-semibold uppercase text-slate-500">Blood Group</p>
          <p className="mt-1 text-2xl font-bold text-red-700">
            {profile?.bloodGroup || 'Not set'}
          </p>
        </div>
        <div className="rounded-xl border border-slate-200 bg-white p-5">
          <p className="text-xs font-semibold uppercase text-slate-500">Active Conditions</p>
          <p className="mt-1 text-2xl font-bold text-slate-900">
            {conditionsQ.isLoading ? '—' : conditionsQ.data?.totalElements ?? 0}
          </p>
        </div>
        <div className="rounded-xl border border-slate-200 bg-white p-5">
          <p className="text-xs font-semibold uppercase text-slate-500">Ongoing Medications</p>
          <p className="mt-1 text-2xl font-bold text-slate-900">
            {medicationsQ.isLoading ? '—' : activeMedsCount}
          </p>
        </div>
      </section>

      <div className="grid gap-6 lg:grid-cols-3">
        {/* RecentRecordsList + PendingRequestsList + ActiveConsentsList */}
        <div className="space-y-6 lg:col-span-2">
          {/* PendingRequestsList */}
          <section className="rounded-xl border border-slate-200 bg-white p-5">
            <h2 className="text-base font-semibold text-slate-900">
              Pending Consent Requests
            </h2>
            <div className="mt-3">
              {pendingConsentsQ.isLoading && <LoadingSkeleton rows={2} />}
              {pendingConsentsQ.isError && (
                <ErrorState
                  message="Could not load pending requests"
                  onRetry={() => void pendingConsentsQ.refetch()}
                />
              )}
              {pendingConsentsQ.data && pendingConsentsQ.data.length === 0 && (
                <EmptyState
                  title="No pending requests"
                  description="When a verified doctor requests access to your records, it will appear here."
                />
              )}
              {pendingConsentsQ.data && pendingConsentsQ.data.length > 0 && (
                <div className="space-y-3">
                  {pendingConsentsQ.data.map((c) => (
                    <div
                      key={c.id}
                      className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-amber-200 bg-amber-50 p-3.5"
                    >
                      <div>
                        <p className="text-sm font-semibold text-slate-900">
                          {c.doctorName} ({c.doctorRegistrationNumber || c.doctorEmail})
                        </p>
                        <p className="text-xs text-slate-700">
                          Scope: {c.scope}
                          {c.scopeRecordTypes.length > 0
                            ? ` (${c.scopeRecordTypes.join(', ')})`
                            : ''}{' '}
                          • Expires: {c.expiresAt ? new Date(c.expiresAt).toLocaleString() : 'N/A'}
                        </p>
                      </div>
                      <div className="flex gap-2">
                        <button
                          type="button"
                          onClick={() => approveMut.mutate(c.id)}
                          disabled={approveMut.isPending}
                          className="rounded-lg bg-teal-700 px-3 py-1.5 text-xs font-semibold text-white hover:bg-teal-800"
                        >
                          Approve
                        </button>
                        <button
                          type="button"
                          onClick={() => rejectMut.mutate(c.id)}
                          disabled={rejectMut.isPending}
                          className="rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-semibold text-slate-800 hover:bg-slate-100"
                        >
                          Reject
                        </button>
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </div>
          </section>

          {/* ActiveConsentsList */}
          <section className="rounded-xl border border-slate-200 bg-white p-5">
            <div className="flex items-center justify-between">
              <h2 className="text-base font-semibold text-slate-900">Active Consents</h2>
              <Link
                to="/dashboard/consents"
                className="text-xs font-semibold text-teal-800 hover:underline"
              >
                View full history
              </Link>
            </div>
            <div className="mt-3">
              {activeConsentsQ.isLoading && <LoadingSkeleton rows={2} />}
              {activeConsentsQ.isError && (
                <ErrorState
                  message="Could not load active consents"
                  onRetry={() => void activeConsentsQ.refetch()}
                />
              )}
              {activeConsentsQ.data && activeConsentsQ.data.length === 0 && (
                <EmptyState
                  title="No active consents"
                  description="No doctors currently have active access to your health records."
                />
              )}
              {activeConsentsQ.data && activeConsentsQ.data.length > 0 && (
                <div className="overflow-x-auto">
                  <table className="w-full text-left text-sm">
                    <thead className="border-b border-slate-200 text-xs uppercase text-slate-500">
                      <tr>
                        <th className="py-2 pr-3">Doctor</th>
                        <th className="py-2 pr-3">Scope</th>
                        <th className="py-2 pr-3">Expires</th>
                        <th className="py-2 text-right">Action</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100">
                      {activeConsentsQ.data.map((c) => (
                        <tr key={c.id}>
                          <td className="py-2.5 pr-3 font-medium text-slate-900">
                            {c.doctorName}
                          </td>
                          <td className="py-2.5 pr-3">
                            <StatusBadge label={c.scope} tone="blue" />
                          </td>
                          <td className="py-2.5 pr-3 text-xs text-slate-600">
                            {c.expiresAt ? new Date(c.expiresAt).toLocaleString() : 'Never'}
                          </td>
                          <td className="py-2.5 text-right">
                            <button
                              type="button"
                              onClick={() => revokeMut.mutate(c.id)}
                              disabled={revokeMut.isPending}
                              className="rounded-md border border-red-300 bg-red-50 px-2.5 py-1 text-xs font-semibold text-red-800 hover:bg-red-100"
                            >
                              Revoke
                            </button>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </div>
          </section>

          {/* RecentRecordsList */}
          <section className="rounded-xl border border-slate-200 bg-white p-5">
            <div className="flex items-center justify-between">
              <h2 className="text-base font-semibold text-slate-900">Recent Health Records</h2>
              <Link
                to="/dashboard/records"
                className="text-xs font-semibold text-teal-800 hover:underline"
              >
                Manage all records
              </Link>
            </div>
            <div className="mt-3">
              {recordsQ.isLoading && <LoadingSkeleton rows={3} />}
              {recordsQ.isError && (
                <ErrorState
                  message="Could not load records"
                  onRetry={() => void recordsQ.refetch()}
                />
              )}
              {recordsQ.data && recordsQ.data.data.length === 0 && (
                <EmptyState
                  title="No health records yet"
                  description="Upload lab reports, prescriptions, visit notes, or vaccination certificates."
                  actionLabel="Upload Record"
                  actionTo="/dashboard/records"
                />
              )}
              {recordsQ.data && recordsQ.data.data.length > 0 && (
                <ul className="divide-y divide-slate-100">
                  {recordsQ.data.data.map((r) => (
                    <li key={r.id} className="py-2.5">
                      <Link
                        to={`/dashboard/records/${r.id}`}
                        className="flex items-center justify-between gap-3 rounded-lg p-1.5 hover:bg-slate-50"
                      >
                        <div>
                          <p className="text-sm font-semibold text-slate-900">{r.title}</p>
                          <p className="text-xs text-slate-600">{r.recordDate}</p>
                        </div>
                        <StatusBadge label={r.type} tone="green" />
                      </Link>
                    </li>
                  ))}
                </ul>
              )}
            </div>
          </section>
        </div>

        {/* Right column: QrCardSection + EmergencyAccessHistory */}
        <div className="space-y-6">
          <section className="rounded-xl border border-slate-200 bg-white p-5">
            <h2 className="text-base font-semibold text-slate-900">Emergency QR Health Card</h2>
            <p className="mt-1 text-xs text-slate-600">
              First responders can scan this QR code to view critical allergies, blood group, and
              emergency contact without logging in.
            </p>

            <div className="mt-4 flex flex-col items-center rounded-lg border border-slate-200 bg-slate-50 p-4">
              {qrQ.isLoading && <LoadingSkeleton rows={2} />}
              {qrQ.data && (
                <img
                  src={qrQ.data}
                  alt={`Emergency QR code for ${profile?.fullName ?? 'patient'}`}
                  className="h-44 w-44 rounded border border-slate-200 bg-white p-1"
                />
              )}
              {qrQ.isError && (
                <div className="text-center text-xs text-slate-600">
                  <p>
                    Your emergency token is stored as a one-way SHA-256 hash. Click below to
                    issue a fresh scannable QR card.
                  </p>
                </div>
              )}

              {savedToken && (
                <Link
                  to={`/emergency/${savedToken}`}
                  className="mt-2 text-xs font-semibold text-teal-800 hover:underline"
                >
                  Preview Public Emergency View →
                </Link>
              )}
            </div>

            <div className="mt-4 flex flex-col gap-2">
              <button
                type="button"
                onClick={() => setRegenModalOpen(true)}
                className="w-full rounded-lg bg-teal-700 px-3 py-2 text-xs font-semibold text-white hover:bg-teal-800"
              >
                Regenerate QR Card
              </button>
              <div className="grid grid-cols-2 gap-2">
                <button
                  type="button"
                  onClick={() => {
                    const qs = savedToken ? `?token=${encodeURIComponent(savedToken)}` : '';
                    void downloadAuthenticatedFile(
                      `/api/v1/patients/me/qr-card${qs}`,
                      `whrm-qr-${profile?.whrmId ?? 'card'}.png`,
                    );
                  }}
                  className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs font-semibold text-slate-800 hover:bg-slate-100"
                >
                  Download PNG
                </button>
                <button
                  type="button"
                  onClick={() =>
                    void downloadAuthenticatedFile(
                      '/api/v1/patients/me/report/pdf',
                      `whrm-report-${profile?.whrmId ?? 'summary'}.pdf`,
                    )
                  }
                  className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs font-semibold text-slate-800 hover:bg-slate-100"
                >
                  Download PDF
                </button>
              </div>
            </div>
          </section>

          <section className="rounded-xl border border-slate-200 bg-white p-5">
            <h2 className="text-base font-semibold text-slate-900">Emergency Access History</h2>
            <div className="mt-3">
              {emergencyQ.isLoading && <LoadingSkeleton rows={2} />}
              {emergencyQ.isError && (
                <ErrorState
                  message="Could not load emergency events"
                  onRetry={() => void emergencyQ.refetch()}
                />
              )}
              {emergencyQ.data && emergencyQ.data.length === 0 && (
                <EmptyState
                  title="No emergency accesses"
                  description="QR scans and break-glass events for your card appear here."
                />
              )}
              {emergencyQ.data && emergencyQ.data.length > 0 && (
                <ul className="divide-y divide-slate-100 text-xs">
                  {emergencyQ.data.map((ev) => (
                    <li key={ev.id} className="py-2">
                      <div className="flex items-center justify-between">
                        <StatusBadge
                          label={ev.accessType}
                          tone={ev.accessType === 'BREAK_GLASS' ? 'red' : 'amber'}
                        />
                        <span className="text-slate-500">
                          {new Date(ev.createdAt).toLocaleString()}
                        </span>
                      </div>
                      <p className="mt-1 text-slate-600">IP: {ev.ipAddress || 'unknown'}</p>
                    </li>
                  ))}
                </ul>
              )}
            </div>
          </section>
        </div>
      </div>

      <Modal
        open={regenModalOpen}
        title="Regenerate Emergency QR Token?"
        onClose={() => setRegenModalOpen(false)}
      >
        <p className="text-sm text-slate-700">
          Generating a new token immediately revokes any previously printed QR card. Continue?
        </p>
        {regenError && <p className="mt-2 text-xs text-red-700">{regenError}</p>}
        <div className="mt-5 flex justify-end gap-2">
          <button
            type="button"
            onClick={() => setRegenModalOpen(false)}
            className="rounded-lg border border-slate-300 px-3.5 py-2 text-sm font-medium text-slate-700"
          >
            Cancel
          </button>
          <button
            type="button"
            onClick={() => void handleRegenerateQr()}
            className="rounded-lg bg-red-700 px-3.5 py-2 text-sm font-semibold text-white hover:bg-red-800"
          >
            Regenerate Now
          </button>
        </div>
      </Modal>
    </div>
  );
}
