import { useQuery } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { ErrorState, LoadingSkeleton, StatusBadge } from '../../components/UiStates';
import { apiFetch } from '../../lib/api';
import type { EmergencyViewDto } from '../../lib/types';

export function EmergencyViewPage() {
  const { token = '' } = useParams();

  const query = useQuery({
    queryKey: ['emergency-view', token],
    queryFn: () =>
      apiFetch<EmergencyViewDto>(`/api/v1/emergency/${encodeURIComponent(token)}`),
    enabled: Boolean(token),
    retry: false,
  });

  if (query.isLoading) {
    return (
      <div className="mx-auto max-w-2xl rounded-xl border border-slate-200 bg-white p-6">
        <LoadingSkeleton rows={5} />
      </div>
    );
  }

  if (query.isError) {
    return (
      <div className="mx-auto max-w-2xl space-y-4">
        <ErrorState
          message={
            query.error instanceof Error
              ? query.error.message
              : 'Invalid or revoked emergency QR token.'
          }
          onRetry={() => void query.refetch()}
        />
        <Link to="/" className="text-sm font-medium text-teal-800 hover:underline">
          ← Back to Home
        </Link>
      </div>
    );
  }

  const data = query.data;
  if (!data) return null;

  return (
    <div className="mx-auto max-w-2xl space-y-6">
      <div className="rounded-xl border-2 border-red-300 bg-white p-6 shadow-sm">
        <div className="flex flex-wrap items-start justify-between gap-4 border-b border-slate-200 pb-4">
          <div>
            <StatusBadge label="EMERGENCY MEDICAL SUMMARY" tone="red" />
            <h1 className="mt-2 text-2xl font-bold text-slate-900">{data.fullName}</h1>
            <p className="text-sm text-slate-600">Age: {data.age} years</p>
          </div>
          <div className="rounded-lg bg-red-50 px-4 py-2 text-center border border-red-200">
            <p className="text-xs font-semibold uppercase text-red-800">Blood Group</p>
            <p className="text-2xl font-extrabold text-red-900">
              {data.bloodGroup || 'Unknown'}
            </p>
          </div>
        </div>

        <div className="mt-5 grid gap-5 sm:grid-cols-2">
          <div>
            <h2 className="text-sm font-semibold uppercase tracking-wide text-slate-700">
              Allergies
            </h2>
            {data.allergies.length === 0 ? (
              <p className="mt-1 text-sm text-slate-500">None recorded</p>
            ) : (
              <ul className="mt-2 list-disc space-y-1 pl-5 text-sm text-red-900 font-medium">
                {data.allergies.map((item, idx) => (
                  <li key={idx}>{item}</li>
                ))}
              </ul>
            )}
          </div>

          <div>
            <h2 className="text-sm font-semibold uppercase tracking-wide text-slate-700">
              Chronic Conditions
            </h2>
            {data.chronicConditions.length === 0 ? (
              <p className="mt-1 text-sm text-slate-500">None recorded</p>
            ) : (
              <ul className="mt-2 list-disc space-y-1 pl-5 text-sm text-slate-800">
                {data.chronicConditions.map((item, idx) => (
                  <li key={idx}>{item}</li>
                ))}
              </ul>
            )}
          </div>
        </div>

        <div className="mt-5 border-t border-slate-200 pt-4">
          <h2 className="text-sm font-semibold uppercase tracking-wide text-slate-700">
            Critical Ongoing Medications
          </h2>
          {data.criticalMedications.length === 0 ? (
            <p className="mt-1 text-sm text-slate-500">None recorded</p>
          ) : (
            <ul className="mt-2 list-disc space-y-1 pl-5 text-sm text-slate-800">
              {data.criticalMedications.map((item, idx) => (
                <li key={idx}>{item}</li>
              ))}
            </ul>
          )}
        </div>

        <div className="mt-5 rounded-lg bg-slate-100 p-4">
          <h2 className="text-xs font-semibold uppercase tracking-wide text-slate-600">
            Emergency Contact
          </h2>
          <p className="mt-1 text-sm font-semibold text-slate-900">
            {data.emergencyContactName || 'Not provided'}
          </p>
          <p className="text-sm text-slate-700">
            {data.emergencyContactPhone || 'No phone number on file'}
          </p>
        </div>

        <p className="mt-4 text-xs text-slate-500">
          This access event has been logged and emergency alerts have been queued.
        </p>
      </div>
    </div>
  );
}
