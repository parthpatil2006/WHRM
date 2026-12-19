import { useState } from 'react';
import { EmptyState, ErrorState, LoadingSkeleton, Modal, StatusBadge } from '../../components/UiStates';
import { downloadAuthenticatedFile } from '../../lib/api';
import {
  useAdminAudit,
  useAdminEmergencyEvents,
  useAdminUsers,
  useDoctorReviewMutation,
  useMarkEmergencyReviewedMutation,
  useSoftDeleteUserMutation,
  useUnverifiedDoctors,
} from './admin.queries';

export function AdminDoctorQueuePage() {
  const doctorsQ = useUnverifiedDoctors();
  const approve = useDoctorReviewMutation('approve');
  const reject = useDoctorReviewMutation('reject');

  return (
    <div className="rounded-xl border border-slate-200 bg-white p-6">
      <h1 className="text-xl font-bold text-slate-900">Unverified Doctor Queue</h1>
      <div className="mt-4">
        {doctorsQ.isLoading && <LoadingSkeleton rows={4} />}
        {doctorsQ.isError && (
          <ErrorState message="Failed to load queue" onRetry={() => void doctorsQ.refetch()} />
        )}
        {doctorsQ.data && doctorsQ.data.data.length === 0 && (
          <EmptyState title="No unverified doctors" description="All doctor applications are processed." />
        )}
        {doctorsQ.data && doctorsQ.data.data.length > 0 && (
          <div className="space-y-3">
            {doctorsQ.data.data.map((d) => (
              <div key={d.id} className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-slate-200 p-4">
                <div>
                  <p className="font-semibold text-slate-900">{d.fullName}</p>
                  <p className="text-xs text-slate-600">
                    {d.email} • Reg #: {d.registrationNumber}
                  </p>
                </div>
                <div className="flex gap-2">
                  <button
                    type="button"
                    onClick={() => approve.mutate(d.id)}
                    className="rounded-lg bg-teal-700 px-3 py-1.5 text-xs font-semibold text-white"
                  >
                    Approve
                  </button>
                  <button
                    type="button"
                    onClick={() => reject.mutate(d.id)}
                    className="rounded-lg border border-red-300 bg-red-50 px-3 py-1.5 text-xs font-semibold text-red-800"
                  >
                    Reject
                  </button>
                </div>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}

export function AdminUsersPage() {
  const usersQ = useAdminUsers();
  const deleteMut = useSoftDeleteUserMutation();
  const [confirmUserId, setConfirmUserId] = useState<string | null>(null);

  return (
    <div className="rounded-xl border border-slate-200 bg-white p-6">
      <h1 className="text-xl font-bold text-slate-900">User Accounts</h1>
      <div className="mt-4">
        {usersQ.isLoading && <LoadingSkeleton rows={4} />}
        {usersQ.data && (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-sm">
              <thead className="border-b border-slate-200 text-xs uppercase text-slate-500">
                <tr>
                  <th className="py-2 pr-3">Email</th>
                  <th className="py-2 pr-3">Role</th>
                  <th className="py-2 pr-3">Verified</th>
                  <th className="py-2 text-right">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {usersQ.data.data.map((u) => (
                  <tr key={u.id}>
                    <td className="py-2.5 pr-3">{u.email}</td>
                    <td className="py-2.5 pr-3">
                      <StatusBadge label={u.role} tone="blue" />
                    </td>
                    <td className="py-2.5 pr-3">
                      <StatusBadge
                        label={u.emailVerified ? 'Verified' : 'Unverified'}
                        tone={u.emailVerified ? 'green' : 'amber'}
                      />
                    </td>
                    <td className="py-2.5 text-right">
                      {u.role !== 'ADMIN' && (
                        <button
                          type="button"
                          onClick={() => setConfirmUserId(u.id)}
                          className="rounded border border-red-300 bg-red-50 px-2.5 py-1 text-xs font-semibold text-red-800"
                        >
                          Soft Delete
                        </button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>

      <Modal
        open={Boolean(confirmUserId)}
        title="Soft-Delete User Account?"
        onClose={() => setConfirmUserId(null)}
      >
        <p className="text-sm text-slate-700">
          This revokes active refresh tokens and disables login for this user while preserving audit
          integrity.
        </p>
        <div className="mt-4 flex justify-end gap-2">
          <button
            type="button"
            onClick={() => setConfirmUserId(null)}
            className="rounded-lg border border-slate-300 px-3 py-1.5 text-xs font-medium"
          >
            Cancel
          </button>
          <button
            type="button"
            onClick={() => {
              if (confirmUserId) {
                deleteMut.mutate(confirmUserId);
                setConfirmUserId(null);
              }
            }}
            className="rounded-lg bg-red-700 px-3.5 py-1.5 text-xs font-semibold text-white"
          >
            Confirm Delete
          </button>
        </div>
      </Modal>
    </div>
  );
}

export function AdminEmergencyPage() {
  const [cursor, setCursor] = useState<string | undefined>(undefined);
  const eventsQ = useAdminEmergencyEvents(cursor);
  const reviewMut = useMarkEmergencyReviewedMutation();

  return (
    <div className="rounded-xl border border-slate-200 bg-white p-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-xl font-bold text-slate-900">All Emergency Events</h1>
        <div className="flex gap-2">
          <button
            type="button"
            onClick={() =>
              void downloadAuthenticatedFile(
                '/api/v1/admin/reports/emergency?format=csv',
                'whrm-emergency-report.csv',
              )
            }
            className="rounded-lg border border-slate-300 px-3 py-1.5 text-xs font-semibold"
          >
            Export CSV
          </button>
          <button
            type="button"
            onClick={() =>
              void downloadAuthenticatedFile(
                '/api/v1/admin/reports/emergency?format=pdf',
                'whrm-emergency-report.pdf',
              )
            }
            className="rounded-lg border border-slate-300 px-3 py-1.5 text-xs font-semibold"
          >
            Export PDF
          </button>
        </div>
      </div>
      <div className="mt-4">
        {eventsQ.isLoading && <LoadingSkeleton rows={4} />}
        {eventsQ.data && eventsQ.data.data.length === 0 && (
          <EmptyState title="No emergency events" description="QR scans and break-glass actions appear here." />
        )}
        {eventsQ.data && eventsQ.data.data.length > 0 && (
          <>
            <div className="overflow-x-auto">
              <table className="w-full text-left text-xs">
                <thead className="border-b border-slate-200 uppercase text-slate-500">
                  <tr>
                    <th className="py-2 pr-3">Time</th>
                    <th className="py-2 pr-3">Patient</th>
                    <th className="py-2 pr-3">Type</th>
                    <th className="py-2 pr-3">Reason / IP</th>
                    <th className="py-2 text-right">Action</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {eventsQ.data.data.map((ev) => (
                    <tr key={ev.id} className={ev.reviewed ? '' : 'bg-amber-50/70'}>
                      <td className="py-2 pr-3">{new Date(ev.createdAt).toLocaleString()}</td>
                      <td className="py-2 pr-3">{ev.patientName} ({ev.patientWhrmId})</td>
                      <td className="py-2 pr-3">{ev.accessType}</td>
                      <td className="py-2 pr-3">{ev.breakGlassReason || ev.ipAddress || '-'}</td>
                      <td className="py-2 text-right">
                        {ev.reviewed ? (
                          <StatusBadge label="Reviewed" tone="green" />
                        ) : (
                          <button
                            type="button"
                            onClick={() => reviewMut.mutate(ev.id)}
                            className="rounded bg-slate-900 px-2.5 py-1 text-xs font-semibold text-white"
                          >
                            Mark Reviewed
                          </button>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            {eventsQ.data.hasMore && eventsQ.data.nextCursor && (
              <button
                type="button"
                onClick={() => setCursor(eventsQ.data?.nextCursor ?? undefined)}
                className="mt-4 rounded-lg border border-slate-300 px-3 py-1.5 text-xs font-semibold"
              >
                Next Page →
              </button>
            )}
          </>
        )}
      </div>
    </div>
  );
}

export function AdminAuditPage() {
  const [cursor, setCursor] = useState<string | undefined>(undefined);
  const auditQ = useAdminAudit({ cursor });

  return (
    <div className="rounded-xl border border-slate-200 bg-white p-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-xl font-bold text-slate-900">Full Audit Log</h1>
        <div className="flex gap-2">
          <button
            type="button"
            onClick={() =>
              void downloadAuthenticatedFile(
                '/api/v1/admin/reports/audit?format=csv',
                'whrm-audit-report.csv',
              )
            }
            className="rounded-lg border border-slate-300 px-3 py-1.5 text-xs font-semibold"
          >
            Export CSV
          </button>
          <button
            type="button"
            onClick={() =>
              void downloadAuthenticatedFile(
                '/api/v1/admin/reports/audit?format=pdf',
                'whrm-audit-report.pdf',
              )
            }
            className="rounded-lg border border-slate-300 px-3 py-1.5 text-xs font-semibold"
          >
            Export PDF
          </button>
        </div>
      </div>
      <div className="mt-4">
        {auditQ.isLoading && <LoadingSkeleton rows={5} />}
        {auditQ.data && (
          <>
            <div className="overflow-x-auto">
              <table className="w-full text-left text-xs">
                <thead className="border-b border-slate-200 uppercase text-slate-500">
                  <tr>
                    <th className="py-2 pr-3">Timestamp</th>
                    <th className="py-2 pr-3">Event</th>
                    <th className="py-2 pr-3">Outcome</th>
                    <th className="py-2 pr-3">Actor</th>
                    <th className="py-2">IP</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {auditQ.data.data.map((a) => (
                    <tr key={a.id}>
                      <td className="py-2 pr-3">{new Date(a.createdAt).toLocaleString()}</td>
                      <td className="py-2 pr-3 font-mono font-semibold">{a.eventType}</td>
                      <td className="py-2 pr-3">{a.outcome}</td>
                      <td className="py-2 pr-3 font-mono text-[11px]">{a.actorUserId || '-'}</td>
                      <td className="py-2">{a.ipAddress || '-'}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            {auditQ.data.hasMore && auditQ.data.nextCursor && (
              <button
                type="button"
                onClick={() => setCursor(auditQ.data?.nextCursor ?? undefined)}
                className="mt-4 rounded-lg border border-slate-300 px-3 py-1.5 text-xs font-semibold"
              >
                Next Page →
              </button>
            )}
          </>
        )}
      </div>
    </div>
  );
}
