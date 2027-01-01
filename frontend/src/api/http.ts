const TIMEOUT_MS = 10_000;

/** An answer with any status except 2xx. */
export class HttpError extends Error {
  readonly status: number;
  /** The header Retry-After, in seconds. */
  readonly retryAfter: number | undefined;

  constructor(message: string, response: Response) {
    super(message);
    this.name = 'HttpError';
    this.status = response.status;
    this.retryAfter = Number(response.headers.get('Retry-After')) || undefined;
  }
}

interface RequestOptions {
  method?: 'GET' | 'POST' | 'DELETE';
  /** Sent as JSON. */
  body?: unknown;
  /** Access token. Leave it out where everybody may read: an expired one is refused even there. */
  token?: string;
  signal?: AbortSignal | undefined;
}

/** Sends a request to a relative URL. Fails after 10 seconds and on every status except 2xx. */
export async function request(
  url: string,
  { method = 'GET', body, token, signal }: RequestOptions = {},
): Promise<Response> {
  const headers: Record<string, string> = {};
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }
  if (token !== undefined) {
    headers.Authorization = `Bearer ${token}`;
  }
  const timeout = AbortSignal.timeout(TIMEOUT_MS);
  const response = await fetch(url, {
    method,
    headers,
    body: body === undefined ? null : JSON.stringify(body),
    signal: signal ? AbortSignal.any([signal, timeout]) : timeout,
  });
  if (!response.ok) {
    throw new HttpError(`${method} ${url} failed with status ${response.status}`, response);
  }
  return response;
}

/** Loads JSON without a token. */
export async function getJson<T>(
  path: string,
  params: Record<string, string | undefined>,
  signal?: AbortSignal,
): Promise<T> {
  const query = new URLSearchParams();
  for (const [name, value] of Object.entries(params)) {
    if (value !== undefined) {
      query.set(name, value);
    }
  }
  const response = await request(query.size > 0 ? `${path}?${query}` : path, { signal });
  return (await response.json()) as T;
}
