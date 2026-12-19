import { zodResolver } from '@hookform/resolvers/zod';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { z } from 'zod';
import { ApiError, apiFetch } from '../../lib/api';
import { homePathForRole, useAuth } from '../../lib/auth';
import type { UserDto } from '../../lib/types';

const loginSchema = z.object({
  email: z.string().email('Enter a valid email address'),
  password: z.string().min(1, 'Password is required'),
});

type LoginForm = z.infer<typeof loginSchema>;

const DEMO_ACCOUNTS = [
  { label: 'Patient Demo', email: 'patient@demo.whrm', password: 'Demo@Patient123' },
  { label: 'Doctor (Verified)', email: 'doctor.verified@demo.whrm', password: 'Demo@Doctor123' },
  { label: 'Doctor (Unverified)', email: 'doctor.unverified@demo.whrm', password: 'Demo@Doctor123' },
  { label: 'Admin Demo', email: 'admin@demo.whrm', password: 'Demo@Admin123' },
];

export function LoginPage() {
  const { setSession } = useAuth();
  const navigate = useNavigate();
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const {
    register,
    handleSubmit,
    setValue,
    formState: { errors, isSubmitting },
  } = useForm<LoginForm>({
    resolver: zodResolver(loginSchema),
  });

  const onSubmit = async (values: LoginForm) => {
    setErrorMsg(null);
    try {
      const res = await apiFetch<{ accessToken: string; user: UserDto }>(
        '/api/v1/auth/login',
        {
          method: 'POST',
          body: JSON.stringify(values),
        },
        false,
      );
      setSession(res.accessToken, res.user);
      navigate(homePathForRole(res.user.role));
    } catch (err) {
      setErrorMsg(err instanceof ApiError ? err.message : 'Unable to sign in');
    }
  };

  return (
    <div className="mx-auto max-w-md space-y-6 py-4">
      <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <h1 className="text-xl font-bold text-slate-900">Sign in to WHRM</h1>
        <p className="mt-1 text-sm text-slate-600">
          Access your patient record, doctor console, or admin dashboard.
        </p>

        {errorMsg && (
          <div className="mt-4 rounded-lg border border-red-200 bg-red-50 p-3 text-sm text-red-800" role="alert">
            {errorMsg}
          </div>
        )}

        <form onSubmit={handleSubmit(onSubmit)} className="mt-5 space-y-4">
          <div>
            <label htmlFor="login-email" className="block text-sm font-medium text-slate-800">
              Email address
            </label>
            <input
              id="login-email"
              type="email"
              autoComplete="email"
              {...register('email')}
              className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-teal-600 focus:outline-none focus:ring-2 focus:ring-teal-600"
            />
            {errors.email && (
              <p className="mt-1 text-xs text-red-700">{errors.email.message}</p>
            )}
          </div>

          <div>
            <label htmlFor="login-password" className="block text-sm font-medium text-slate-800">
              Password
            </label>
            <input
              id="login-password"
              type="password"
              autoComplete="current-password"
              {...register('password')}
              className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-teal-600 focus:outline-none focus:ring-2 focus:ring-teal-600"
            />
            {errors.password && (
              <p className="mt-1 text-xs text-red-700">{errors.password.message}</p>
            )}
          </div>

          <button
            type="submit"
            disabled={isSubmitting}
            className="w-full rounded-lg bg-teal-700 px-4 py-2.5 text-sm font-semibold text-white hover:bg-teal-800 disabled:opacity-60 focus:outline-none focus:ring-2 focus:ring-teal-600"
          >
            {isSubmitting ? 'Signing in...' : 'Sign In'}
          </button>
        </form>

        <div className="mt-4 flex items-center justify-between text-xs text-slate-600">
          <Link to="/forgot-password" className="font-medium text-teal-800 hover:underline">
            Forgot password?
          </Link>
          <Link to="/register" className="font-medium text-teal-800 hover:underline">
            Create an account
          </Link>
        </div>
      </div>

      <div className="rounded-xl border border-slate-200 bg-white p-4">
        <p className="text-xs font-semibold uppercase tracking-wide text-slate-600">
          Quick-Fill Demo Accounts (seed profile)
        </p>
        <div className="mt-2.5 grid grid-cols-2 gap-2">
          {DEMO_ACCOUNTS.map((acc) => (
            <button
              key={acc.email}
              type="button"
              onClick={() => {
                setValue('email', acc.email);
                setValue('password', acc.password);
              }}
              className="rounded-lg border border-slate-300 bg-slate-50 px-2.5 py-2 text-left text-xs font-medium text-slate-800 hover:bg-slate-100 focus:outline-none focus:ring-2 focus:ring-teal-600"
            >
              {acc.label}
            </button>
          ))}
        </div>
      </div>
    </div>
  );
}

const registerSchema = z
  .object({
    email: z.string().email('Enter a valid email address'),
    password: z
      .string()
      .min(12, 'Password must be at least 12 characters')
      .regex(/[A-Z]/, 'Must include at least one uppercase letter')
      .regex(/[a-z]/, 'Must include at least one lowercase letter')
      .regex(/[0-9]/, 'Must include at least one digit')
      .regex(/[^A-Za-z0-9]/, 'Must include at least one special character'),
    role: z.enum(['PATIENT', 'DOCTOR']),
    fullName: z.string().optional(),
    registrationNumber: z.string().optional(),
    specialisation: z.string().optional(),
  })
  .refine(
    (val) =>
      val.role !== 'DOCTOR' ||
      (Boolean(val.fullName?.trim()) && Boolean(val.registrationNumber?.trim())),
    {
      message: 'Full name and medical registration number are required for doctors',
      path: ['registrationNumber'],
    },
  );

type RegisterForm = z.infer<typeof registerSchema>;

export function RegisterPage() {
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [createdEmail, setCreatedEmail] = useState<string | null>(null);

  const {
    register,
    watch,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<RegisterForm>({
    resolver: zodResolver(registerSchema),
    defaultValues: { role: 'PATIENT' },
  });

  const selectedRole = watch('role');

  const onSubmit = async (values: RegisterForm) => {
    setErrorMsg(null);
    try {
      await apiFetch<UserDto>(
        '/api/v1/auth/register',
        {
          method: 'POST',
          body: JSON.stringify(values),
        },
        false,
      );
      setCreatedEmail(values.email);
    } catch (err) {
      setErrorMsg(err instanceof ApiError ? err.message : 'Registration failed');
    }
  };

  if (createdEmail) {
    return (
      <div className="mx-auto max-w-md rounded-xl border border-emerald-200 bg-white p-6 shadow-sm">
        <h1 className="text-xl font-bold text-slate-900">Check your inbox</h1>
        <p className="mt-2 text-sm text-slate-700">
          Account created for <strong>{createdEmail}</strong>. Open Mailpit (
          <a
            href="http://localhost:8025"
            target="_blank"
            rel="noreferrer"
            className="font-medium text-teal-800 underline"
          >
            localhost:8025
          </a>
          ) to retrieve your verification link, or paste your verification token on the{' '}
          <Link to="/verify-email" className="font-medium text-teal-800 underline">
            Verify Email page
          </Link>
          .
        </p>
      </div>
    );
  }

  return (
    <div className="mx-auto max-w-md rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
      <h1 className="text-xl font-bold text-slate-900">Create a WHRM Account</h1>
      <p className="mt-1 text-sm text-slate-600">
        Register as a patient or licensed medical doctor.
      </p>

      {errorMsg && (
        <div className="mt-4 rounded-lg border border-red-200 bg-red-50 p-3 text-sm text-red-800" role="alert">
          {errorMsg}
        </div>
      )}

      <form onSubmit={handleSubmit(onSubmit)} className="mt-5 space-y-4">
        <div>
          <label htmlFor="reg-role" className="block text-sm font-medium text-slate-800">
            Account Role
          </label>
          <select
            id="reg-role"
            {...register('role')}
            className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-teal-600 focus:outline-none focus:ring-2 focus:ring-teal-600"
          >
            <option value="PATIENT">Patient</option>
            <option value="DOCTOR">Doctor (requires admin verification)</option>
          </select>
        </div>

        <div>
          <label htmlFor="reg-email" className="block text-sm font-medium text-slate-800">
            Email address
          </label>
          <input
            id="reg-email"
            type="email"
            {...register('email')}
            className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-teal-600 focus:outline-none focus:ring-2 focus:ring-teal-600"
          />
          {errors.email && (
            <p className="mt-1 text-xs text-red-700">{errors.email.message}</p>
          )}
        </div>

        <div>
          <label htmlFor="reg-password" className="block text-sm font-medium text-slate-800">
            Password
          </label>
          <input
            id="reg-password"
            type="password"
            {...register('password')}
            className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm focus:border-teal-600 focus:outline-none focus:ring-2 focus:ring-teal-600"
          />
          <p className="mt-1 text-xs text-slate-500">
            12+ chars with uppercase, lowercase, number, and special character.
          </p>
          {errors.password && (
            <p className="mt-1 text-xs text-red-700">{errors.password.message}</p>
          )}
        </div>

        {selectedRole === 'DOCTOR' && (
          <div className="space-y-3 rounded-lg border border-slate-200 bg-slate-50 p-3.5">
            <div>
              <label htmlFor="doc-fullname" className="block text-sm font-medium text-slate-800">
                Full Name
              </label>
              <input
                id="doc-fullname"
                type="text"
                placeholder="Dr. A. K. Rao"
                {...register('fullName')}
                className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm"
              />
            </div>
            <div>
              <label htmlFor="doc-regno" className="block text-sm font-medium text-slate-800">
                Medical Registration Number
              </label>
              <input
                id="doc-regno"
                type="text"
                placeholder="MCI-2026-12345"
                {...register('registrationNumber')}
                className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm"
              />
              {errors.registrationNumber && (
                <p className="mt-1 text-xs text-red-700">{errors.registrationNumber.message}</p>
              )}
            </div>
            <div>
              <label htmlFor="doc-spec" className="block text-sm font-medium text-slate-800">
                Specialisation (optional)
              </label>
              <input
                id="doc-spec"
                type="text"
                placeholder="Cardiology"
                {...register('specialisation')}
                className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm"
              />
            </div>
          </div>
        )}

        <button
          type="submit"
          disabled={isSubmitting}
          className="w-full rounded-lg bg-teal-700 px-4 py-2.5 text-sm font-semibold text-white hover:bg-teal-800 disabled:opacity-60"
        >
          {isSubmitting ? 'Creating account...' : 'Create Account'}
        </button>
      </form>
    </div>
  );
}

export function EmailVerificationPage() {
  const [params] = useSearchParams();
  const [token, setToken] = useState(params.get('token') ?? '');
  const [status, setStatus] = useState<'idle' | 'success' | 'error'>('idle');
  const [message, setMessage] = useState('');

  const handleVerify = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      const res = await apiFetch<{ message: string }>(
        '/api/v1/auth/verify-email',
        { method: 'POST', body: JSON.stringify({ token }) },
        false,
      );
      setStatus('success');
      setMessage(res.message);
    } catch (err) {
      setStatus('error');
      setMessage(err instanceof ApiError ? err.message : 'Verification failed');
    }
  };

  return (
    <div className="mx-auto max-w-md rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
      <h1 className="text-xl font-bold text-slate-900">Verify Your Email</h1>
      <form onSubmit={handleVerify} className="mt-4 space-y-4">
        <div>
          <label htmlFor="verify-token" className="block text-sm font-medium text-slate-800">
            Verification Token
          </label>
          <input
            id="verify-token"
            type="text"
            value={token}
            onChange={(e) => setToken(e.target.value)}
            required
            className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
          />
        </div>
        <button
          type="submit"
          className="w-full rounded-lg bg-teal-700 px-4 py-2 text-sm font-semibold text-white hover:bg-teal-800"
        >
          Verify Email
        </button>
      </form>
      {status === 'success' && (
        <div className="mt-4 rounded-lg bg-emerald-50 p-3 text-sm text-emerald-900">
          {message}.{' '}
          <Link to="/login" className="font-semibold underline">
            Sign in now
          </Link>
        </div>
      )}
      {status === 'error' && (
        <div className="mt-4 rounded-lg bg-red-50 p-3 text-sm text-red-800">{message}</div>
      )}
    </div>
  );
}

export function ForgotPasswordPage() {
  const [email, setEmail] = useState('');
  const [done, setDone] = useState(false);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    await apiFetch(
      '/api/v1/auth/password-reset/request',
      { method: 'POST', body: JSON.stringify({ email }) },
      false,
    );
    setDone(true);
  };

  return (
    <div className="mx-auto max-w-md rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
      <h1 className="text-xl font-bold text-slate-900">Reset Password</h1>
      <p className="mt-1 text-sm text-slate-600">
        Enter your registered email to receive a 1-hour password reset link.
      </p>
      {done ? (
        <p className="mt-4 rounded-lg bg-emerald-50 p-3 text-sm text-emerald-900">
          If that email exists, a reset link has been sent (check Mailpit at localhost:8025 in dev).
        </p>
      ) : (
        <form onSubmit={handleSubmit} className="mt-4 space-y-4">
          <div>
            <label htmlFor="forgot-email" className="block text-sm font-medium text-slate-800">
              Email address
            </label>
            <input
              id="forgot-email"
              type="email"
              required
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
            />
          </div>
          <button
            type="submit"
            className="w-full rounded-lg bg-teal-700 px-4 py-2 text-sm font-semibold text-white hover:bg-teal-800"
          >
            Send Reset Link
          </button>
        </form>
      )}
    </div>
  );
}

export function ResetPasswordPage() {
  const [params] = useSearchParams();
  const [token, setToken] = useState(params.get('token') ?? '');
  const [newPassword, setNewPassword] = useState('');
  const [message, setMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    try {
      const res = await apiFetch<{ message: string }>(
        '/api/v1/auth/password-reset/confirm',
        { method: 'POST', body: JSON.stringify({ token, newPassword }) },
        false,
      );
      setMessage(res.message);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Unable to reset password');
    }
  };

  return (
    <div className="mx-auto max-w-md rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
      <h1 className="text-xl font-bold text-slate-900">Choose New Password</h1>
      {message && (
        <div className="mt-4 rounded-lg bg-emerald-50 p-3 text-sm text-emerald-900">
          {message}.{' '}
          <Link to="/login" className="font-semibold underline">
            Sign in
          </Link>
        </div>
      )}
      {error && (
        <div className="mt-4 rounded-lg bg-red-50 p-3 text-sm text-red-800">{error}</div>
      )}
      <form onSubmit={handleSubmit} className="mt-4 space-y-4">
        <div>
          <label htmlFor="reset-token" className="block text-sm font-medium text-slate-800">
            Reset Token
          </label>
          <input
            id="reset-token"
            type="text"
            required
            value={token}
            onChange={(e) => setToken(e.target.value)}
            className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
          />
        </div>
        <div>
          <label htmlFor="reset-pw" className="block text-sm font-medium text-slate-800">
            New Password
          </label>
          <input
            id="reset-pw"
            type="password"
            required
            value={newPassword}
            onChange={(e) => setNewPassword(e.target.value)}
            className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
          />
        </div>
        <button
          type="submit"
          className="w-full rounded-lg bg-teal-700 px-4 py-2 text-sm font-semibold text-white hover:bg-teal-800"
        >
          Update Password
        </button>
      </form>
    </div>
  );
}
