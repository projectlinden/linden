import { describe, expect, it } from 'vitest';
import viteConfig from '../../vite.config.ts';
import { checkLockSetting } from '../../build/lock-setting.ts';

describe('checkLockSetting', () => {
  it('allows the fake lock on the development server and in the fake-lock build', () => {
    expect(() => {
      checkLockSetting('development', 'fake');
    }).not.toThrow();
    expect(() => {
      checkLockSetting('fake-lock', 'fake');
    }).not.toThrow();
  });

  it('refuses the fake lock in a production build', () => {
    expect(() => {
      checkLockSetting('production', 'fake');
    }).toThrow(/never goes into a production build/);
  });

  it('refuses the fake lock in any other mode, too', () => {
    expect(() => {
      checkLockSetting('staging', 'fake');
    }).toThrow(/not allowed in mode "staging"/);
  });

  it('allows a build without a lock setting', () => {
    expect(() => {
      checkLockSetting('production', undefined);
    }).not.toThrow();
    expect(() => {
      checkLockSetting('production', '');
    }).not.toThrow();
  });

  it('refuses a fake-lock build without the fake lock', () => {
    expect(() => {
      checkLockSetting('fake-lock', undefined);
    }).toThrow(/needs VITE_LOCK=fake/);
  });

  it('refuses an unknown value', () => {
    expect(() => {
      checkLockSetting('development', 'fakee');
    }).toThrow(/Unknown VITE_LOCK "fakee"/);
  });
});

describe('vite.config.ts', () => {
  it('runs the lock guard', () => {
    const names = (viteConfig({ command: 'serve', mode: 'development' }).plugins ?? [])
      .flat()
      .map((plugin) => (plugin !== null && typeof plugin === 'object' && 'name' in plugin ? plugin.name : undefined));
    expect(names).toContain('lock-guard');
  });
});
