import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError, apiFetch, apiFetchBlob } from '../../lib/api';
import type {
  AllergyDto,
  AuditLogDto,
  ConditionDto,
  ConsentDto,
  CursorResponse,
  EmergencyEventDto,
  HealthRecordDto,
  MedicationDto,
  PageResponse,
  PatientProfileDto,
  RecordVersionDto,
} from '../../lib/types';

export function usePatientProfile() {
  return useQuery({
    queryKey: ['patient', 'profile'],
    queryFn: () => apiFetch<PatientProfileDto>('/api/v1/patients/me/profile'),
    retry: (count, err) => !(err instanceof ApiError && err.status === 404) && count < 1,
  });
}

export function usePatientRecords(page = 1, size = 20) {
  return useQuery({
    queryKey: ['patient', 'records', page, size],
    queryFn: () =>
      apiFetch<PageResponse<HealthRecordDto>>(
        `/api/v1/patients/me/records?page=${page}&size=${size}`,
      ),
  });
}

export function useRecordDetail(id: string) {
  return useQuery({
    queryKey: ['patient', 'record', id],
    queryFn: () => apiFetch<HealthRecordDto>(`/api/v1/patients/me/records/${id}`),
    enabled: Boolean(id),
  });
}

export function useRecordVersions(id: string) {
  return useQuery({
    queryKey: ['patient', 'record-versions', id],
    queryFn: () =>
      apiFetch<RecordVersionDto[]>(`/api/v1/patients/me/records/${id}/versions`),
    enabled: Boolean(id),
  });
}

export function useAllergies(page = 1) {
  return useQuery({
    queryKey: ['patient', 'allergies', page],
    queryFn: () =>
      apiFetch<PageResponse<AllergyDto>>(`/api/v1/patients/me/allergies?page=${page}&size=50`),
  });
}

export function useConditions(page = 1) {
  return useQuery({
    queryKey: ['patient', 'conditions', page],
    queryFn: () =>
      apiFetch<PageResponse<ConditionDto>>(`/api/v1/patients/me/conditions?page=${page}&size=50`),
  });
}

export function useMedications(page = 1) {
  return useQuery({
    queryKey: ['patient', 'medications', page],
    queryFn: () =>
      apiFetch<PageResponse<MedicationDto>>(`/api/v1/patients/me/medications?page=${page}&size=50`),
  });
}

export function usePatientActiveConsents() {
  return useQuery({
    queryKey: ['patient', 'consents', 'active'],
    queryFn: () => apiFetch<ConsentDto[]>('/api/v1/consent/patient/active'),
  });
}

export function usePatientPendingConsents() {
  return useQuery({
    queryKey: ['patient', 'consents', 'pending'],
    queryFn: () => apiFetch<ConsentDto[]>('/api/v1/consent/patient/pending'),
  });
}

export function usePatientConsentHistory() {
  return useQuery({
    queryKey: ['patient', 'consents', 'history'],
    queryFn: () => apiFetch<ConsentDto[]>('/api/v1/consent/patient/history'),
  });
}

export function usePatientEmergencyEvents() {
  return useQuery({
    queryKey: ['patient', 'emergency-events'],
    queryFn: () => apiFetch<EmergencyEventDto[]>('/api/v1/patients/me/emergency-events'),
  });
}

export function usePatientAudit(cursor?: string) {
  return useQuery({
    queryKey: ['patient', 'audit', cursor ?? 'first'],
    queryFn: () =>
      apiFetch<CursorResponse<AuditLogDto>>(
        `/api/v1/patients/me/audit?limit=30${cursor ? `&cursor=${encodeURIComponent(cursor)}` : ''}`,
      ),
  });
}

export function useQrCardImage(tokenHint?: string | null) {
  return useQuery({
    queryKey: ['patient', 'qr-card', tokenHint ?? 'session'],
    queryFn: async () => {
      const qs = tokenHint ? `?token=${encodeURIComponent(tokenHint)}` : '';
      const blob = await apiFetchBlob(`/api/v1/patients/me/qr-card${qs}`);
      return URL.createObjectURL(blob);
    },
    retry: false,
  });
}

export function useConsentActionMutation(action: 'approve' | 'reject' | 'revoke') {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (consentId: string) =>
      apiFetch<ConsentDto>(`/api/v1/consent/${consentId}/${action}`, {
        method: 'POST',
      }),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['patient', 'consents'] });
    },
  });
}
