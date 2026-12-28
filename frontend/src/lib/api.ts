import { BRAND } from "./brand";
import type { ApiEnvelope, AuthTokens, UserProfile } from "@/types/api";

const ACCESS_KEY = "utsavsetu_access_token";
const REFRESH_KEY = "utsavsetu_refresh_token";
const USER_KEY = "utsavsetu_user";

export function saveSession(tokens: AuthTokens) {
  if (typeof window === "undefined") return;
  localStorage.setItem(ACCESS_KEY, tokens.accessToken);
  localStorage.setItem(REFRESH_KEY, tokens.refreshToken);
  localStorage.setItem(USER_KEY, JSON.stringify(tokens.user));
  window.dispatchEvent(new Event("auth-changed"));
}

export function clearSession() {
  if (typeof window === "undefined") return;
  localStorage.removeItem(ACCESS_KEY);
  localStorage.removeItem(REFRESH_KEY);
  localStorage.removeItem(USER_KEY);
  window.dispatchEvent(new Event("auth-changed"));
}

export function getAccessToken(): string | null {
  if (typeof window === "undefined") return null;
  return localStorage.getItem(ACCESS_KEY);
}

export function getStoredUser(): UserProfile | null {
  if (typeof window === "undefined") return null;
  try {
    const raw = localStorage.getItem(USER_KEY);
    return raw ? (JSON.parse(raw) as UserProfile) : null;
  } catch {
    return null;
  }
}

export class ApiError extends Error {
  status: number;
  code?: string;
  constructor(status: number, message: string, code?: string) {
    super(message);
    this.status = status;
    this.code = code;
  }
}

async function rawFetch<T>(
  path: string,
  options: RequestInit = {},
  retry = true
): Promise<T> {
  const token = getAccessToken();
  const headers = new Headers(options.headers);
  if (!headers.has("Content-Type") && options.body) {
    headers.set("Content-Type", "application/json");
  }
  if (token) {
    headers.set("Authorization", `Bearer ${token}`);
  }

  const res = await fetch(`${BRAND.apiBaseUrl}${path}`, {
    ...options,
    headers,
    cache: "no-store",
  });

  if (res.status === 401 && retry && typeof window !== "undefined") {
    const refresh = localStorage.getItem(REFRESH_KEY);
    if (refresh) {
      try {
        const refRes = await fetch(`${BRAND.apiBaseUrl}/auth/refresh`, {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ refreshToken: refresh }),
        });
        if (refRes.ok) {
          const refJson = (await refRes.json()) as ApiEnvelope<AuthTokens>;
          saveSession(refJson.data);
          return rawFetch<T>(path, options, false);
        }
      } catch {
        // Fall through to clear session
      }
      clearSession();
    }
  }

  const json = await res.json().catch(() => null);
  if (!res.ok) {
    throw new ApiError(
      res.status,
      json?.message || `Request failed (${res.status})`,
      json?.code
    );
  }
  return (json as ApiEnvelope<T>).data;
}

export const api = {
  get: <T>(path: string) => rawFetch<T>(path, { method: "GET" }),
  post: <T>(path: string, body?: unknown, extraHeaders?: Record<string, string>) =>
    rawFetch<T>(path, {
      method: "POST",
      body: body !== undefined ? JSON.stringify(body) : undefined,
      headers: extraHeaders,
    }),
  put: <T>(path: string, body?: unknown) =>
    rawFetch<T>(path, {
      method: "PUT",
      body: body !== undefined ? JSON.stringify(body) : undefined,
    }),
  patch: <T>(path: string, body?: unknown) =>
    rawFetch<T>(path, {
      method: "PATCH",
      body: body !== undefined ? JSON.stringify(body) : undefined,
    }),
};
