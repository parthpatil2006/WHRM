import { useQueryClient } from '@tanstack/react-query';
import { useEffect, useState, type FormEvent } from 'react';
import { Link, useParams } from 'react-router-dom';
import {
  EmptyState,
  ErrorState,
  LoadingSkeleton,
  StatusBadge,
} from '../../components/UiStates';
import { ApiError, apiFetch, downloadAuthenticatedFile } from '../../lib/api';
import type { AllergySeverity, RecordType } from '../../lib/types';
import {
  useAllergies,
  useConditions,
  useConsentActionMutation,
  useMedications,
  usePatientAudit,
  usePatientConsentHistory,
  usePatientProfile,
  usePatientRecords,
  useRecordDetail,
  useRecordVersions,
} from './patient.queries';

export function PatientProfilePage() {
  const qc = useQueryClient();
  const profileQ = usePatientProfile();
  const isNew =
    profileQ.isError && profileQ.error instanceof ApiError && profileQ.error.status === 404;

  const [form, setForm] = useState({
    fullName: '',
    dateOfBirth: '',
    gender: '',
    bloodGroup: '',
    address: '',
    emergencyContactName: '',
    emergencyContactPhone: '',
    emergencyContactEmail: '',
    insurerName: '',
    insurerPolicyNumber: '',
    insurerEmail: '',
  });
  const [statusMsg, setStatusMsg] = useState<string | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (profileQ.data) {
      const p = profileQ.data;
      setForm({
        fullName: p.fullName || '',
        dateOfBirth: p.dateOfBirth || '',
        gender: p.gender || '',
        bloodGroup: p.bloodGroup || '',
        address: p.address || '',
        emergencyContactName: p.emergencyContactName || '',
        emergencyContactPhone: p.emergencyContactPhone || '',
        emergencyContactEmail: p.emergencyContactEmail || '',
        insurerName: p.insurerName || '',
        insurerPolicyNumber: p.insurerPolicyNumber || '',
        insurerEmail: p.insurerEmail || '',
      });
    }
  }, [profileQ.data]);

  if (profileQ.isLoading) return <LoadingSkeleton rows={5} />;

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setSaving(true);
    setStatusMsg(null);
    setErrorMsg(null);
    try {
      const res = await apiFetch<{ whrmId: string; emergencyToken?: string | null }>(
        '/api/v1/patients/me/profile',
        {
          method: isNew ? 'POST' : 'PUT',
          body: JSON.stringify({
            ...form,
            emergencyContactEmail: form.emergencyContactEmail || null,
            insurerEmail: form.insurerEmail || null,
          }),
        },
      );
      if (res.emergencyToken) {
        try {
          localStorage.setItem('whrm_emergency_token', res.emergencyToken);
        } catch {
          // ignore
        }
      }
      setStatusMsg(
        isNew
          ? `Profile created! Assigned WHRM ID: ${res.whrmId}`
          : 'Profile updated successfully.',
      );
      void qc.invalidateQueries({ queryKey: ['patient', 'profile'] });
    } catch (err) {
      setErrorMsg(err instanceof ApiError ? err.message : 'Unable to save profile');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="mx-auto max-w-2xl rounded-xl border border-slate-200 bg-white p-6">
      <h1 className="text-xl font-bold text-slate-900">
        {isNew ? 'Create Patient Profile' : 'Patient Demographic Profile'}
      </h1>
      {profileQ.data && (
        <p className="mt-1 text-sm text-slate-600">
          Lifetime WHRM ID:{' '}
          <span className="font-mono font-semibold text-teal-800">{profileQ.data.whrmId}</span>
        </p>
      )}
      {statusMsg && (
        <div className="mt-4 rounded-lg bg-emerald-50 p-3 text-sm text-emerald-900">{statusMsg}</div>
      )}
      {errorMsg && (
        <div className="mt-4 rounded-lg bg-red-50 p-3 text-sm text-red-800">{errorMsg}</div>
      )}

      <form onSubmit={handleSubmit} className="mt-5 grid gap-4 sm:grid-cols-2">
        <div className="sm:col-span-2">
          <label htmlFor="pf-name" className="block text-sm font-medium text-slate-800">
            Full Name *
          </label>
          <input
            id="pf-name"
            required
            value={form.fullName}
            onChange={(e) => setForm({ ...form, fullName: e.target.value })}
            className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
          />
        </div>
        <div>
          <label htmlFor="pf-dob" className="block text-sm font-medium text-slate-800">
            Date of Birth *
          </label>
          <input
            id="pf-dob"
            type="date"
            required
            value={form.dateOfBirth}
            onChange={(e) => setForm({ ...form, dateOfBirth: e.target.value })}
            className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
          />
        </div>
        <div>
          <label htmlFor="pf-blood" className="block text-sm font-medium text-slate-800">
            Blood Group
          </label>
          <input
            id="pf-blood"
            placeholder="e.g. O+"
            value={form.bloodGroup}
            onChange={(e) => setForm({ ...form, bloodGroup: e.target.value })}
            className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
          />
        </div>
        <div>
          <label htmlFor="pf-gender" className="block text-sm font-medium text-slate-800">
            Gender
          </label>
          <input
            id="pf-gender"
            value={form.gender}
            onChange={(e) => setForm({ ...form, gender: e.target.value })}
            className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
          />
        </div>
        <div>
          <label htmlFor="pf-address" className="block text-sm font-medium text-slate-800">
            Address (AES-GCM Encrypted)
          </label>
          <input
            id="pf-address"
            value={form.address}
            onChange={(e) => setForm({ ...form, address: e.target.value })}
            className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
          />
        </div>
        <div>
          <label htmlFor="pf-ec-name" className="block text-sm font-medium text-slate-800">
            Emergency Contact Name (Encrypted)
          </label>
          <input
            id="pf-ec-name"
            value={form.emergencyContactName}
            onChange={(e) => setForm({ ...form, emergencyContactName: e.target.value })}
            className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
          />
        </div>
        <div>
          <label htmlFor="pf-ec-phone" className="block text-sm font-medium text-slate-800">
            Emergency Contact Phone (Encrypted)
          </label>
          <input
            id="pf-ec-phone"
            value={form.emergencyContactPhone}
            onChange={(e) => setForm({ ...form, emergencyContactPhone: e.target.value })}
            className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
          />
        </div>
        <div>
          <label htmlFor="pf-ec-email" className="block text-sm font-medium text-slate-800">
            Emergency Contact Email
          </label>
          <input
            id="pf-ec-email"
            type="email"
            value={form.emergencyContactEmail}
            onChange={(e) => setForm({ ...form, emergencyContactEmail: e.target.value })}
            className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
          />
        </div>
        <div>
          <label htmlFor="pf-ins-name" className="block text-sm font-medium text-slate-800">
            Insurer Name (Encrypted)
          </label>
          <input
            id="pf-ins-name"
            value={form.insurerName}
            onChange={(e) => setForm({ ...form, insurerName: e.target.value })}
            className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
          />
        </div>
        <div>
          <label htmlFor="pf-ins-pol" className="block text-sm font-medium text-slate-800">
            Insurer Policy Number (Encrypted)
          </label>
          <input
            id="pf-ins-pol"
            value={form.insurerPolicyNumber}
            onChange={(e) => setForm({ ...form, insurerPolicyNumber: e.target.value })}
            className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
          />
        </div>
        <div>
          <label htmlFor="pf-ins-email" className="block text-sm font-medium text-slate-800">
            Insurer Alert Email
          </label>
          <input
            id="pf-ins-email"
            type="email"
            value={form.insurerEmail}
            onChange={(e) => setForm({ ...form, insurerEmail: e.target.value })}
            className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
          />
        </div>

        <div className="sm:col-span-2 pt-2">
          <button
            type="submit"
            disabled={saving}
            className="rounded-lg bg-teal-700 px-5 py-2.5 text-sm font-semibold text-white hover:bg-teal-800 disabled:opacity-60"
          >
            {saving ? 'Saving...' : isNew ? 'Create Profile & Generate WHRM ID' : 'Save Changes'}
          </button>
        </div>
      </form>
    </div>
  );
}

export function PatientRecordsPage() {
  const qc = useQueryClient();
  const [tab, setTab] = useState<'records' | 'allergies' | 'conditions' | 'medications'>('records');
  const recordsQ = usePatientRecords(1, 25);
  const allergiesQ = useAllergies();
  const conditionsQ = useConditions();
  const medicationsQ = useMedications();

  // Record upload form
  const [recType, setRecType] = useState<RecordType>('REPORT');
  const [recTitle, setRecTitle] = useState('');
  const [recDate, setRecDate] = useState(() => new Date().toISOString().slice(0, 10));
  const [recNotes, setRecNotes] = useState('');
  const [recFile, setRecFile] = useState<File | null>(null);
  const [msg, setMsg] = useState<string | null>(null);
  const [err, setErr] = useState<string | null>(null);

  // Allergy / Condition / Medication forms
  const [allergyForm, setAllergyForm] = useState<{
    substance: string;
    reaction: string;
    severity: AllergySeverity;
  }>({ substance: '', reaction: '', severity: 'MODERATE' });
  const [condForm, setCondForm] = useState({ name: '', icdCode: '', notes: '' });
  const [medForm, setMedForm] = useState({
    name: '',
    dosage: '',
    frequency: '',
    prescribingDoctor: '',
  });

  const handleUploadRecord = async (e: FormEvent) => {
    e.preventDefault();
    setMsg(null);
    setErr(null);
    try {
      const fd = new FormData();
      fd.append('type', recType);
      fd.append('title', recTitle);
      fd.append('recordDate', recDate);
      if (recNotes) fd.append('notes', recNotes);
      if (recFile) fd.append('file', recFile);

      await apiFetch('/api/v1/patients/me/records', { method: 'POST', body: fd });
      setRecTitle('');
      setRecNotes('');
      setRecFile(null);
      setMsg('Health record created (version 1 snapshot saved).');
      void qc.invalidateQueries({ queryKey: ['patient', 'records'] });
    } catch (error) {
      setErr(error instanceof Error ? error.message : 'Upload failed');
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <h1 className="text-2xl font-bold text-slate-900">Medical Records &amp; Clinical Data</h1>
        <div className="flex flex-wrap gap-2" role="tablist">
          {(['records', 'allergies', 'conditions', 'medications'] as const).map((t) => (
            <button
              key={t}
              type="button"
              role="tab"
              aria-selected={tab === t}
              onClick={() => {
                setTab(t);
                setMsg(null);
                setErr(null);
              }}
              className={`rounded-lg px-3.5 py-2 text-sm font-semibold capitalize ${
                tab === t
                  ? 'bg-teal-700 text-white'
                  : 'border border-slate-300 bg-white text-slate-700 hover:bg-slate-100'
              }`}
            >
              {t}
            </button>
          ))}
        </div>
      </div>

      {msg && <div className="rounded-lg bg-emerald-50 p-3 text-sm text-emerald-900">{msg}</div>}
      {err && <div className="rounded-lg bg-red-50 p-3 text-sm text-red-800">{err}</div>}

      {tab === 'records' && (
        <div className="grid gap-6 lg:grid-cols-3">
          <form
            onSubmit={handleUploadRecord}
            className="space-y-3 rounded-xl border border-slate-200 bg-white p-5"
          >
            <h2 className="text-base font-semibold text-slate-900">Add Health Record</h2>
            <div>
              <label htmlFor="rec-type" className="block text-xs font-medium text-slate-700">
                Type
              </label>
              <select
                id="rec-type"
                value={recType}
                onChange={(e) => setRecType(e.target.value as RecordType)}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
              >
                <option value="REPORT">Report</option>
                <option value="PRESCRIPTION">Prescription</option>
                <option value="VISIT_NOTE">Visit Note</option>
                <option value="VACCINATION">Vaccination</option>
              </select>
            </div>
            <div>
              <label htmlFor="rec-title" className="block text-xs font-medium text-slate-700">
                Title *
              </label>
              <input
                id="rec-title"
                required
                value={recTitle}
                onChange={(e) => setRecTitle(e.target.value)}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
              />
            </div>
            <div>
              <label htmlFor="rec-date" className="block text-xs font-medium text-slate-700">
                Record Date *
              </label>
              <input
                id="rec-date"
                type="date"
                required
                value={recDate}
                onChange={(e) => setRecDate(e.target.value)}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
              />
            </div>
            <div>
              <label htmlFor="rec-notes" className="block text-xs font-medium text-slate-700">
                Notes
              </label>
              <textarea
                id="rec-notes"
                rows={3}
                value={recNotes}
                onChange={(e) => setRecNotes(e.target.value)}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
              />
            </div>
            <div>
              <label htmlFor="rec-file" className="block text-xs font-medium text-slate-700">
                Attachment (PDF/JPEG/PNG, max 10MB)
              </label>
              <input
                id="rec-file"
                type="file"
                accept=".pdf,.jpg,.jpeg,.png"
                onChange={(e) => setRecFile(e.target.files?.[0] ?? null)}
                className="mt-1 w-full text-xs text-slate-700"
              />
            </div>
            <button
              type="submit"
              className="w-full rounded-lg bg-teal-700 px-4 py-2 text-sm font-semibold text-white hover:bg-teal-800"
            >
              Save Record
            </button>
          </form>

          <div className="rounded-xl border border-slate-200 bg-white p-5 lg:col-span-2">
            <h2 className="text-base font-semibold text-slate-900">Your Health Records</h2>
            <div className="mt-3">
              {recordsQ.isLoading && <LoadingSkeleton rows={4} />}
              {recordsQ.data && recordsQ.data.data.length === 0 && (
                <EmptyState title="No records yet" description="Use the form on the left to add your first record." />
              )}
              {recordsQ.data && recordsQ.data.data.length > 0 && (
                <ul className="divide-y divide-slate-100">
                  {recordsQ.data.data.map((r) => (
                    <li key={r.id} className="flex flex-wrap items-center justify-between gap-2 py-3">
                      <div>
                        <Link
                          to={`/dashboard/records/${r.id}`}
                          className="text-sm font-semibold text-teal-800 hover:underline"
                        >
                          {r.title}
                        </Link>
                        <p className="text-xs text-slate-600">
                          {r.recordDate} • v{r.currentVersion} • Author: {r.authorEmail}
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
                            className="rounded border border-slate-300 px-2.5 py-1 text-xs font-medium text-slate-700 hover:bg-slate-100"
                          >
                            Download File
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

      {tab === 'allergies' && (
        <div className="grid gap-6 lg:grid-cols-3">
          <form
            onSubmit={async (e) => {
              e.preventDefault();
              await apiFetch('/api/v1/patients/me/allergies', {
                method: 'POST',
                body: JSON.stringify(allergyForm),
              });
              setAllergyForm({ substance: '', reaction: '', severity: 'MODERATE' });
              void qc.invalidateQueries({ queryKey: ['patient', 'allergies'] });
            }}
            className="space-y-3 rounded-xl border border-slate-200 bg-white p-5"
          >
            <h2 className="text-base font-semibold text-slate-900">Add Allergy</h2>
            <div>
              <label htmlFor="al-sub" className="block text-xs font-medium">Substance *</label>
              <input
                id="al-sub"
                required
                value={allergyForm.substance}
                onChange={(e) => setAllergyForm({ ...allergyForm, substance: e.target.value })}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
              />
            </div>
            <div>
              <label htmlFor="al-rx" className="block text-xs font-medium">Reaction</label>
              <input
                id="al-rx"
                value={allergyForm.reaction}
                onChange={(e) => setAllergyForm({ ...allergyForm, reaction: e.target.value })}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
              />
            </div>
            <div>
              <label htmlFor="al-sev" className="block text-xs font-medium">Severity</label>
              <select
                id="al-sev"
                value={allergyForm.severity}
                onChange={(e) =>
                  setAllergyForm({ ...allergyForm, severity: e.target.value as AllergySeverity })
                }
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
              >
                <option value="MILD">MILD</option>
                <option value="MODERATE">MODERATE</option>
                <option value="SEVERE">SEVERE</option>
              </select>
            </div>
            <button type="submit" className="w-full rounded-lg bg-teal-700 py-2 text-sm font-semibold text-white">
              Add Allergy
            </button>
          </form>

          <div className="rounded-xl border border-slate-200 bg-white p-5 lg:col-span-2">
            <h2 className="text-base font-semibold text-slate-900">Recorded Allergies</h2>
            <div className="mt-3 space-y-2">
              {allergiesQ.isLoading && <LoadingSkeleton rows={3} />}
              {allergiesQ.data?.data.length === 0 && (
                <EmptyState title="No allergies" description="Add known drug or food allergies." />
              )}
              {allergiesQ.data?.data.map((a) => (
                <div key={a.id} className="flex items-center justify-between rounded-lg border border-slate-200 p-3">
                  <div>
                    <p className="text-sm font-semibold">{a.substance}</p>
                    <p className="text-xs text-slate-600">{a.reaction || 'No reaction noted'}</p>
                  </div>
                  <div className="flex items-center gap-2">
                    <StatusBadge
                      label={a.severity || 'N/A'}
                      tone={a.severity === 'SEVERE' ? 'red' : 'amber'}
                    />
                    <button
                      type="button"
                      onClick={async () => {
                        await apiFetch(`/api/v1/patients/me/allergies/${a.id}`, { method: 'DELETE' });
                        void qc.invalidateQueries({ queryKey: ['patient', 'allergies'] });
                      }}
                      className="text-xs font-semibold text-red-700 hover:underline"
                    >
                      Remove
                    </button>
                  </div>
                </div>
              ))}
            </div>
          </div>
        </div>
      )}

      {tab === 'conditions' && (
        <div className="grid gap-6 lg:grid-cols-3">
          <form
            onSubmit={async (e) => {
              e.preventDefault();
              await apiFetch('/api/v1/patients/me/conditions', {
                method: 'POST',
                body: JSON.stringify(condForm),
              });
              setCondForm({ name: '', icdCode: '', notes: '' });
              void qc.invalidateQueries({ queryKey: ['patient', 'conditions'] });
            }}
            className="space-y-3 rounded-xl border border-slate-200 bg-white p-5"
          >
            <h2 className="text-base font-semibold text-slate-900">Add Condition</h2>
            <div>
              <label htmlFor="cd-name" className="block text-xs font-medium">Condition Name *</label>
              <input
                id="cd-name"
                required
                value={condForm.name}
                onChange={(e) => setCondForm({ ...condForm, name: e.target.value })}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
              />
            </div>
            <div>
              <label htmlFor="cd-icd" className="block text-xs font-medium">ICD Code</label>
              <input
                id="cd-icd"
                value={condForm.icdCode}
                onChange={(e) => setCondForm({ ...condForm, icdCode: e.target.value })}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
              />
            </div>
            <div>
              <label htmlFor="cd-notes" className="block text-xs font-medium">Notes</label>
              <input
                id="cd-notes"
                value={condForm.notes}
                onChange={(e) => setCondForm({ ...condForm, notes: e.target.value })}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
              />
            </div>
            <button type="submit" className="w-full rounded-lg bg-teal-700 py-2 text-sm font-semibold text-white">
              Add Condition
            </button>
          </form>

          <div className="rounded-xl border border-slate-200 bg-white p-5 lg:col-span-2">
            <h2 className="text-base font-semibold text-slate-900">Chronic Conditions</h2>
            <div className="mt-3 space-y-2">
              {conditionsQ.isLoading && <LoadingSkeleton rows={3} />}
              {conditionsQ.data?.data.length === 0 && (
                <EmptyState title="No conditions" description="Record diagnosed chronic conditions here." />
              )}
              {conditionsQ.data?.data.map((c) => (
                <div key={c.id} className="flex items-center justify-between rounded-lg border border-slate-200 p-3">
                  <div>
                    <p className="text-sm font-semibold">
                      {c.name} {c.icdCode ? `(${c.icdCode})` : ''}
                    </p>
                    <p className="text-xs text-slate-600">{c.notes || 'No notes'}</p>
                  </div>
                  <button
                    type="button"
                    onClick={async () => {
                      await apiFetch(`/api/v1/patients/me/conditions/${c.id}`, { method: 'DELETE' });
                      void qc.invalidateQueries({ queryKey: ['patient', 'conditions'] });
                    }}
                    className="text-xs font-semibold text-red-700 hover:underline"
                  >
                    Remove
                  </button>
                </div>
              ))}
            </div>
          </div>
        </div>
      )}

      {tab === 'medications' && (
        <div className="grid gap-6 lg:grid-cols-3">
          <form
            onSubmit={async (e) => {
              e.preventDefault();
              await apiFetch('/api/v1/patients/me/medications', {
                method: 'POST',
                body: JSON.stringify(medForm),
              });
              setMedForm({ name: '', dosage: '', frequency: '', prescribingDoctor: '' });
              void qc.invalidateQueries({ queryKey: ['patient', 'medications'] });
            }}
            className="space-y-3 rounded-xl border border-slate-200 bg-white p-5"
          >
            <h2 className="text-base font-semibold text-slate-900">Add Medication</h2>
            <div>
              <label htmlFor="md-name" className="block text-xs font-medium">Medication Name *</label>
              <input
                id="md-name"
                required
                value={medForm.name}
                onChange={(e) => setMedForm({ ...medForm, name: e.target.value })}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
              />
            </div>
            <div>
              <label htmlFor="md-dose" className="block text-xs font-medium">Dosage</label>
              <input
                id="md-dose"
                placeholder="500mg"
                value={medForm.dosage}
                onChange={(e) => setMedForm({ ...medForm, dosage: e.target.value })}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
              />
            </div>
            <div>
              <label htmlFor="md-freq" className="block text-xs font-medium">Frequency</label>
              <input
                id="md-freq"
                placeholder="Twice daily"
                value={medForm.frequency}
                onChange={(e) => setMedForm({ ...medForm, frequency: e.target.value })}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
              />
            </div>
            <div>
              <label htmlFor="md-doc" className="block text-xs font-medium">Prescribing Doctor</label>
              <input
                id="md-doc"
                value={medForm.prescribingDoctor}
                onChange={(e) => setMedForm({ ...medForm, prescribingDoctor: e.target.value })}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
              />
            </div>
            <button type="submit" className="w-full rounded-lg bg-teal-700 py-2 text-sm font-semibold text-white">
              Add Medication
            </button>
          </form>

          <div className="rounded-xl border border-slate-200 bg-white p-5 lg:col-span-2">
            <h2 className="text-base font-semibold text-slate-900">Medications</h2>
            <div className="mt-3 space-y-2">
              {medicationsQ.isLoading && <LoadingSkeleton rows={3} />}
              {medicationsQ.data?.data.length === 0 && (
                <EmptyState title="No medications" description="Track ongoing and past medications here." />
              )}
              {medicationsQ.data?.data.map((m) => (
                <div key={m.id} className="flex items-center justify-between rounded-lg border border-slate-200 p-3">
                  <div>
                    <p className="text-sm font-semibold">
                      {m.name} {m.dosage ? `• ${m.dosage}` : ''}
                    </p>
                    <p className="text-xs text-slate-600">
                      {m.frequency || 'As directed'} • {m.endDate ? `Ended ${m.endDate}` : 'Ongoing'}
                    </p>
                  </div>
                  <button
                    type="button"
                    onClick={async () => {
                      await apiFetch(`/api/v1/patients/me/medications/${m.id}`, { method: 'DELETE' });
                      void qc.invalidateQueries({ queryKey: ['patient', 'medications'] });
                    }}
                    className="text-xs font-semibold text-red-700 hover:underline"
                  >
                    Remove
                  </button>
                </div>
              ))}
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

export function RecordDetailPage() {
  const { id = '' } = useParams();
  const recordQ = useRecordDetail(id);
  const versionsQ = useRecordVersions(id);

  if (recordQ.isLoading) return <LoadingSkeleton rows={4} />;
  if (recordQ.isError) {
    return <ErrorState message="Unable to load record" onRetry={() => void recordQ.refetch()} />;
  }
  const r = recordQ.data;
  if (!r) return null;

  return (
    <div className="mx-auto max-w-3xl space-y-6">
      <Link to="/dashboard/records" className="text-sm font-medium text-teal-800 hover:underline">
        ← Back to Medical Records
      </Link>
      <div className="rounded-xl border border-slate-200 bg-white p-6">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div>
            <StatusBadge label={r.type} tone="blue" />
            <h1 className="mt-2 text-2xl font-bold text-slate-900">{r.title}</h1>
            <p className="text-xs text-slate-600">
              Date: {r.recordDate} • Author: {r.authorEmail} • Current Version: v{r.currentVersion}
            </p>
          </div>
          {r.hasAttachment && (
            <button
              type="button"
              onClick={() =>
                void downloadAuthenticatedFile(
                  `/api/v1/patients/me/records/${r.id}/file`,
                  r.fileOriginalName || 'attachment',
                )
              }
              className="rounded-lg bg-teal-700 px-3.5 py-2 text-sm font-semibold text-white hover:bg-teal-800"
            >
              Download {r.fileOriginalName}
            </button>
          )}
        </div>
        <p className="mt-4 whitespace-pre-wrap text-sm text-slate-800">
          {r.notes || 'No clinical notes provided.'}
        </p>
      </div>

      <div className="rounded-xl border border-slate-200 bg-white p-6">
        <h2 className="text-base font-semibold text-slate-900">Immutable Version History</h2>
        <div className="mt-3 space-y-3">
          {versionsQ.isLoading && <LoadingSkeleton rows={2} />}
          {versionsQ.data?.map((v) => (
            <div key={v.id} className="rounded-lg border border-slate-200 bg-slate-50 p-3 text-xs">
              <div className="flex items-center justify-between font-semibold text-slate-800">
                <span>Version {v.versionNumber}</span>
                <span>{new Date(v.createdAt).toLocaleString()}</span>
              </div>
              <p className="mt-1 text-slate-600">Changed by: {v.changedByEmail}</p>
              <pre className="mt-2 overflow-x-auto rounded bg-white p-2 text-[11px] text-slate-700">
                {v.snapshotJson}
              </pre>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
}

export function PatientConsentsPage() {
  const historyQ = usePatientConsentHistory();
  const approveMut = useConsentActionMutation('approve');
  const rejectMut = useConsentActionMutation('reject');
  const revokeMut = useConsentActionMutation('revoke');

  return (
    <div className="rounded-xl border border-slate-200 bg-white p-6">
      <h1 className="text-xl font-bold text-slate-900">Consent History</h1>
      <div className="mt-4">
        {historyQ.isLoading && <LoadingSkeleton rows={4} />}
        {historyQ.isError && (
          <ErrorState message="Failed to load consents" onRetry={() => void historyQ.refetch()} />
        )}
        {historyQ.data && historyQ.data.length === 0 && (
          <EmptyState title="No consent history" description="You have not received any consent requests yet." />
        )}
        {historyQ.data && historyQ.data.length > 0 && (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-sm">
              <thead className="border-b border-slate-200 text-xs uppercase text-slate-500">
                <tr>
                  <th className="py-2 pr-3">Doctor</th>
                  <th className="py-2 pr-3">Scope</th>
                  <th className="py-2 pr-3">Status</th>
                  <th className="py-2 pr-3">Requested</th>
                  <th className="py-2 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {historyQ.data.map((c) => (
                  <tr key={c.id}>
                    <td className="py-2.5 pr-3 font-medium">{c.doctorName}</td>
                    <td className="py-2.5 pr-3 text-xs">{c.scope}</td>
                    <td className="py-2.5 pr-3">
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
                    <td className="py-2.5 pr-3 text-xs text-slate-600">
                      {new Date(c.requestedAt).toLocaleString()}
                    </td>
                    <td className="py-2.5 text-right space-x-2">
                      {c.status === 'PENDING' && (
                        <>
                          <button
                            type="button"
                            onClick={() => approveMut.mutate(c.id)}
                            className="rounded bg-teal-700 px-2.5 py-1 text-xs font-semibold text-white"
                          >
                            Approve
                          </button>
                          <button
                            type="button"
                            onClick={() => rejectMut.mutate(c.id)}
                            className="rounded border border-slate-300 px-2.5 py-1 text-xs font-semibold"
                          >
                            Reject
                          </button>
                        </>
                      )}
                      {c.status === 'ACTIVE' && (
                        <button
                          type="button"
                          onClick={() => revokeMut.mutate(c.id)}
                          className="rounded border border-red-300 bg-red-50 px-2.5 py-1 text-xs font-semibold text-red-800"
                        >
                          Revoke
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
    </div>
  );
}

export function PatientAuditPage() {
  const [cursor, setCursor] = useState<string | undefined>(undefined);
  const auditQ = usePatientAudit(cursor);

  return (
    <div className="rounded-xl border border-slate-200 bg-white p-6">
      <div className="flex items-center justify-between">
        <h1 className="text-xl font-bold text-slate-900">Your Audit Log</h1>
        {cursor && (
          <button
            type="button"
            onClick={() => setCursor(undefined)}
            className="text-xs font-semibold text-teal-800 hover:underline"
          >
            Back to latest
          </button>
        )}
      </div>
      <div className="mt-4">
        {auditQ.isLoading && <LoadingSkeleton rows={5} />}
        {auditQ.isError && (
          <ErrorState message="Failed to load audit log" onRetry={() => void auditQ.refetch()} />
        )}
        {auditQ.data && auditQ.data.data.length === 0 && (
          <EmptyState title="No audit events" description="Account and record activity appears here." />
        )}
        {auditQ.data && auditQ.data.data.length > 0 && (
          <>
            <div className="overflow-x-auto">
              <table className="w-full text-left text-xs">
                <thead className="border-b border-slate-200 uppercase text-slate-500">
                  <tr>
                    <th className="py-2 pr-3">Timestamp</th>
                    <th className="py-2 pr-3">Event</th>
                    <th className="py-2 pr-3">Outcome</th>
                    <th className="py-2 pr-3">Resource</th>
                    <th className="py-2">IP</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {auditQ.data.data.map((a) => (
                    <tr key={a.id}>
                      <td className="py-2 pr-3 text-slate-600">
                        {new Date(a.createdAt).toLocaleString()}
                      </td>
                      <td className="py-2 pr-3 font-mono font-semibold text-slate-900">
                        {a.eventType}
                      </td>
                      <td className="py-2 pr-3">
                        <StatusBadge
                          label={a.outcome}
                          tone={a.outcome === 'SUCCESS' ? 'green' : 'red'}
                        />
                      </td>
                      <td className="py-2 pr-3 text-slate-700">{a.targetResourceType || '-'}</td>
                      <td className="py-2 text-slate-600">{a.ipAddress || '-'}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            {auditQ.data.hasMore && auditQ.data.nextCursor && (
              <button
                type="button"
                onClick={() => setCursor(auditQ.data?.nextCursor ?? undefined)}
                className="mt-4 rounded-lg border border-slate-300 px-3.5 py-2 text-xs font-semibold text-slate-800 hover:bg-slate-100"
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
