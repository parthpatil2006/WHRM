import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { BrowserRouter, Route, Routes } from 'react-router-dom';
import { Layout } from './components/Layout';
import { ProtectedRoute } from './components/UiStates';
import { AdminDashboard } from './features/admin/AdminDashboard';
import {
  AdminAuditPage,
  AdminDoctorQueuePage,
  AdminEmergencyPage,
  AdminUsersPage,
} from './features/admin/AdminSubPages';
import {
  EmailVerificationPage,
  ForgotPasswordPage,
  LoginPage,
  RegisterPage,
  ResetPasswordPage,
} from './features/auth/AuthPages';
import { DoctorDashboard } from './features/doctor/DoctorDashboard';
import {
  DoctorPatientDetailPage,
  DoctorPatientsPage,
} from './features/doctor/DoctorPatientDetailPage';
import { PatientDashboard } from './features/patient/PatientDashboard';
import {
  PatientAuditPage,
  PatientConsentsPage,
  PatientProfilePage,
  PatientRecordsPage,
  RecordDetailPage,
} from './features/patient/PatientSubPages';
import { EmergencyViewPage } from './features/public/EmergencyViewPage';
import { LandingPage, NotFoundPage } from './features/public/LandingPage';
import { AuthProvider } from './lib/auth';

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 15_000,
      refetchOnWindowFocus: false,
    },
  },
});

export function AppRoutes() {
  return (
    <Layout>
      <Routes>
        <Route path="/" element={<LandingPage />} />
        <Route path="/register" element={<RegisterPage />} />
        <Route path="/login" element={<LoginPage />} />
        <Route path="/verify-email" element={<EmailVerificationPage />} />
        <Route path="/forgot-password" element={<ForgotPasswordPage />} />
        <Route path="/reset-password" element={<ResetPasswordPage />} />
        <Route path="/emergency/:token" element={<EmergencyViewPage />} />

        <Route
          path="/dashboard"
          element={
            <ProtectedRoute allowedRole="PATIENT">
              <PatientDashboard />
            </ProtectedRoute>
          }
        />
        <Route
          path="/dashboard/profile"
          element={
            <ProtectedRoute allowedRole="PATIENT">
              <PatientProfilePage />
            </ProtectedRoute>
          }
        />
        <Route
          path="/dashboard/records"
          element={
            <ProtectedRoute allowedRole="PATIENT">
              <PatientRecordsPage />
            </ProtectedRoute>
          }
        />
        <Route
          path="/dashboard/records/:id"
          element={
            <ProtectedRoute allowedRole="PATIENT">
              <RecordDetailPage />
            </ProtectedRoute>
          }
        />
        <Route
          path="/dashboard/consents"
          element={
            <ProtectedRoute allowedRole="PATIENT">
              <PatientConsentsPage />
            </ProtectedRoute>
          }
        />
        <Route
          path="/dashboard/audit"
          element={
            <ProtectedRoute allowedRole="PATIENT">
              <PatientAuditPage />
            </ProtectedRoute>
          }
        />

        <Route
          path="/doctor"
          element={
            <ProtectedRoute allowedRole="DOCTOR">
              <DoctorDashboard />
            </ProtectedRoute>
          }
        />
        <Route
          path="/doctor/patients"
          element={
            <ProtectedRoute allowedRole="DOCTOR">
              <DoctorPatientsPage />
            </ProtectedRoute>
          }
        />
        <Route
          path="/doctor/patients/:patientId"
          element={
            <ProtectedRoute allowedRole="DOCTOR">
              <DoctorPatientDetailPage />
            </ProtectedRoute>
          }
        />

        <Route
          path="/admin"
          element={
            <ProtectedRoute allowedRole="ADMIN">
              <AdminDashboard />
            </ProtectedRoute>
          }
        />
        <Route
          path="/admin/doctors"
          element={
            <ProtectedRoute allowedRole="ADMIN">
              <AdminDoctorQueuePage />
            </ProtectedRoute>
          }
        />
        <Route
          path="/admin/users"
          element={
            <ProtectedRoute allowedRole="ADMIN">
              <AdminUsersPage />
            </ProtectedRoute>
          }
        />
        <Route
          path="/admin/emergency"
          element={
            <ProtectedRoute allowedRole="ADMIN">
              <AdminEmergencyPage />
            </ProtectedRoute>
          }
        />
        <Route
          path="/admin/audit"
          element={
            <ProtectedRoute allowedRole="ADMIN">
              <AdminAuditPage />
            </ProtectedRoute>
          }
        />

        <Route path="*" element={<NotFoundPage />} />
      </Routes>
    </Layout>
  );
}

export default function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <AuthProvider>
        <BrowserRouter>
          <AppRoutes />
        </BrowserRouter>
      </AuthProvider>
    </QueryClientProvider>
  );
}
