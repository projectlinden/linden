import { describe, expect, it } from 'vitest';
import { ApiError, problemFrom } from '@/api/api-error';

describe('problemFrom', () => {
  it("reads the API's own error answer – code, reference and invalid fields", () => {
    const failure = problemFrom(400, {
      type: 'about:blank',
      title: 'Bad Request',
      status: 400,
      code: 'validation_failed',
      correlationId: '7f3a2c1e-0000-4000-8000-000000000001',
      errors: [{ field: 'payload', reason: 'must not be empty' }],
    });

    expect(failure).toEqual({
      kind: 'problem',
      status: 400,
      code: 'validation_failed',
      correlationId: '7f3a2c1e-0000-4000-8000-000000000001',
      fields: [{ field: 'payload', reason: 'must not be empty' }],
    });
  });

  it('keeps nothing from an answer that is not ours – no text from the network reaches a screen or a log', () => {
    const hostile = '<script>alert(1)</script> Bearer fake-access-token-000';
    const failure = problemFrom(502, {
      code: hostile,
      correlationId: hostile,
      errors: [{ field: hostile, reason: hostile }],
    });

    expect(failure).toEqual({ kind: 'problem', status: 502, code: 'unknown', correlationId: undefined, fields: [] });
    expect(new ApiError(failure).message).not.toContain('fake-access-token');
  });

  it('turns a body that is not JSON at all into "unknown" – e.g. a proxy\'s HTML error page', () => {
    expect(problemFrom(502, '<html>Bad Gateway</html>')).toEqual({
      kind: 'problem',
      status: 502,
      code: 'unknown',
      correlationId: undefined,
      fields: [],
    });
  });
});
