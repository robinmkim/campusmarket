import { ApiError, toApiError } from "./problem";

async function call<T>(method: string, url: string, body?: unknown): Promise<T> {
  let response: Response;
  try {
    response = await fetch(url, {
      method,
      headers: body === undefined ? {} : { "Content-Type": "application/json" },
      body: body === undefined ? undefined : JSON.stringify(body),
    });
  } catch {
    throw new ApiError({
      status: 0,
      code: "offline",
      detail: "Could not reach CampusMarket. Check your connection and try again.",
      errors: {},
    });
  }
  if (!response.ok) throw await toApiError(response);
  return (response.status === 204 ? undefined : await response.json()) as T;
}

/** Calls the API through this site's own /api/v1 route, which adds the login token on the server. */
export const api = {
  get: <T>(path: string) => call<T>("GET", `/api/v1${path}`),
  post: <T>(path: string, body?: unknown) => call<T>("POST", `/api/v1${path}`, body),
  put: <T>(path: string, body?: unknown) => call<T>("PUT", `/api/v1${path}`, body),
  patch: <T>(path: string, body?: unknown) => call<T>("PATCH", `/api/v1${path}`, body),
  delete: <T>(path: string) => call<T>("DELETE", `/api/v1${path}`),
};

export const session = {
  login: (body: unknown) => call<unknown>("POST", "/api/session/login", body),
  signup: (body: unknown) => call<unknown>("POST", "/api/session/signup", body),
  logout: () => call<unknown>("POST", "/api/session/logout"),
};

export const liveTicket = () => call<{ url: string; ticket: string }>("POST", "/api/live");

export function describe(error: unknown): string {
  return error instanceof ApiError ? error.message : "That did not work. Try again in a moment.";
}

export const isLoggedOut = (error: unknown) => error instanceof ApiError && error.problem.status === 401;
