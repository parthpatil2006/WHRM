import type { ProblemDetail } from './types';

const API_BASE = import.meta.env.VITE_API_BASE_URL ?? '';

export class ApiError extends Error {
  status: number;
  title?: string;

  constructor(status: number, message: string, title?: string) {
    super(message);
    this.status = status;
    this.title = title;
  }
}

type TokenAccessor = () => string | null;
type RefreshHandler = () => Promise<string | null>;

let getAccessToken: TokenAccessor = () => null;
let refreshAccessToken: RefreshHandler = async () => null;

export function configureApiAuth(
  accessor: TokenAccessor,
  refresher: RefreshHandler,
) {
  getAccessToken = accessor;
  refreshAccessToken = refresher;
}

async function parseError(res: Response): Promise<ApiError> {
  try {
    const body = (await res.json()) as Partial<ProblemDetail>;
    return new ApiError(
      res.status,
      body.detail || body.title || `Request failed (${res.status})`,
      body.title,
    );
  } catch {
    return new ApiError(res.status, `Request failed with status ${res.status}`);
  }
}

export async function apiFetch<T>(
  path: string,
  options: RequestInit = {},
  retryOnAuth = true,
): Promise<T> {
  const token = getAccessToken();
  const headers = new Headers(options.headers);
  if (!(options.body instanceof FormData) && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json');
  }
  if (token && !headers.has('Authorization')) {
    headers.set('Authorization', `Bearer ${token}`);
  }

  const res = await fetch(`${API_BASE}${path}`, {
    ...options,
    headers,
    credentials: 'include',
  });

  if (res.status === 401 && retryOnAuth && !path.startsWith('/api/v1/auth/')) {
    const nextToken = await refreshAccessToken();
    if (nextToken) {
      return apiFetch<T>(path, options, false);
    }
  }

  if (!res.ok) {
    throw await parseError(res);
  }

  if (res.status === 204) {
    return undefined as T;
  }

  return (await res.json()) as T;
}

export async function apiFetchBlob(
  path: string,
  retryOnAuth = true,
): Promise<Blob> {
  const token = getAccessToken();
  const headers = new Headers();
  if (token) {
    headers.set('Authorization', `Bearer ${token}`);
  }

  const res = await fetch(`${API_BASE}${path}`, {
    method: 'GET',
    headers,
    credentials: 'include',
  });

  if (res.status === 401 && retryOnAuth) {
    const nextToken = await refreshAccessToken();
    if (nextToken) {
      return apiFetchBlob(path, false);
    }
  }

  if (!res.ok) {
    throw await parseError(res);
  }
  return res.blob();
}

export async function downloadAuthenticatedFile(path: string, filename: string) {
  const blob = await apiFetchBlob(path);
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  URL.revokeObjectURL(url);
}
