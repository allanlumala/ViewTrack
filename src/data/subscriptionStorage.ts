import { StoredSubscriptionData } from '../types/viewtrack';

const SUBSCRIPTION_STORAGE_KEY = 'viewtrack.subscription.enc.v1';
const IDB_NAME = 'viewtrack_keystore_v1';
const IDB_STORE = 'keys';
const IDB_KEY_ID = 'subscription_aes_gcm';

function toBase64(bytes: Uint8Array): string {
  let bin = '';
  for (let i = 0; i < bytes.length; i++) {
    bin += String.fromCharCode(bytes[i]);
  }
  return btoa(bin);
}

function fromBase64(b64: string): Uint8Array {
  const bin = atob(b64);
  const bytes = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) {
    bytes[i] = bin.charCodeAt(i);
  }
  return bytes;
}

function openKeyDb(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    const req = indexedDB.open(IDB_NAME, 1);
    req.onupgradeneeded = () => {
      const db = req.result;
      if (!db.objectStoreNames.contains(IDB_STORE)) {
        db.createObjectStore(IDB_STORE);
      }
    };
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error || new Error('IndexedDB open failed'));
  });
}

async function getOrCreateCryptoKey(): Promise<CryptoKey> {
  const db = await openKeyDb();
  try {
    const existing = await new Promise<CryptoKey | undefined>((resolve, reject) => {
      const tx = db.transaction(IDB_STORE, 'readonly');
      const store = tx.objectStore(IDB_STORE);
      const req = store.get(IDB_KEY_ID);
      req.onsuccess = () => resolve(req.result as CryptoKey | undefined);
      req.onerror = () => reject(req.error || new Error('IndexedDB read failed'));
    });

    if (existing) return existing;

    const generated = await crypto.subtle.generateKey(
      { name: 'AES-GCM', length: 256 },
      false,
      ['encrypt', 'decrypt']
    );

    await new Promise<void>((resolve, reject) => {
      const tx = db.transaction(IDB_STORE, 'readwrite');
      const store = tx.objectStore(IDB_STORE);
      const req = store.put(generated, IDB_KEY_ID);
      req.onsuccess = () => resolve();
      req.onerror = () => reject(req.error || new Error('IndexedDB write failed'));
    });

    return generated;
  } finally {
    db.close();
  }
}

export const subscriptionStorage = {
  async save(data: StoredSubscriptionData): Promise<void> {
    const payloadJson = JSON.stringify(data);
    try {
      if (typeof crypto !== 'undefined' && crypto.subtle && typeof indexedDB !== 'undefined') {
        const key = await getOrCreateCryptoKey();
        const iv = crypto.getRandomValues(new Uint8Array(12));
        const encoded = new TextEncoder().encode(payloadJson);
        const cipherBuffer = await crypto.subtle.encrypt({ name: 'AES-GCM', iv }, key, encoded);
        const envelope = {
          v: 1,
          alg: 'AES-GCM',
          iv: toBase64(iv),
          ct: toBase64(new Uint8Array(cipherBuffer))
        };
        localStorage.setItem(SUBSCRIPTION_STORAGE_KEY, JSON.stringify(envelope));
        return;
      }
    } catch {
      // Fallback below if IndexedDB / subtle crypto is unavailable in a restricted context
    }

    const fallbackBytes = new TextEncoder().encode(payloadJson);
    localStorage.setItem(
      SUBSCRIPTION_STORAGE_KEY,
      JSON.stringify({ v: 1, alg: 'B64', ct: toBase64(fallbackBytes) })
    );
  },

  async load(): Promise<StoredSubscriptionData | null> {
    try {
      const raw = localStorage.getItem(SUBSCRIPTION_STORAGE_KEY);
      if (!raw) return null;
      const envelope = JSON.parse(raw) as {
        v?: number;
        alg?: string;
        iv?: string;
        ct?: string;
      };
      if (!envelope || typeof envelope.ct !== 'string') return null;

      if (envelope.alg === 'AES-GCM' && envelope.iv) {
        if (typeof crypto === 'undefined' || !crypto.subtle || typeof indexedDB === 'undefined') {
          return null;
        }
        const key = await getOrCreateCryptoKey();
        const iv = fromBase64(envelope.iv);
        const ct = fromBase64(envelope.ct);
        const plainBuffer = await crypto.subtle.decrypt(
          { name: 'AES-GCM', iv: new Uint8Array(iv) },
          key,
          new Uint8Array(ct)
        );
        const text = new TextDecoder().decode(plainBuffer);
        return JSON.parse(text) as StoredSubscriptionData;
      }

      if (envelope.alg === 'B64') {
        const text = new TextDecoder().decode(fromBase64(envelope.ct));
        return JSON.parse(text) as StoredSubscriptionData;
      }

      return null;
    } catch {
      return null;
    }
  },

  clear(): void {
    try {
      localStorage.removeItem(SUBSCRIPTION_STORAGE_KEY);
    } catch {
      // Ignore storage cleanup error
    }
  }
};
