import { describe, expect, it } from 'vitest';
import { LOGOUT_FLAG_KEY, logoutFlagIn } from '@/auth/session/logout-flag';

function memoryStorage() {
  const values = new Map<string, string>();
  return {
    values,
    getItem: (key: string) => values.get(key) ?? null,
    setItem: (key: string, value: string) => {
      values.set(key, value);
    },
    removeItem: (key: string) => {
      values.delete(key);
    },
  };
}

function refusingStorage() {
  const refuse = () => {
    throw new DOMException('Storage is blocked', 'SecurityError');
  };
  return { getItem: refuse, setItem: refuse, removeItem: refuse };
}

describe('logoutFlagIn', () => {
  it('remembers an unfinished logout until it is cleared', () => {
    const flag = logoutFlagIn(memoryStorage());

    expect(flag.isSet()).toBe(false);
    flag.set();
    expect(flag.isSet()).toBe(true);
    flag.clear();
    expect(flag.isSet()).toBe(false);
  });

  it('keeps one yes/no value and nothing else – no token, no id (SEC-007)', () => {
    const storage = memoryStorage();

    logoutFlagIn(storage).set();

    expect([...storage.values]).toEqual([[LOGOUT_FLAG_KEY, 'yes']]);
  });

  it("assumes the logout didn't finish when storage can't be read – one password too many is safe", () => {
    const flag = logoutFlagIn(refusingStorage());

    expect(() => {
      flag.set();
      flag.clear();
    }).not.toThrow();
    expect(flag.isSet()).toBe(true);
  });
});
