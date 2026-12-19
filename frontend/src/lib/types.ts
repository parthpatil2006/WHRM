export type Role = 'PATIENT' | 'DOCTOR' | 'ADMIN';

export interface UserDto {
  id: string;
  email: string;
  role: Role;
  emailVerified: boolean;
}

export interface ProblemDetail {
  type?: string;
  title?: string;
  status: number;
  detail?: string;
  instance?: string;
}

export interface PageResponse<T> {
  data: T[];
  page: number;
  pageSize: number;
  totalElements: number;
  totalPages: number;
}

export interface CursorResponse<T> {
  data: T[];
  nextCursor: string | null;
  hasMore: boolean;
}

export interface PatientProfileDto {
  id: string;
  userId: string;
  whrmId: string;
  fullName: string;
  dateOfBirth: string;
  gender?: string | null;
  bloodGroup?: string | null;
  address?: string | null;
  emergencyContactName?: string | null;
  emergencyContactPhone?: string | null;
  emergencyContactEmail?: string | null;
  insurerName?: string | null;
  insurerPolicyNumber?: string | null;
  insurerEmail?: string | null;
  emergencyToken?: string | null;
  createdAt: string;
  updatedAt: string;
}

export type RecordType = 'REPORT' | 'PRESCRIPTION' | 'VISIT_NOTE' | 'VACCINATION';
export type AllergySeverity = 'MILD' | 'MODERATE' | 'SEVERE';

export interface AllergyDto {
  id: string;
  patientId: string;
  substance: string;
  reaction?: string | null;
  severity?: AllergySeverity | null;
  createdAt: string;
}

export interface ConditionDto {
  id: string;
  patientId: string;
  name: string;
  icdCode?: string | null;
  diagnosedAt?: string | null;
  notes?: string | null;
  createdAt: string;
}

export interface MedicationDto {
  id: string;
  patientId: string;
  name: string;
  dosage?: string | null;
  frequency?: string | null;
  startDate?: string | null;
  endDate?: string | null;
  prescribingDoctor?: string | null;
  createdAt: string;
}

export interface HealthRecordDto {
  id: string;
  patientId: string;
  type: RecordType;
  title: string;
  recordDate: string;
  notes?: string | null;
  authorUserId: string;
  authorEmail: string;
  fileOriginalName?: string | null;
  fileMimeType?: string | null;
  hasAttachment: boolean;
  currentVersion: number;
  createdAt: string;
}

export interface RecordVersionDto {
  id: string;
  recordId: string;
  versionNumber: number;
  snapshotJson: string;
  changedByUserId: string;
  changedByEmail: string;
  createdAt: string;
}

export type ConsentStatus = 'PENDING' | 'ACTIVE' | 'REJECTED' | 'REVOKED' | 'EXPIRED';
export type ConsentScope = 'FULL' | 'SELECTIVE';

export interface ConsentDto {
  id: string;
  patientId: string;
  patientWhrmId: string;
  patientName: string;
  doctorUserId: string;
  doctorName: string;
  doctorEmail: string;
  doctorRegistrationNumber?: string | null;
  status: ConsentStatus;
  scope: ConsentScope;
  scopeRecordTypes: string[];
  requestedAt: string;
  expiresAt?: string | null;
  respondedAt?: string | null;
  revokedAt?: string | null;
}

export interface DoctorProfileDto {
  id: string;
  userId: string;
  email: string;
  fullName: string;
  registrationNumber: string;
  specialisation?: string | null;
  verified: boolean;
  rejected: boolean;
  verifiedAt?: string | null;
  createdAt: string;
}

export interface EmergencyViewDto {
  fullName: string;
  age: number;
  bloodGroup?: string | null;
  allergies: string[];
  chronicConditions: string[];
  criticalMedications: string[];
  emergencyContactName?: string | null;
  emergencyContactPhone?: string | null;
}

export interface EmergencyEventDto {
  id: string;
  patientId: string;
  patientName: string;
  patientWhrmId: string;
  accessType: 'QR_SCAN' | 'BREAK_GLASS';
  actorUserId?: string | null;
  actorEmail?: string | null;
  breakGlassReason?: string | null;
  ipAddress?: string | null;
  reviewed: boolean;
  reviewedAt?: string | null;
  createdAt: string;
}

export interface AuditLogDto {
  id: string;
  eventType: string;
  actorUserId?: string | null;
  targetResourceType?: string | null;
  targetResourceId?: string | null;
  outcome: 'SUCCESS' | 'FAILURE';
  ipAddress?: string | null;
  correlationId?: string | null;
  detail?: string | null;
  createdAt: string;
}

export interface AdminUserDto {
  id: string;
  email: string;
  role: Role;
  emailVerified: boolean;
  lockedUntil?: string | null;
  createdAt: string;
}

export interface AdminSummaryDto {
  totalUsers: number;
  totalPatients: number;
  totalDoctorsVerified: number;
  emergencyEventsToday: number;
}
