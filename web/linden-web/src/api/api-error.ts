/**
 * Why a call to our API gave no answer the screen can use. Screens turn each kind into a calm sentence (UX-002,
 * UX-008) – they never show text from the network.
 */
export type ApiFailure =
  /** The browser knows it has no network. */
  | { readonly kind: 'offline' }
  /** No answer in time. */
  | { readonly kind: 'timeout' }
  /** The request never got an answer – server down, a proxy in between, a lost connection. */
  | { readonly kind: 'unreachable' }
  /** `401` even after one renewal – the login is over. */
  | { readonly kind: 'logged-out' }
  /** The API answered with an error (Problem Details, RFC 9457) – or with something we don't understand. */
  | {
      readonly kind: 'problem';
      readonly status: number;
      /** The API's stable error code (`circle_not_found`, …), or `unknown`. */
      readonly code: string;
      /** For the *Reference* line under a `500` – so a bug can be traced. */
      readonly correlationId: string | undefined;
      /** Which fields were invalid, and why (`400`) – never the rejected values. */
      readonly fields: readonly FieldError[];
    };

export interface FieldError {
  readonly field: string;
  readonly reason: string;
}

/** Carries an {@link ApiFailure}. Its message is built only from checked values – never a token, a body or a header. */
export class ApiError extends Error {
  readonly failure: ApiFailure;

  constructor(failure: ApiFailure) {
    super(describe(failure));
    this.name = 'ApiError';
    this.failure = failure;
  }
}

const SAFE_CODE = /^[a-z][a-z0-9_]{0,63}$/;
const SAFE_CORRELATION_ID = /^[A-Za-z0-9-]{1,64}$/;
const SAFE_FIELD = /^[A-Za-z0-9_.[\]]{1,100}$/;
const SAFE_REASON = /^[\w ,.'()-]{1,200}$/;

/**
 * Reads an error answer defensively: the body comes from the network (and a proxy may answer with HTML), so only
 * values that look exactly like ours are kept – everything else becomes `unknown` or is dropped.
 */
export function problemFrom(status: number, body: unknown): ApiFailure {
  const record = isRecord(body) ? body : {};
  const code = typeof record.code === 'string' && SAFE_CODE.test(record.code) ? record.code : 'unknown';
  const correlationId =
    typeof record.correlationId === 'string' && SAFE_CORRELATION_ID.test(record.correlationId)
      ? record.correlationId
      : undefined;
  return { kind: 'problem', status, code, correlationId, fields: fieldErrorsFrom(record.errors) };
}

function fieldErrorsFrom(errors: unknown): FieldError[] {
  if (!Array.isArray(errors)) {
    return [];
  }
  return errors.flatMap((error: unknown) =>
    isRecord(error) &&
    typeof error.field === 'string' &&
    typeof error.reason === 'string' &&
    SAFE_FIELD.test(error.field) &&
    SAFE_REASON.test(error.reason)
      ? [{ field: error.field, reason: error.reason }]
      : [],
  );
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function describe(failure: ApiFailure): string {
  return failure.kind === 'problem'
    ? `The API answered ${String(failure.status)} ${failure.code}`
    : `The API call failed: ${failure.kind}`;
}
