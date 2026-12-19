import '@testing-library/jest-dom/vitest';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AdminDashboard } from '../features/admin/AdminDashboard';
import { DoctorDashboard } from '../features/doctor/DoctorDashboard';
import { PatientDashboard } from '../features/patient/PatientDashboard';
import { LandingPage } from '../features/public/LandingPage';
import { AuthProvider } from '../lib/auth';

function wrap(ui: React.ReactNode) {
  const qc = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  return (
    <QueryClientProvider client={qc}>
      <AuthProvider>
        <MemoryRouter>{ui}</MemoryRouter>
      </AuthProvider>
    </QueryClientProvider>
  );
}

function jsonResp(data: unknown, status = 200): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

describe('WHRM Dashboards & Landing', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('renders LandingPage with sign-in and emergency lookup', () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(jsonResp({}, 401));
    render(wrap(<LandingPage />));
    expect(screen.getByText(/One Lifetime Health Record/i)).toBeInTheDocument();
    expect(screen.getByLabelText(/Emergency QR Token/i)).toBeInTheDocument();
  });

  it('renders PatientDashboard with health summary, active consents revoke button, and QR card', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = String(input);
      if (url.includes('/api/v1/auth/refresh')) return Promise.resolve(jsonResp({}, 401));
      if (url.includes('/api/v1/patients/me/profile')) {
        return Promise.resolve(
          jsonResp({
            id: 'p1',
            userId: 'u1',
            whrmId: 'WHRM-2026-000001',
            fullName: 'Priya Sharma',
            dateOfBirth: '1992-05-14',
            bloodGroup: 'B+',
            createdAt: '2026-01-01T00:00:00Z',
            updatedAt: '2026-01-01T00:00:00Z',
          }),
        );
      }
      if (url.includes('/api/v1/patients/me/conditions')) {
        return Promise.resolve(jsonResp({ data: [{ id: 'c1', name: 'Diabetes' }], page: 1, pageSize: 50, totalElements: 1, totalPages: 1 }));
      }
      if (url.includes('/api/v1/patients/me/medications')) {
        return Promise.resolve(jsonResp({ data: [{ id: 'm1', name: 'Metformin', endDate: null }], page: 1, pageSize: 50, totalElements: 1, totalPages: 1 }));
      }
      if (url.includes('/api/v1/consent/patient/active')) {
        return Promise.resolve(
          jsonResp([
            {
              id: 'con1',
              patientId: 'p1',
              patientWhrmId: 'WHRM-2026-000001',
              patientName: 'Priya Sharma',
              doctorUserId: 'd1',
              doctorName: 'Dr. Vikram Mehta',
              doctorEmail: 'doc@demo.whrm',
              status: 'ACTIVE',
              scope: 'FULL',
              scopeRecordTypes: [],
              requestedAt: '2026-01-01T00:00:00Z',
              expiresAt: '2026-12-31T00:00:00Z',
            },
          ]),
        );
      }
      if (url.includes('/api/v1/consent/patient/pending')) return Promise.resolve(jsonResp([]));
      if (url.includes('/api/v1/patients/me/records')) {
        return Promise.resolve(jsonResp({ data: [], page: 1, pageSize: 5, totalElements: 0, totalPages: 0 }));
      }
      if (url.includes('/api/v1/patients/me/emergency-events')) return Promise.resolve(jsonResp([]));
      if (url.includes('/api/v1/patients/me/qr-card')) {
        return Promise.resolve(new Response(new Blob(['png'], { type: 'image/png' }), { status: 200 }));
      }
      return Promise.resolve(jsonResp({}));
    });

    render(wrap(<PatientDashboard />));

    await waitFor(() => {
      expect(screen.getByText(/Welcome, Priya Sharma/i)).toBeInTheDocument();
    });
    expect(screen.getByText('B+')).toBeInTheDocument();
    expect(screen.getByText('Dr. Vikram Mehta')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Revoke' })).toBeInTheDocument();
    expect(screen.getByText(/Emergency QR Health Card/i)).toBeInTheDocument();
  });

  it('renders DoctorDashboard, performs WHRM lookup, and displays request consent form', async () => {
    const user = userEvent.setup();
    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = String(input);
      if (url.includes('/api/v1/auth/refresh')) return Promise.resolve(jsonResp({}, 401));
      if (url.includes('/api/v1/doctors/me/profile')) {
        return Promise.resolve(
          jsonResp({
            id: 'dp1',
            userId: 'du1',
            email: 'doctor@demo.whrm',
            fullName: 'Dr. Vikram Mehta',
            registrationNumber: 'MCI-2019-44105',
            verified: true,
            rejected: false,
            createdAt: '2026-01-01T00:00:00Z',
          }),
        );
      }
      if (url.includes('/api/v1/consent/doctor/my-requests')) return Promise.resolve(jsonResp([]));
      if (url.includes('/api/v1/patients/lookup/WHRM-2026-000001')) {
        return Promise.resolve(jsonResp({ whrmId: 'WHRM-2026-000001', fullName: 'Priya Sharma' }));
      }
      return Promise.resolve(jsonResp({}));
    });

    render(wrap(<DoctorDashboard />));

    await waitFor(() => {
      expect(screen.getByText(/Dr\. Vikram Mehta/i)).toBeInTheDocument();
    });
    expect(screen.getByRole('button', { name: /Send Consent Request/i })).toBeInTheDocument();

    await user.type(screen.getByLabelText('Patient WHRM ID'), 'WHRM-2026-000001');
    await user.click(screen.getByRole('button', { name: /Look Up Patient/i }));

    await waitFor(() => {
      expect(screen.getByText('Priya Sharma')).toBeInTheDocument();
    });
  });

  it('renders AdminDashboard with unverified doctor approve/reject buttons and UP health badge', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = String(input);
      if (url.includes('/api/v1/auth/refresh')) return Promise.resolve(jsonResp({}, 401));
      if (url.includes('/api/v1/admin/summary')) {
        return Promise.resolve(
          jsonResp({ totalUsers: 4, totalPatients: 1, totalDoctorsVerified: 1, emergencyEventsToday: 0 }),
        );
      }
      if (url.includes('/actuator/health')) {
        return Promise.resolve(jsonResp({ status: 'UP', components: { db: { status: 'UP' } } }));
      }
      if (url.includes('/api/v1/admin/doctors/unverified')) {
        return Promise.resolve(
          jsonResp({
            data: [
              {
                id: 'doc1',
                userId: 'u2',
                email: 'doc.unverified@demo.whrm',
                fullName: 'Dr. Ananya Verma',
                registrationNumber: 'MCI-2024-88412',
                verified: false,
                rejected: false,
                createdAt: '2026-01-01T00:00:00Z',
              },
            ],
            page: 1,
            pageSize: 20,
            totalElements: 1,
            totalPages: 1,
          }),
        );
      }
      if (url.includes('/api/v1/admin/emergency-events')) {
        return Promise.resolve(jsonResp({ data: [], nextCursor: null, hasMore: false }));
      }
      if (url.includes('/api/v1/admin/audit')) {
        return Promise.resolve(jsonResp({ data: [], nextCursor: null, hasMore: false }));
      }
      return Promise.resolve(jsonResp({}));
    });

    render(wrap(<AdminDashboard />));

    await waitFor(() => {
      expect(screen.getByText('Dr. Ananya Verma')).toBeInTheDocument();
    });
    expect(screen.getByRole('button', { name: 'Approve' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Reject' })).toBeInTheDocument();
    expect(screen.getAllByText('UP').length).toBeGreaterThanOrEqual(1);
  });
});
