import { describe, expect, it } from 'vitest';
import { glimtToBytes, readGlimt } from '@/features/glimt/glimt-content';

function bytesOf(text: string): Uint8Array {
  return new TextEncoder().encode(text);
}

// Promise (SEC-016 point 5): every glimt this phone seals carries an empty mentions list from the first version on, so
// the format never has to change when mentions arrive – a missing field would only show up months later (test rule 1).
describe('glimtToBytes and readGlimt', () => {
  it('writes the text and an empty mentions list, and reads the text back', () => {
    const bytes = glimtToBytes('  Hej fra sommerhuset 🌊\nFirst swim of the year. ');

    expect(new TextDecoder().decode(bytes)).toBe(
      '{"v":1,"text":"Hej fra sommerhuset 🌊\\nFirst swim of the year.","mentions":[]}',
    );
    expect(readGlimt(bytes)).toEqual({ text: 'Hej fra sommerhuset 🌊\nFirst swim of the year.' });
  });

  it('refuses to write a glimt without anything visible', () => {
    expect(() => glimtToBytes(' \n\u202E ')).toThrow();
  });
});

// Promise: a glimt from another phone – maybe not our app – never crashes this phone, and never shows text that
// pretends to be something else (test rule 4, the failure that matters).
describe('readGlimt with foreign content', () => {
  it.each([
    ['broken JSON', '{"v":1,"text":"Hej"'],
    ['JSON that is not an object', '["Hej"]'],
    ['an unknown version', '{"v":2,"text":"Hej","mentions":[]}'],
    ['text that is not text', '{"v":1,"text":{"html":"<b>Hej</b>"},"mentions":[]}'],
    ['text with nothing visible', '{"v":1,"text":"\\u200B\\u202E ","mentions":[]}'],
    ['more than a glimt may hold', `{"v":1,"text":"${'x'.repeat(64 * 1024)}","mentions":[]}`],
  ])('shows %s as "can\'t be shown" (null)', (_, json) => {
    expect(readGlimt(bytesOf(json))).toBeNull();
  });

  it('reads a glimt bigger than a kreds name may be – up to what the server allows', () => {
    const text = 'x'.repeat(10 * 1024);

    expect(readGlimt(bytesOf(JSON.stringify({ v: 1, text, mentions: [] })))?.text).toBe(text);
  });

  it('removes characters that reverse the text direction, and keeps the line breaks', () => {
    const json = JSON.stringify({ v: 1, text: 'Pay to \u202Emoc.evil\u202C\nThanks', mentions: [] });

    expect(readGlimt(bytesOf(json))?.text).toBe('Pay to moc.evil\nThanks');
  });

  it('never lets __proto__ reach an object of the app', () => {
    const glimt = readGlimt(bytesOf('{"v":1,"text":"Hej","mentions":[],"__proto__":{"admin":true}}'));

    expect(glimt).toEqual({ text: 'Hej' });
    expect(Object.getPrototypeOf(glimt)).toBe(Object.prototype);
  });
});
