import { afterEach, describe, expect, it, vi } from 'vitest';
import viteConfig from '../../vite.config.ts';
import { devServerCsp, strictCsp } from '../../build/csp.ts';

const ISSUER = new URL('http://localhost:8180/realms/linden');

/** Splits a policy into its directives: "script-src 'self'; …" → script-src → ["'self'"]. */
function directivesOf(policy: string): Map<string, string[]> {
  const directives = new Map<string, string[]>();
  for (const part of policy.split(';')) {
    const [name, ...values] = part.trim().split(/\s+/);
    if (name === undefined || name === '') continue;
    if (directives.has(name)) throw new Error(`Directive ${name} appears twice – the browser ignores the second`);
    directives.set(name, values);
  }
  return directives;
}

/** The real vite.config.ts – with Keycloak's address set here, so a developer's own .env.*.local can't change the result. */
function configFor(mode: string) {
  vi.stubEnv('VITE_OIDC_ISSUER', ISSUER.href);
  return viteConfig({ command: 'serve', mode });
}
const FORBIDDEN_VALUES = ["'unsafe-inline'", "'unsafe-eval'", "'unsafe-hashes'", 'data:', 'http:', 'https:'];
const FORBIDDEN_PREFIXES = ['ws:', 'wss:'];

describe('strictCsp', () => {
  afterEach(() => {
    vi.unstubAllEnvs();
  });

  const strict = directivesOf(strictCsp(ISSUER));

  it('allows no inline code, eval, WebSockets, wildcards or whole schemes – in any directive', () => {
    for (const [name, values] of strict) {
      for (const value of values) {
        expect(FORBIDDEN_VALUES, `${name} ${value}`).not.toContain(value);
        expect(
          FORBIDDEN_PREFIXES.some((prefix) => value.startsWith(prefix)),
          `${name} ${value}`,
        ).toBe(false);
        expect(value.includes('*'), `${name} ${value}`).toBe(false);
      }
    }
  });

  it('runs scripts and styles only from our own origin', () => {
    expect(strict.get('script-src')).toEqual(["'self'"]);
    expect(strict.get('style-src')).toEqual(["'self'"]);
  });

  it('talks only to our own origin and exactly Keycloak’s origin', () => {
    expect(strict.get('connect-src')).toEqual(["'self'", 'http://localhost:8180']);
    expect(directivesOf(strictCsp(undefined)).get('connect-src')).toEqual(["'self'"]);
  });

  it("sends forms only to our own origin and Keycloak's – the logout by POST", () => {
    expect(strict.get('form-action')).toEqual(["'self'", 'http://localhost:8180']);
    expect(directivesOf(strictCsp(undefined)).get('form-action')).toEqual(["'self'"]);
  });

  it('forbids framing, plug-ins and changing the base address', () => {
    expect(strict.get('frame-ancestors')).toEqual(["'none'"]);
    expect(strict.get('object-src')).toEqual(["'none'"]);
    expect(strict.get('base-uri')).toEqual(["'none'"]);
  });
});

describe('devServerCsp', () => {
  it('keeps the same locks against framing and plug-ins', () => {
    const dev = directivesOf(devServerCsp(ISSUER));
    expect(dev.get('frame-ancestors')).toEqual(["'none'"]);
    expect(dev.get('object-src')).toEqual(["'none'"]);
  });
});

describe('vite.config.ts', () => {
  it('serves the built app (preview) under the strict policy', () => {
    expect(configFor('fake-lock').preview?.headers?.['Content-Security-Policy']).toBe(strictCsp(ISSUER));
  });

  it('uses the looser policy only on the development server', () => {
    expect(configFor('development').server?.headers?.['Content-Security-Policy']).toBe(devServerCsp(ISSUER));
  });
});
