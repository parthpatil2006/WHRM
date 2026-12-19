import { useState, type ReactNode } from 'react';
import { Link, NavLink, useNavigate } from 'react-router-dom';
import { homePathForRole, useAuth } from '../lib/auth';
import { StatusBadge } from './UiStates';

interface NavItem {
  to: string;
  label: string;
  end?: boolean;
}

const NAV_BY_ROLE: Record<string, NavItem[]> = {
  PATIENT: [
    { to: '/dashboard', label: 'Overview', end: true },
    { to: '/dashboard/profile', label: 'Profile' },
    { to: '/dashboard/records', label: 'Medical Records' },
    { to: '/dashboard/consents', label: 'Consents' },
    { to: '/dashboard/audit', label: 'Audit Log' },
  ],
  DOCTOR: [
    { to: '/doctor', label: 'Doctor Console', end: true },
    { to: '/doctor/patients', label: 'Consented Patients' },
  ],
  ADMIN: [
    { to: '/admin', label: 'Overview', end: true },
    { to: '/admin/doctors', label: 'Doctor Queue' },
    { to: '/admin/users', label: 'Users' },
    { to: '/admin/emergency', label: 'Emergency Events' },
    { to: '/admin/audit', label: 'Audit Log' },
  ],
};

export function Layout({ children }: { children: ReactNode }) {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const [menuOpen, setMenuOpen] = useState(false);

  const navItems = user ? NAV_BY_ROLE[user.role] ?? [] : [];

  const handleLogout = async () => {
    await logout();
    navigate('/login');
  };

  return (
    <div className="min-h-screen bg-slate-50 text-slate-900">
      <header className="sticky top-0 z-30 border-b border-slate-200 bg-white">
        <div className="mx-auto flex max-w-7xl items-center justify-between px-4 py-3 sm:px-6">
          <div className="flex items-center gap-6">
            <Link
              to={user ? homePathForRole(user.role) : '/'}
              className="flex items-center gap-2 text-lg font-bold tracking-tight text-teal-800 focus:outline-none focus:ring-2 focus:ring-teal-600 rounded"
            >
              <span className="inline-flex h-8 w-8 items-center justify-center rounded-lg bg-teal-700 text-sm font-bold text-white">
                W
              </span>
              <span>WHRM</span>
            </Link>

            {user && (
              <nav aria-label="Main navigation" className="hidden md:flex items-center gap-1">
                {navItems.map((item) => (
                  <NavLink
                    key={item.to}
                    to={item.to}
                    end={item.end}
                    className={({ isActive }) =>
                      `rounded-lg px-3 py-1.5 text-sm font-medium transition-colors focus:outline-none focus:ring-2 focus:ring-teal-600 ${
                        isActive
                          ? 'bg-teal-50 text-teal-900'
                          : 'text-slate-700 hover:bg-slate-100 hover:text-slate-900'
                      }`
                    }
                  >
                    {item.label}
                  </NavLink>
                ))}
              </nav>
            )}
          </div>

          <div className="flex items-center gap-3">
            {user ? (
              <>
                <div className="hidden sm:flex items-center gap-2 text-sm">
                  <span className="text-slate-600">{user.email}</span>
                  <StatusBadge label={user.role} tone="blue" />
                </div>
                <button
                  type="button"
                  onClick={handleLogout}
                  className="rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm font-medium text-slate-800 hover:bg-slate-100 focus:outline-none focus:ring-2 focus:ring-teal-600"
                >
                  Sign Out
                </button>
                <button
                  type="button"
                  onClick={() => setMenuOpen((o) => !o)}
                  aria-label="Toggle navigation menu"
                  aria-expanded={menuOpen}
                  className="md:hidden rounded-lg border border-slate-300 px-2.5 py-1.5 text-sm font-medium text-slate-700"
                >
                  Menu
                </button>
              </>
            ) : (
              <div className="flex items-center gap-2">
                <Link
                  to="/login"
                  className="rounded-lg px-3 py-1.5 text-sm font-medium text-slate-700 hover:bg-slate-100"
                >
                  Sign In
                </Link>
                <Link
                  to="/register"
                  className="rounded-lg bg-teal-700 px-3.5 py-1.5 text-sm font-medium text-white hover:bg-teal-800"
                >
                  Register
                </Link>
              </div>
            )}
          </div>
        </div>

        {user && menuOpen && (
          <nav
            aria-label="Mobile navigation"
            className="border-t border-slate-200 bg-white px-4 py-2 md:hidden"
          >
            <div className="flex flex-col gap-1">
              {navItems.map((item) => (
                <NavLink
                  key={item.to}
                  to={item.to}
                  end={item.end}
                  onClick={() => setMenuOpen(false)}
                  className={({ isActive }) =>
                    `rounded-lg px-3 py-2 text-sm font-medium ${
                      isActive ? 'bg-teal-50 text-teal-900' : 'text-slate-700'
                    }`
                  }
                >
                  {item.label}
                </NavLink>
              ))}
            </div>
          </nav>
        )}
      </header>

      <main className="mx-auto max-w-7xl px-4 py-6 sm:px-6">{children}</main>
    </div>
  );
}
