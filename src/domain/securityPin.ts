const SALT_BYTES = 16;
const HASH_ITERATIONS = 1000;

export function isValidPinFormat(pin: string): boolean {
  return pin.length >= 4 && pin.length <= 6 && /^\d+$/.test(pin);
}

function bytesToHex(bytes: Uint8Array): string {
  return Array.from(bytes)
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('');
}

function hexToBytes(hex: string): Uint8Array | null {
  if (!hex || hex.length % 2 !== 0) return null;
  const out = new Uint8Array(hex.length / 2);
  for (let i = 0; i < out.length; i++) {
    const val = Number.parseInt(hex.slice(i * 2, i * 2 + 2), 16);
    if (Number.isNaN(val)) return null;
    out[i] = val;
  }
  return out;
}

async function computeDigest(pin: string, salt: Uint8Array): Promise<Uint8Array> {
  const encoder = new TextEncoder();
  const pinBytes = encoder.encode(pin);

  let input = new Uint8Array(salt.length + pinBytes.length);
  input.set(salt, 0);
  input.set(pinBytes, salt.length);
  let current = new Uint8Array(await crypto.subtle.digest('SHA-256', input));

  for (let i = 1; i < HASH_ITERATIONS; i++) {
    input = new Uint8Array(salt.length + current.length);
    input.set(salt, 0);
    input.set(current, salt.length);
    current = new Uint8Array(await crypto.subtle.digest('SHA-256', input));
  }
  return current;
}

export async function hashPin(pin: string): Promise<string> {
  const salt = new Uint8Array(SALT_BYTES);
  crypto.getRandomValues(salt);
  const digest = await computeDigest(pin, salt);
  return `${bytesToHex(salt)}:${bytesToHex(digest)}`;
}

export async function verifyPin(pin: string, storedHash: string): Promise<boolean> {
  const parts = storedHash.split(':');
  if (parts.length !== 2) return false;
  const salt = hexToBytes(parts[0]);
  const expected = hexToBytes(parts[1]);
  if (!salt || !expected) return false;
  const actual = await computeDigest(pin, salt);
  if (actual.length !== expected.length) return false;
  let diff = 0;
  for (let i = 0; i < expected.length; i++) {
    diff |= expected[i] ^ actual[i];
  }
  return diff === 0;
}
