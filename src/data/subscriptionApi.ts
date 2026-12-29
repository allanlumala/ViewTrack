import { SubscriptionApiResponse } from '../types/viewtrack';
import { getClientId } from './traccarApi';

export const VIEWTRACK_API = 'https://go.viewtrack.workers.dev';

export type SubscriptionCheckResult =
  | { kind: 'ok'; data: SubscriptionApiResponse }
  | { kind: 'unauthorized' }
  | { kind: 'rate_limited' }
  | { kind: 'unreachable'; message: string };

export async function checkSubscriptionStatus(
  basicAuth?: string
): Promise<SubscriptionCheckResult> {
  try {
    const headers: Record<string, string> = {
      Accept: 'application/json',
      'x-vt-client-id': getClientId()
    };
    if (basicAuth) {
      headers['Authorization'] = basicAuth;
    }

    const res = await fetch('/api/subscription/check', {
      method: 'GET',
      headers
    });

    if (res.status === 401) {
      return { kind: 'unauthorized' };
    }
    if (res.status === 429) {
      return { kind: 'rate_limited' };
    }
    if (res.status >= 500 || !res.ok) {
      return {
        kind: 'unreachable',
        message: `Server returned HTTP ${res.status}`
      };
    }

    const json = (await res.json()) as Partial<SubscriptionApiResponse>;
    if (
      !json ||
      typeof json.status !== 'string' ||
      typeof json.plan !== 'string' ||
      typeof json.exp !== 'number' ||
      typeof json.now !== 'number'
    ) {
      return {
        kind: 'unreachable',
        message: 'Invalid subscription response'
      };
    }

    return {
      kind: 'ok',
      data: {
        status: json.status,
        plan: json.plan,
        exp: json.exp,
        now: json.now,
        admin: Boolean(json.admin)
      }
    };
  } catch (err) {
    return {
      kind: 'unreachable',
      message: err instanceof Error ? err.message : 'Network error'
    };
  }
}
