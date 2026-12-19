import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { EmptyState, ErrorState, LoadingSkeleton, StatusBadge } from '../../components/UiStates';
import { downloadAuthenticatedFile } from '../../lib/api';
import {
  useAdminAudit,
  useAdminEmergencyEvents,
  useAdminSummary,
  useDoctorReviewMutation,
  useMarkEmergencyReviewedMutation,
  useSystemHealth,
  useUnverifiedDoctors,
} from './admin.queries';

export function AdminDashboard() {
  const summaryQ = useAdminSummary();
  const healthQ = useSystemHealth();
  const doctorsQ = useUnverifiedDoctors();
  const eventsQ = useAdminEmergencyEvents();

  const approveDoc = useDoctorReviewMutation('approve');
  const rejectDoc = useDoctorReviewMutation('reject');
  const reviewEvent = useMarkEmergencyReviewedMutation();

  const [auditFilters, setAuditFilters] = useState({
    userId: '',
    eventType: '',
    from: '',
    to: '',
    cursor: undefined as string | undefined,
  });
  const [appliedFilters, setAppliedFilters] = useState(auditFilters);
  const auditQ = useAdminAudit(appliedFilters);

  const handleAuditSearch = (e: FormEvent) => {
    e.preventDefault();
    setAppliedFilters({ ...auditFilters, cursor: undefined });
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <h1 className="text-2xl font-bold text-slate-900">Admin Control Center</h1>
        <div className="flex flex-wrap gap-2">
          <button
            type="button"
            onClick={() =>
              void downloadAuthenticatedFile(
                '/api/v1/admin/reports/emergency?format=pdf',
                'whrm-emergency-report.pdf',
              )
            }
            className="rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-semibold text-slate-800 hover:bg-slate-100"
          >
            Emergency PDF Report
          </button>
          <button
            type="button"
            onClick={() =>
              void downloadAuthenticatedFile(
                '/api/v1/admin/reports/audit?format=csv',
                'whrm-audit-report.csv',
              )
            }
            className="rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-semibold text-slate-800 hover:bg-slate-100"
          >
            Audit CSV Report
          </button>
        </div>
      </div>

      {/* SummaryCards */}
      <section aria-label="Platform Summary" className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <div className="rounded-xl border border-slate-200 bg-white p-5">
          <p className="text-xs font-semibold uppercase text-slate-500">Total Users</p>
          <p className="mt-1 text-2xl font-bold text-slate-900">
            {summaryQ.isLoading ? '—' : summaryQ.data?.totalUsers ?? 0}
          </p>
        </div>
        <div className="rounded-xl border border-slate-200 bg-white p-5">
          <p className="text-xs font-semibold uppercase text-slate-500">Total Patients</p>
          <p className="mt-1 text-2xl font-bold text-slate-900">
            {summaryQ.isLoading ? '—' : summaryQ.data?.totalPatients ?? 0}
          </p>
        </div>
        <div className="rounded-xl border border-slate-200 bg-white p-5">
          <p className="text-xs font-semibold uppercase text-slate-500">Verified Doctors</p>
          <p className="mt-1 text-2xl font-bold text-teal-800">
            {summaryQ.isLoading ? '—' : summaryQ.data?.totalDoctorsVerified ?? 0}
          </p>
        </div>
        <div className="rounded-xl border border-slate-200 bg-white p-5">
          <p className="text-xs font-semibold uppercase text-slate-500">Emergency Events Today</p>
          <p className="mt-1 text-2xl font-bold text-amber-800">
            {summaryQ.isLoading ? '—' : summaryQ.data?.emergencyEventsToday ?? 0}
          </p>
        </div>
      </section>

      <div className="grid gap-6 lg:grid-cols-3">
        {/* DoctorVerificationQueue */}
        <section className="rounded-xl border border-slate-200 bg-white p-5 lg:col-span-2">
          <div className="flex items-center justify-between">
            <h2 className="text-base font-semibold text-slate-900">Doctor Verification Queue</h2>
            <Link to="/admin/doctors" className="text-xs font-semibold text-teal-800 hover:underline">
              Full queue
            </Link>
          </div>
          <div className="mt-3">
            {doctorsQ.isLoading && <LoadingSkeleton rows={3} />}
            {doctorsQ.isError && (
              <ErrorState
                message="Could not load unverified doctors"
                onRetry={() => void doctorsQ.refetch()}
              />
            )}
            {doctorsQ.data && doctorsQ.data.data.length === 0 && (
              <EmptyState
                title="Queue is clear"
                description="All pending doctor registrations have been reviewed."
              />
            )}
            {doctorsQ.data && doctorsQ.data.data.length > 0 && (
              <div className="overflow-x-auto">
                <table className="w-full text-left text-sm">
                  <thead className="border-b border-slate-200 text-xs uppercase text-slate-500">
                    <tr>
                      <th className="py-2 pr-3">Name</th>
                      <th className="py-2 pr-3">Reg #</th>
                      <th className="py-2 pr-3">Registered</th>
                      <th className="py-2 text-right">Actions</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {doctorsQ.data.data.map((d) => (
                      <tr key={d.id}>
                        <td className="py-2.5 pr-3">
                          <p className="font-semibold text-slate-900">{d.fullName}</p>
                          <p className="text-xs text-slate-500">{d.email}</p>
                        </td>
                        <td className="py-2.5 pr-3 font-mono text-xs">{d.registrationNumber}</td>
                        <td className="py-2.5 pr-3 text-xs text-slate-600">
                          {new Date(d.createdAt).toLocaleDateString()}
                        </td>
                        <td className="py-2.5 text-right space-x-2">
                          <button
                            type="button"
                            onClick={() => approveDoc.mutate(d.id)}
                            disabled={approveDoc.isPending}
                            className="rounded-md bg-teal-700 px-2.5 py-1 text-xs font-semibold text-white hover:bg-teal-800"
                          >
                            Approve
                          </button>
                          <button
                            type="button"
                            onClick={() => rejectDoc.mutate(d.id)}
                            disabled={rejectDoc.isPending}
                            className="rounded-md border border-red-300 bg-red-50 px-2.5 py-1 text-xs font-semibold text-red-800 hover:bg-red-100"
                          >
                            Reject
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

        {/* SystemHealthWidget */}
        <section className="rounded-xl border border-slate-200 bg-white p-5">
          <div className="flex items-center justify-between">
            <h2 className="text-base font-semibold text-slate-900">System Health</h2>
            {healthQ.data && (
              <StatusBadge
                label={healthQ.data.status}
                tone={healthQ.data.status === 'UP' ? 'green' : 'red'}
              />
            )}
          </div>
          <div className="mt-3">
            {healthQ.isLoading && <LoadingSkeleton rows={3} />}
            {healthQ.isError && (
              <ErrorState message="Health probe unavailable" onRetry={() => void healthQ.refetch()} />
            )}
            {healthQ.data?.components && (
              <ul className="divide-y divide-slate-100 text-xs">
                {Object.entries(healthQ.data.components).map(([name, comp]) => (
                  <li key={name} className="flex items-center justify-between py-2">
                    <span className="font-medium text-slate-700">{name}</span>
                    <StatusBadge
                      label={comp.status}
                      tone={comp.status === 'UP' ? 'green' : 'red'}
                    />
                  </li>
                ))}
              </ul>
            )}
          </div>
        </section>
      </div>

      {/* EmergencyEventsTable */}
      <section className="rounded-xl border border-slate-200 bg-white p-5">
        <div className="flex items-center justify-between">
          <h2 className="text-base font-semibold text-slate-900">Emergency Access Events</h2>
          <Link to="/admin/emergency" className="text-xs font-semibold text-teal-800 hover:underline">
            View all
          </Link>
        </div>
        <div className="mt-3">
          {eventsQ.isLoading && <LoadingSkeleton rows={3} />}
          {eventsQ.isError && (
            <ErrorState message="Failed to load events" onRetry={() => void eventsQ.refetch()} />
          )}
          {eventsQ.data && eventsQ.data.data.length === 0 && (
            <EmptyState
              title="No emergency events"
              description="QR scans and break-glass actions appear here for admin review."
            />
          )}
          {eventsQ.data && eventsQ.data.data.length > 0 && (
            <div className="overflow-x-auto">
              <table className="w-full text-left text-xs">
                <thead className="border-b border-slate-200 uppercase text-slate-500">
                  <tr>
                    <th className="py-2 pr-3">Timestamp</th>
                    <th className="py-2 pr-3">Patient</th>
                    <th className="py-2 pr-3">Type</th>
                    <th className="py-2 pr-3">Reason / IP</th>
                    <th className="py-2 text-right">Review</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {eventsQ.data.data.map((ev) => (
                    <tr key={ev.id} className={ev.reviewed ? '' : 'bg-amber-50/70'}>
                      <td className="py-2 pr-3">{new Date(ev.createdAt).toLocaleString()}</td>
                      <td className="py-2 pr-3 font-medium">
                        {ev.patientName} ({ev.patientWhrmId})
                      </td>
                      <td className="py-2 pr-3">
                        <StatusBadge
                          label={ev.accessType}
                          tone={ev.accessType === 'BREAK_GLASS' ? 'red' : 'amber'}
                        />
                      </td>
                      <td className="py-2 pr-3 text-slate-700">
                        {ev.breakGlassReason || ev.ipAddress || '-'}
                      </td>
                      <td className="py-2 text-right">
                        {ev.reviewed ? (
                          <StatusBadge label="Reviewed" tone="green" />
                        ) : (
                          <button
                            type="button"
                            onClick={() => reviewEvent.mutate(ev.id)}
                            disabled={reviewEvent.isPending}
                            className="rounded bg-slate-900 px-2.5 py-1 text-xs font-semibold text-white hover:bg-slate-800"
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
          )}
        </div>
      </section>

      {/* AuditSearch */}
      <section className="rounded-xl border border-slate-200 bg-white p-5">
        <h2 className="text-base font-semibold text-slate-900">Audit Log Search</h2>
        <form onSubmit={handleAuditSearch} className="mt-3 grid gap-3 sm:grid-cols-5">
          <div>
            <label htmlFor="aud-uid" className="block text-xs font-medium text-slate-600">User ID</label>
            <input
              id="aud-uid"
              placeholder="UUID"
              value={auditFilters.userId}
              onChange={(e) => setAuditFilters({ ...auditFilters, userId: e.target.value })}
              className="mt-1 w-full rounded-lg border border-slate-300 px-2.5 py-1.5 text-xs"
            />
          </div>
          <div>
            <label htmlFor="aud-type" className="block text-xs font-medium text-slate-600">Event Type</label>
            <input
              id="aud-type"
              placeholder="LOGIN_SUCCESS"
              value={auditFilters.eventType}
              onChange={(e) => setAuditFilters({ ...auditFilters, eventType: e.target.value })}
              className="mt-1 w-full rounded-lg border border-slate-300 px-2.5 py-1.5 text-xs"
            />
          </div>
          <div>
            <label htmlFor="aud-from" className="block text-xs font-medium text-slate-600">From</label>
            <input
              id="aud-from"
              type="datetime-local"
              value={auditFilters.from}
              onChange={(e) => setAuditFilters({ ...auditFilters, from: e.target.value })}
              className="mt-1 w-full rounded-lg border border-slate-300 px-2.5 py-1.5 text-xs"
            />
          </div>
          <div>
            <label htmlFor="aud-to" className="block text-xs font-medium text-slate-600">To</label>
            <input
              id="aud-to"
              type="datetime-local"
              value={auditFilters.to}
              onChange={(e) => setAuditFilters({ ...auditFilters, to: e.target.value })}
              className="mt-1 w-full rounded-lg border border-slate-300 px-2.5 py-1.5 text-xs"
            />
          </div>
          <div className="flex items-end">
            <button
              type="submit"
              className="w-full rounded-lg bg-teal-700 px-3 py-1.5 text-xs font-semibold text-white hover:bg-teal-800"
            >
              Search Audit
            </button>
          </div>
        </form>

        <div className="mt-4">
          {auditQ.isLoading && <LoadingSkeleton rows={3} />}
          {auditQ.data && auditQ.data.data.length === 0 && (
            <EmptyState title="No matching audit entries" description="Adjust filters and search again." />
          )}
          {auditQ.data && auditQ.data.data.length > 0 && (
            <>
              <div className="overflow-x-auto">
                <table className="w-full text-left text-xs">
                  <thead className="border-b border-slate-200 uppercase text-slate-500">
                    <tr>
                      <th className="py-2 pr-3">Time</th>
                      <th className="py-2 pr-3">Event</th>
                      <th className="py-2 pr-3">Outcome</th>
                      <th className="py-2 pr-3">Actor</th>
                      <th className="py-2">Resource</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {auditQ.data.data.map((a) => (
                      <tr key={a.id}>
                        <td className="py-2 pr-3">{new Date(a.createdAt).toLocaleString()}</td>
                        <td className="py-2 pr-3 font-mono font-semibold">{a.eventType}</td>
                        <td className="py-2 pr-3">
                          <StatusBadge
                            label={a.outcome}
                            tone={a.outcome === 'SUCCESS' ? 'green' : 'red'}
                          />
                        </td>
                        <td className="py-2 pr-3 font-mono text-[11px]">{a.actorUserId || '-'}</td>
                        <td className="py-2">{a.targetResourceType || '-'}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              {auditQ.data.hasMore && auditQ.data.nextCursor && (
                <button
                  type="button"
                  onClick={() =>
                    setAppliedFilters({
                      ...appliedFilters,
                      cursor: auditQ.data?.nextCursor ?? undefined,
                    })
                  }
                  className="mt-3 rounded-lg border border-slate-300 px-3 py-1.5 text-xs font-semibold"
                >
                  Next Page →
                </button>
              )}
            </>
          )}
        </div>
      </section>
    </div>
  );
}
