import { describe, expect, it } from 'vitest';
import { checkIssuerSetting, parseIssuer } from '../../build/oidc-issuer.ts';

describe('parseIssuer', () => {
  it('accepts the local Keycloak and an https address', () => {
    expect(parseIssuer('http://localhost:8180/realms/linden').origin).toBe('http://localhost:8180');
    expect(parseIssuer('https://auth.example.com/realms/linden').origin).toBe('https://auth.example.com');
  });

  it('refuses plain http anywhere but localhost – also 127.0.0.1', () => {
    expect(() => parseIssuer('http://auth.example.com/realms/linden')).toThrow(/must use https/);
    expect(() => parseIssuer('http://127.0.0.1:8180/realms/linden')).toThrow(/must use https/);
  });

  it('refuses anything but a realm address', () => {
    expect(() => parseIssuer('not an address')).toThrow(/is not an address/);
    expect(() => parseIssuer('http://localhost:8180/')).toThrow(/\/realms\/<name>/);
    expect(() => parseIssuer('http://localhost:8180/realms/linden?x=1')).toThrow(/must not contain/);
  });
});

describe('checkIssuerSetting', () => {
  it('requires the address on the development server and in the fake-lock build', () => {
    expect(() => checkIssuerSetting('development', undefined)).toThrow(/is missing in mode "development"/);
    expect(() => checkIssuerSetting('fake-lock', '')).toThrow(/is missing/);
  });

  it('lets the production build go without it – it has no lock, so no login, until any server', () => {
    expect(checkIssuerSetting('production', undefined)).toBeUndefined();
  });
});
