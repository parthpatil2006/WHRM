import { useQueryClient } from '@tanstack/react-query';
import { useEffect, useState, type FormEvent } from 'react';
import { Link, useLocation, useParams } from 'react-router-dom';
import { EmptyState, ErrorState, LoadingSkeleton, StatusBadge } from '../../components/UiStates';
import { apiFetch, downloadAuthenticatedFile } from '../../lib/api';
import type { RecordType } from '../../lib/types';
import {
  useDoctorPatientRecords,
  useDoctorRequests,
  type RecentlyViewedPatient,
} from './doctor.queries';

export function DoctorPatientsPage() {
  const requestsQ = useDoctorRequests();
  const active = (requestsQ.data ?? []).filter((c) => c.status === 'ACTIVE');

  return (
    <div className="rounded-xl border border-slate-200 bg-white p-6">
      <h1 className="text-xl font-bold text-slate-900">Consented Patients</h1>
      <div className="mt-4">
        {requestsQ.isLoading && <LoadingSkeleton rows={3} />}
        {requestsQ.data && active.length === 0 && (
          <EmptyState
            title="No active patient consents"
            description="Submit a consent request from the Doctor Console to view patient records."
            actionLabel="Go to Doctor Console"
            actionTo="/doctor"
          />
        )}
        {active.length > 0 && (
          <div className="space-y-3">
            {active.map((c) => (
              <div
                key={c.id}
                className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-slate-200 p-4"
              >
                <div>
                  <p className="font-semibold text-slate-900">{c.patientName}</p>
                  <p className="font-mono text-xs text-teal-800">{c.patientWhrmId}</p>
                </div>
                <Link
                  to={`/doctor/patients/${c.patientId}`}
                  state={{ patientName: c.patientName, whrmId: c.patientWhrmId }}
                  className="rounded-lg bg-teal-700 px-3.5 py-2 text-xs font-semibold text-white"
                >
                  Open Medical Records
                </Link>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}

export function DoctorPatientDetailPage() {
  const { patientId = '' } = useParams();
  const location = useLocation();
  const qc = useQueryClient();
  const navState = (location.state as { patientName?: string; whrmId?: string } | null) ?? {};

  const recordsQ = useDoctorPatientRecords(patientId);

  const [type, setType] = useState<RecordType>('VISIT_NOTE');
  const [title, setTitle] = useState('');
  const [recordDate, setRecordDate] = useState(() => new Date().toISOString().slice(0, 10));
  const [notes, setNotes] = useState('');
  const [file, setFile] = useState<File | null>(null);
  const [msg, setMsg] = useState<string | null>(null);
  const [err, setErr] = useState<string | null>(null);

  useEffect(() => {
    if (!patientId || !recordsQ.isSuccess) return;
    qc.setQueryData<RecentlyViewedPatient[]>(['doctor', 'recently-viewed'], (prev = []) => {
      const entry: RecentlyViewedPatient = {
        patientId,
        whrmId: navState.whrmId || patientId.slice(0, 8),
        name: navState.patientName || 'Patient',
        viewedAt: new Date().toISOString(),
      };
      return [entry, ...prev.filter((p) => p.patientId !== patientId)].slice(0, 5);
    });
  }, [patientId, recordsQ.isSuccess, navState.patientName, navState.whrmId, qc]);

  const handleAddRecord = async (e: FormEvent) => {
    e.preventDefault();
    setMsg(null);
    setErr(null);
    try {
      const fd = new FormData();
      fd.append('type', type);
      fd.append('title', title);
      fd.append('recordDate', recordDate);
      if (notes) fd.append('notes', notes);
      if (file) fd.append('file', file);

      await apiFetch(`/api/v1/patients/${patientId}/records`, {
        method: 'POST',
        body: fd,
      });
      setTitle('');
      setNotes('');
      setFile(null);
      setMsg('Clinical record added to patient chart.');
      void qc.invalidateQueries({ queryKey: ['doctor', 'patient-records', patientId] });
    } catch (error) {
      setErr(error instanceof Error ? error.message : 'Unable to add record');
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between">
        <div>
          <Link to="/doctor" className="text-sm font-medium text-teal-800 hover:underline">
            ← Back to Doctor Console
          </Link>
          <h1 className="mt-1 text-2xl font-bold text-slate-900">
            {navState.patientName || 'Patient Medical Chart'}
          </h1>
          {navState.whrmId && (
            <p className="font-mono text-sm text-teal-800">{navState.whrmId}</p>
          )}
        </div>
      </div>

      {recordsQ.isError && (
        <ErrorState
          message={
            recordsQ.error instanceof Error
              ? recordsQ.error.message
              : 'Access denied or consent expired'
          }
          onRetry={() => void recordsQ.refetch()}
        />
      )}

      {!recordsQ.isError && (
        <div className="grid gap-6 lg:grid-cols-3">
          {/* AddRecordForm (shown only when consent is active) */}
          <form
            onSubmit={handleAddRecord}
            className="space-y-3 rounded-xl border border-slate-200 bg-white p-5"
          >
            <h2 className="text-base font-semibold text-slate-900">Add Clinical Record</h2>
            {msg && <div className="rounded bg-emerald-50 p-2 text-xs text-emerald-900">{msg}</div>}
            {err && <div className="rounded bg-red-50 p-2 text-xs text-red-800">{err}</div>}
            <div>
              <label htmlFor="dr-type" className="block text-xs font-medium">Type</label>
              <select
                id="dr-type"
                value={type}
                onChange={(e) => setType(e.target.value as RecordType)}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
              >
                <option value="VISIT_NOTE">Visit Note</option>
                <option value="PRESCRIPTION">Prescription</option>
                <option value="REPORT">Report</option>
                <option value="VACCINATION">Vaccination</option>
              </select>
            </div>
            <div>
              <label htmlFor="dr-title" className="block text-xs font-medium">Title *</label>
              <input
                id="dr-title"
                required
                value={title}
                onChange={(e) => setTitle(e.target.value)}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
              />
            </div>
            <div>
              <label htmlFor="dr-date" className="block text-xs font-medium">Date *</label>
              <input
                id="dr-date"
                type="date"
                required
                value={recordDate}
                onChange={(e) => setRecordDate(e.target.value)}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
              />
            </div>
            <div>
              <label htmlFor="dr-notes" className="block text-xs font-medium">Clinical Notes</label>
              <textarea
                id="dr-notes"
                rows={3}
                value={notes}
                onChange={(e) => setNotes(e.target.value)}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
              />
            </div>
            <div>
              <label htmlFor="dr-file" className="block text-xs font-medium">Attachment (optional)</label>
              <input
                id="dr-file"
                type="file"
                accept=".pdf,.jpg,.jpeg,.png"
                onChange={(e) => setFile(e.target.files?.[0] ?? null)}
                className="mt-1 w-full text-xs"
              />
            </div>
            <button
              type="submit"
              className="w-full rounded-lg bg-teal-700 py-2 text-sm font-semibold text-white hover:bg-teal-800"
            >
              Submit Record
            </button>
          </form>

          <div className="rounded-xl border border-slate-200 bg-white p-5 lg:col-span-2">
            <h2 className="text-base font-semibold text-slate-900">Authorized Health Records</h2>
            <div className="mt-3">
              {recordsQ.isLoading && <LoadingSkeleton rows={4} />}
              {recordsQ.data && recordsQ.data.data.length === 0 && (
                <EmptyState title="No records in scope" description="This patient has no records matching your consent scope yet." />
              )}
              {recordsQ.data && recordsQ.data.data.length > 0 && (
                <ul className="divide-y divide-slate-100">
                  {recordsQ.data.data.map((r) => (
                    <li key={r.id} className="flex flex-wrap items-center justify-between gap-2 py-3">
                      <div>
                        <p className="text-sm font-semibold text-slate-900">{r.title}</p>
                        <p className="text-xs text-slate-600">
                          {r.recordDate} • {r.notes || 'No notes'}
                        </p>
                      </div>
                      <div className="flex items-center gap-2">
                        {r.hasAttachment && (
                          <button
                            type="button"
                            onClick={() =>
                              void downloadAuthenticatedFile(
                                `/api/v1/patients/me/records/${r.id}/file`,
                                r.fileOriginalName || 'attachment',
                              )
                            }
                            className="rounded border border-slate-300 px-2.5 py-1 text-xs font-medium"
                          >
                            Download
                          </button>
                        )}
                        <StatusBadge label={r.type} tone="blue" />
                      </div>
                    </li>
                  ))}
                </ul>
              )}
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
