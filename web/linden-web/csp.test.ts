import {describe, expect, it} from 'vitest';
import viteConfig from './vite.config.ts';
import {DEV_SERVER_CSP, STRICT_CSP} from './csp.ts';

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

const FORBIDDEN_VALUES = ["'unsafe-inline'", "'unsafe-eval'", "'unsafe-hashes'", 'data:', 'http:', 'https:'];
const FORBIDDEN_PREFIXES = ['ws:', 'wss:'];

describe('STRICT_CSP', () => {
    const strict = directivesOf(STRICT_CSP);

    it('allows no inline code, eval, WebSockets, wildcards or whole schemes – in any directive', () => {
        for (const [name, values] of strict) {
            for (const value of values) {
                expect(FORBIDDEN_VALUES, `${name} ${value}`).not.toContain(value);
                expect(FORBIDDEN_PREFIXES.some((prefix) => value.startsWith(prefix)), `${name} ${value}`).toBe(false);
                expect(value.includes('*'), `${name} ${value}`).toBe(false);
            }
        }
    });

    it('runs scripts and styles only from our own origin', () => {
        expect(strict.get('script-src')).toEqual(["'self'"]);
        expect(strict.get('style-src')).toEqual(["'self'"]);
    });

    it('forbids framing, plug-ins and changing the base address', () => {
        expect(strict.get('frame-ancestors')).toEqual(["'none'"]);
        expect(strict.get('object-src')).toEqual(["'none'"]);
        expect(strict.get('base-uri')).toEqual(["'none'"]);
    });
});

describe('DEV_SERVER_CSP', () => {
    it('keeps the same locks against framing and plug-ins', () => {
        const dev = directivesOf(DEV_SERVER_CSP);
        expect(dev.get('frame-ancestors')).toEqual(["'none'"]);
        expect(dev.get('object-src')).toEqual(["'none'"]);
    });
});

describe('vite.config.ts', () => {
    it('serves the built app (preview) under the strict policy', () => {
        expect(viteConfig.preview?.headers?.['Content-Security-Policy']).toBe(STRICT_CSP);
    });

    it('uses the looser policy only on the development server', () => {
        expect(viteConfig.server?.headers?.['Content-Security-Policy']).toBe(DEV_SERVER_CSP);
    });
});
