import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiFetch } from '../../lib/api';
import type {
  AdminSummaryDto,
  AdminUserDto,
  AuditLogDto,
  CursorResponse,
  DoctorProfileDto,
  EmergencyEventDto,
  PageResponse,
} from '../../lib/types';

export interface ActuatorHealth {
  status: string;
  components?: Record<string, { status: string }>;
}

export function useAdminSummary() {
  return useQuery({
    queryKey: ['admin', 'summary'],
    queryFn: () => apiFetch<AdminSummaryDto>('/api/v1/admin/summary'),
  });
}

export function useSystemHealth() {
  return useQuery({
    queryKey: ['admin', 'health'],
    queryFn: () => apiFetch<ActuatorHealth>('/actuator/health'),
    refetchInterval: 30000,
    retry: false,
  });
}

export function useUnverifiedDoctors(page = 1) {
  return useQuery({
    queryKey: ['admin', 'doctors', 'unverified', page],
    queryFn: () =>
      apiFetch<PageResponse<DoctorProfileDto>>(
        `/api/v1/admin/doctors/unverified?page=${page}&size=20`,
      ),
  });
}

export function useAdminUsers(page = 1) {
  return useQuery({
    queryKey: ['admin', 'users', page],
    queryFn: () =>
      apiFetch<PageResponse<AdminUserDto>>(`/api/v1/admin/users?page=${page}&size=20`),
  });
}

export function useAdminEmergencyEvents(cursor?: string, reviewed?: boolean) {
  const params = new URLSearchParams({ limit: '25' });
  if (cursor) params.set('cursor', cursor);
  if (reviewed !== undefined) params.set('reviewed', String(reviewed));
  return useQuery({
    queryKey: ['admin', 'emergency-events', cursor ?? 'first', reviewed ?? 'all'],
    queryFn: () =>
      apiFetch<CursorResponse<EmergencyEventDto>>(
        `/api/v1/admin/emergency-events?${params.toString()}`,
      ),
  });
}

export function useAdminAudit(filters: {
  userId?: string;
  eventType?: string;
  from?: string;
  to?: string;
  cursor?: string;
}) {
  const params = new URLSearchParams({ limit: '25' });
  if (filters.userId?.trim()) params.set('userId', filters.userId.trim());
  if (filters.eventType?.trim()) params.set('eventType', filters.eventType.trim());
  if (filters.from) params.set('from', new Date(filters.from).toISOString());
  if (filters.to) params.set('to', new Date(filters.to).toISOString());
  if (filters.cursor) params.set('cursor', filters.cursor);

  return useQuery({
    queryKey: ['admin', 'audit', filters],
    queryFn: () =>
      apiFetch<CursorResponse<AuditLogDto>>(`/api/v1/admin/audit?${params.toString()}`),
  });
}

export function useDoctorReviewMutation(action: 'approve' | 'reject') {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (doctorId: string) =>
      apiFetch<DoctorProfileDto>(`/api/v1/admin/doctors/${doctorId}/${action}`, {
        method: 'POST',
      }),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['admin', 'doctors'] });
      void qc.invalidateQueries({ queryKey: ['admin', 'summary'] });
    },
  });
}

export function useMarkEmergencyReviewedMutation() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (eventId: string) =>
      apiFetch<EmergencyEventDto>(`/api/v1/admin/emergency-events/${eventId}/review`, {
        method: 'POST',
      }),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['admin', 'emergency-events'] });
    },
  });
}

export function useSoftDeleteUserMutation() {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: (userId: string) =>
      apiFetch<void>(`/api/v1/admin/users/${userId}`, { method: 'DELETE' }),
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['admin', 'users'] });
      void qc.invalidateQueries({ queryKey: ['admin', 'summary'] });
    },
  });
}
