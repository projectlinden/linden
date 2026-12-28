import { describe, expect, it } from 'vitest';
import { base64ToBytes, bytesToBase64 } from '@/api/base64';

// Promise: sealed bytes reach the server and come back unchanged – a wrong byte would quietly break a name or a post
// (test rule 2).
describe('Base64', () => {
  it('turns every possible byte into Base64 and back, unchanged', () => {
    const everyByte = Uint8Array.from({ length: 256 }, (_, index) => index);

    expect(base64ToBytes(bytesToBase64(everyByte))).toEqual(everyByte);
  });

  it('writes the same Base64 as the server', () => {
    const sealedFamily = new TextEncoder().encode('\u0000{"v":1,"name":"Family"}');

    expect(bytesToBase64(sealedFamily)).toBe('AHsidiI6MSwibmFtZSI6IkZhbWlseSJ9');
  });

  it('refuses text that is not Base64', () => {
    expect(() => base64ToBytes('not base64!')).toThrow();
  });
});
