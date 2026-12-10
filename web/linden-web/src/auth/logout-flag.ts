/**
 * Remembers on this device that a logout may not have reached Keycloak, so the next login asks for the password or
 * passkey (`prompt=login`) even if Keycloak's own session cookie survived. SEC-007's one documented `localStorage`
 * exception: one yes/no value – no token, no id, nothing about the person. It must survive closing the tab, because
 * that is when a shared tablet needs it.
 */
export interface LogoutFlag {
  set(): void;
  isSet(): boolean;
  clear(): void;
}

export const LOGOUT_FLAG_KEY = 'logoutUnconfirmed';

type FlagStorage = Pick<Storage, 'getItem' | 'setItem' | 'removeItem'>;

/** A storage that refuses everything – what a browser with blocked storage gives us. */
const BLOCKED_STORAGE: FlagStorage = {
  getItem: () => {
    throw new DOMException('Storage is blocked', 'SecurityError');
  },
  setItem: () => {
    throw new DOMException('Storage is blocked', 'SecurityError');
  },
  removeItem: () => {
    throw new DOMException('Storage is blocked', 'SecurityError');
  },
};

export function logoutFlagIn(storage: FlagStorage): LogoutFlag {
  let setOnThisPage = false; // a backup while the page lives, in case the storage refuses to write
  return {
    set: () => {
      setOnThisPage = true;
      try {
        storage.setItem(LOGOUT_FLAG_KEY, 'yes');
      } catch {
        // the backup above still covers this page
      }
    },
    isSet: () => {
      if (setOnThisPage) {
        return true;
      }
      try {
        return storage.getItem(LOGOUT_FLAG_KEY) !== null;
      } catch {
        return true; // can't read → assume the logout didn't finish: one password too many is safe
      }
    },
    clear: () => {
      setOnThisPage = false;
      try {
        storage.removeItem(LOGOUT_FLAG_KEY);
      } catch {
        // nothing we can reach to clear
      }
    },
  };
}

/** The flag in this browser's `localStorage` – or, if the browser blocks it, a flag that always counts as set. */
export function logoutFlagForThisDevice(): LogoutFlag {
  try {
    return logoutFlagIn(window.localStorage);
  } catch {
    return logoutFlagIn(BLOCKED_STORAGE);
  }
}
