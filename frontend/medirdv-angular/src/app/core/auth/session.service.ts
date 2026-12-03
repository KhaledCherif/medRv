import { Injectable } from '@angular/core';
import { TokenResponse } from './auth-api.models';

const SESSION_KEY = 'medirdv-auth-session';
type StoredSession = { token: TokenResponse; expiresAt: number };

@Injectable({ providedIn: 'root' })
export class SessionService {
  private session?: StoredSession;

  constructor() {
    try {
      const raw = sessionStorage.getItem(SESSION_KEY);
      if (!raw) return;
      const saved = JSON.parse(raw) as StoredSession;
      if (saved && Number.isFinite(saved.expiresAt) && saved.expiresAt > Date.now() &&
          typeof saved.token?.accessToken === 'string' && saved.token.accessToken.length > 0 &&
          saved.token.tokenType === 'Bearer' && typeof saved.token.userId === 'string' &&
          Array.isArray(saved.token.roles) && saved.token.roles.every(role => ['PATIENT', 'DOCTOR', 'ADMIN'].includes(role))) {
        this.session = saved;
      } else sessionStorage.removeItem(SESSION_KEY);
    } catch {
      try { sessionStorage.removeItem(SESSION_KEY); } catch { /* Storage unavailable. */ }
    }
  }

  start(response: TokenResponse): void {
    this.session = { token: response, expiresAt: Date.now() + response.expiresIn * 1000 };
    try { sessionStorage.setItem(SESSION_KEY, JSON.stringify(this.session)); } catch { /* Keep the in-memory session. */ }
  }

  get current(): Readonly<TokenResponse> | undefined {
    if (this.session && this.session.expiresAt <= Date.now()) this.clear();
    return this.session?.token;
  }

  clear(): void {
    this.session = undefined;
    try { sessionStorage.removeItem(SESSION_KEY); } catch { /* Storage unavailable. */ }
  }
}
