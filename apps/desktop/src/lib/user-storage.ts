// R2C-6 / CL-3: user-scoped persistence. On shared devices, A's cached
// bootstrap, conversations, offline queue and provider keys must never be
// readable by B — and A's queued writes must never flush under B's token.
// (Desktop has no Dexie app store; chats persist via klie.conversations.)

let storageUserId: string | null = null;

export function setStorageUserId(id: string | null) {
  storageUserId = id ?? null;
}

export function getStorageUserId(): string | null {
  return storageUserId;
}

// Keys holding identity-bearing data. Device prefs (theme, engine, model
// downloads, …) stay unscoped on purpose.
const USER_DATA_PREFIXES = [
  "klie.conversations",
  "klie.cachedBootstrap",
  "klie.lastBootstrapSync",
  "klie.cachedBootstrapRedLight",
  "klie.offlinePointsQueue",
  "klie.followedCreators",
  "klie.userPersona",
  "klie.cloudAIKey",
  "klie.cloudAIProvider",
  "klie.cloudProviders",
  "klie.search.history",
  "klie.offlineLicenseJWT",
  "klie_session_user",
  "klie.dataLog",
  "klie.lastProfileSync",
  "klie.redLightMode",
  "klie.my.interests",
  "klie.deletedChats",
  "klie.archivedChats",
  "klie_blocked_characters",
  "klie.feedback.chat.",
  "klie.feedback.app",
  "klie_discord_enabled_conv_",
  "klie.discord_enabled_conv_",
];

const LEGACY_UNSCOPED_USER_KEYS = [
  "klie.conversations",
  "klie.cachedBootstrap",
  "klie.lastBootstrapSync",
  "klie.cachedBootstrapRedLight",
  "klie.offlinePointsQueue",
  "klie.followedCreators",
  "klie.userPersona",
  "klie.cloudAIKey",
  "klie.cloudAIProvider",
  "klie.cloudProviders",
  "klie.search.history",
  "klie.offlineLicenseJWT",
  "klie_session_user",
  "klie.dataLog",
  "klie.lastProfileSync",
  "klie.redLightMode",
  "klie.my.interests",
  "klie.deletedChats",
  "klie.archivedChats",
  "klie_blocked_characters",
];

function isUserDataKey(key: string): boolean {
  return USER_DATA_PREFIXES.some(
    (prefix) => key === prefix || key.startsWith(prefix)
  );
}

export function scopedKey(key: string, userId?: string | null): string {
  const id = userId ?? storageUserId;
  if (!id) return key;
  if (key.startsWith(`klie.${id}.`)) return key;
  if (isUserDataKey(key)) {
    return key.startsWith("klie.")
      ? `klie.${id}.${key.slice("klie.".length)}`
      : `klie.${id}.${key}`;
  }
  return key;
}

function guardBrowser(): boolean {
  return typeof window !== "undefined" && !!window.localStorage;
}

/** Drop-in for localStorage on identity-bearing keys (read + write). */
export const userStorage = {
  getItem(key: string): string | null {
    if (!guardBrowser()) return null;
    return window.localStorage.getItem(scopedKey(key));
  },
  setItem(key: string, value: string): void {
    if (!guardBrowser()) return;
    try {
      window.localStorage.setItem(scopedKey(key), value);
    } catch {
      // Quota/private-mode — cache is best-effort.
    }
  },
  removeItem(key: string): void {
    if (!guardBrowser()) return;
    window.localStorage.removeItem(scopedKey(key));
  },
};

/** Wipe the current user's scoped keys + legacy unscoped user keys + dynamic
 *  per-conversation keys. Called on logout (and user switch). Device prefs
 *  are left alone. NOTE: klie.session is auth bootstrap (chicken-and-egg
 *  for scoping) — it is wiped here explicitly. */
export function wipeUserStorage(): void {
  if (!guardBrowser()) return;
  const id = storageUserId;
  try {
    for (const key of LEGACY_UNSCOPED_USER_KEYS) {
      window.localStorage.removeItem(key);
      if (id) window.localStorage.removeItem(scopedKey(key, id));
    }
    window.localStorage.removeItem("klie.session");
    const doomed: string[] = [];
    for (let i = 0; i < window.localStorage.length; i++) {
      const k = window.localStorage.key(i);
      if (!k) continue;
      const unscoped =
        k.startsWith("klie.feedback.chat.") ||
        k.startsWith("klie.feedback.app") ||
        k.startsWith("klie_discord_enabled_conv_") ||
        k.startsWith("klie.discord_enabled_conv_");
      const scoped =
        id != null &&
        (k.startsWith(`klie.${id}.feedback.chat.`) ||
          k.startsWith(`klie.${id}.feedback.app`) ||
          k.startsWith(`klie.${id}.discord_enabled_conv_`) ||
          k.startsWith(`klie.${id}.klie_discord_enabled_conv_`));
      if (unscoped || scoped) doomed.push(k);
    }
    doomed.forEach((k) => window.localStorage.removeItem(k));
  } catch {
    // Best-effort.
  }
}
