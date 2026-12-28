import { ApiError, type ApiFailure } from './api-error';

/** What a screen shows for a failed call – always one of our own sentences, never text from the network. */
export interface FailureMessage {
  readonly text: string;
  /**
   * The *Reference* under an error on our side – the first eight characters of the correlation ID, without "…"
   * (UX-002, 2026-12-13): enough to find the request in the logs, short enough to read out. Shown as
   * *"Reference: 7f3a2c1e"*, tap to copy.
   */
  readonly reference: string | undefined;
  /** UX-008: no *Try again* where it can never help (`401`, `403`, `404`) – a button that can't work is a small lie. */
  readonly canRetry: boolean;
}

const UNREACHABLE = "We can't be reached right now. Try again in a moment.";
const OUR_SIDE = 'Something went wrong on our side. Try again in a moment.';

/**
 * The general sentence for a failure (UX-002, UX-011, UX-008). A screen with a sentence of its own for a code – the
 * invitation screens for `invitation_not_found`, *New kreds* for a name that is too long – checks that code first.
 */
export function failureMessage(failure: ApiFailure): FailureMessage {
  switch (failure.kind) {
    case 'offline':
      // UX-002 (2026-12-13): shown under the button that was tapped; no Try again – it would fail until the connection
      // is back; the line disappears by itself then. Stuen's and an unsent glimt's own lines come first.
      return {
        text: "You're offline right now. Try again when you're back online.",
        reference: undefined,
        canRetry: false,
      };
    case 'timeout':
    case 'unreachable':
      return { text: UNREACHABLE, reference: undefined, canRetry: true };
    case 'logged-out':
      return {
        text: "You've been logged out. Log in again – nothing you wrote is lost.",
        reference: undefined,
        canRetry: false,
      };
    case 'problem':
      return problemMessage(failure);
  }
}

/** The same, for any error a call can throw – one that isn't an {@link ApiError} is a bug on our side. */
export function failureMessageFor(error: Error): FailureMessage {
  return error instanceof ApiError
    ? failureMessage(error.failure)
    : { text: OUR_SIDE, reference: undefined, canRetry: true };
}

function problemMessage(failure: Extract<ApiFailure, { kind: 'problem' }>): FailureMessage {
  const canRetry = ![401, 403, 404].includes(failure.status);
  // 502/504 come from our own proxy: it is running, the API behind it isn't (a restart, an update). To the person
  // that is "can't be reached" – and no Reference, since the request never reached the API's logs (decided 2026-12-13).
  if (failure.code === 'service_unavailable' || failure.status === 502 || failure.status === 504) {
    return { text: UNREACHABLE, reference: undefined, canRetry };
  }
  if (failure.code === 'circle_not_found') {
    return { text: "This kreds isn't available any more.", reference: undefined, canRetry };
  }
  return {
    text: OUR_SIDE,
    reference: failure.correlationId?.slice(0, 8),
    canRetry,
  };
}
