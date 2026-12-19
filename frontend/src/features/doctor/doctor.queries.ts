import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiFetch } from '../../lib/api';
import type {
  ConsentDto,
  ConsentScope,
  DoctorProfileDto,
  HealthRecordDto,
  PageResponse,
  RecordType,
} from '../../lib/types';

export interface RecentlyViewedPatient {
  patientId: string;
  whrmId: string;
  name: string;
  viewedAt: string;
}

export function useMyDoctorProfile() {
  return useQuery({
    queryKey: ['doctor', 'me'],
    queryFn: () => apiFetch<DoctorProfileDto>('/api/v1/doctors/me/profile'),
  });
}

export function useDoctorRequests() {
  return useQuery({
    queryKey: ['doctor', 'requests'],
    queryFn: () => apiFetch<ConsentDto[]>('/api/v1/consent/doctor/my-requests'),
  });
}

export function useDoctorPatientRecords(patientId: string, page = 1) {
  return useQuery({
    queryKey: ['doctor', 'patient-records', patientId, page],
    queryFn: () =>
      apiFetch<PageResponse<HealthRecordDto>>(
        `/api/v1/patients/${patientId}/records?page=${page}&size=20`,
      ),
    enabled: Boolean(patientId),
    retry: false,
  });
}

export function useRecentlyViewedPatients() {
  return useQuery<RecentlyViewedPatient[]>({
    queryKey: ['doctor', 'recently-viewed'],
    queryFn: () => [],
    initialData: [],
    staleTime: Infinity,
  });
}

export function useRequestConsentMutation() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (payload: {
      whrmId: string;
      scope: ConsentScope;
      recordTypes?: RecordType[];
      durationHours?: number;
      expiresAt?: string;
    }) =>
      apiFetch<ConsentDto>('/api/v1/consent/request', {
        method: 'POST',
        body: JSON.stringify(payload),
      }),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['doctor', 'requests'] });
    },
  });
}

export function useBreakGlassMutation() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (payload: { whrmId: string; reason: string }) =>
      apiFetch<{ patientId: string; patientName: string; whrmId: string; accessExpiresAt: string }>(
        '/api/v1/emergency/break-glass',
        { method: 'POST', body: JSON.stringify(payload) },
      ),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['doctor', 'requests'] });
    },
  });
}
