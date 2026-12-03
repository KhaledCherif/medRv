import { Injectable } from '@angular/core';
import { HttpClient, HttpErrorResponse, HttpHeaders } from '@angular/common/http';
import { Observable, delay, of, throwError } from 'rxjs';
import { AcceptedMessage, MagicLinkConsumeResponse, MagicLinkRequest, RegisterRequest, TokenResponse } from './auth-api.models';
import { environment } from '../../../environments/environment';

@Injectable({ providedIn: 'root' })
export class AuthService {
  readonly useMockData = environment.useMockAuth;
  private readonly mockMfaEnabled = new Set<string>();
  private mockChallengeUser?: TokenResponse;

  constructor(private readonly http: HttpClient) {}

  register(request: RegisterRequest): Observable<AcceptedMessage> {
    if (!this.useMockData) return this.http.post<AcceptedMessage>('/api/v1/auth/register', request);
    return of({ message: 'Si votre inscription peut être traitée, vous recevrez des instructions de vérification par e-mail.' }).pipe(delay(650));
  }

  verifyEmail(token: string): Observable<void> {
    if (!this.useMockData) return this.http.post<void>('/api/v1/auth/verify-email', { token });
    if (token !== 'demo-verification') return throwError(() => new HttpErrorResponse({ status: 400, error: { code: 'INVALID_TOKEN' } }));
    return of(undefined).pipe(delay(650));
  }

  resendVerification(email: string): Observable<AcceptedMessage> {
    if (!this.useMockData) return this.http.post<AcceptedMessage>('/api/v1/auth/verify-email/resend', { email });
    return of({ message: 'Si nécessaire, un e-mail de vérification vous sera envoyé.' }).pipe(delay(650));
  }

  requestMagicLink(request: MagicLinkRequest): Observable<AcceptedMessage> {
    if (!this.useMockData) return this.http.post<AcceptedMessage>('/api/v1/auth/magic-link', request);
    if (request.email.trim().toLowerCase() === 'unknown@example.test') {
      return throwError(() => new HttpErrorResponse({ status: 404, error: { code: 'ACCOUNT_NOT_FOUND', message: 'Account not found.' } })).pipe(delay(650));
    }
    return of({ message: 'Les instructions de connexion seront envoyées par e-mail.' }).pipe(delay(650));
  }

  consumeMagicLink(token: string): Observable<MagicLinkConsumeResponse> {
    if (!this.useMockData) return this.http.post<MagicLinkConsumeResponse>('/api/v1/auth/magic-link/consume', { token });
    if (token === 'demo-mfa') return of({ mfaRequired: true as const, challengeToken: 'demo-mfa-challenge', expiresIn: 300 }).pipe(delay(650));
    const user: TokenResponse = token === 'demo-doctor'
      ? { accessToken: 'mock-doctor-token', tokenType: 'Bearer', expiresIn: 900, userId: '00000000-0000-4000-8000-000000000004', roles: ['DOCTOR'] }
      : { accessToken: 'mock-access-token', tokenType: 'Bearer', expiresIn: 900, userId: '00000000-0000-4000-8000-000000000001', roles: ['PATIENT'] };
    if (this.mockMfaEnabled.has(user.userId)) { this.mockChallengeUser = user; return of({ mfaRequired: true as const, challengeToken: 'demo-settings-challenge', expiresIn: 300 }).pipe(delay(650)); }
    return of(user).pipe(delay(650));
  }

  verifyMfa(challengeToken: string, code: string): Observable<TokenResponse> {
    if (!this.useMockData) return this.http.post<TokenResponse>('/api/v1/auth/mfa/verify', { challengeToken, code });
    if (challengeToken === 'demo-settings-challenge' && code === '123456' && this.mockChallengeUser) { const user = this.mockChallengeUser; this.mockChallengeUser = undefined; return of(user).pipe(delay(400)); }
    if (challengeToken !== 'demo-mfa-challenge' || code !== '123456') return throwError(() => new HttpErrorResponse({ status: 401 })).pipe(delay(400));
    return of<TokenResponse>({ accessToken: 'mock-access-token', tokenType: 'Bearer', expiresIn: 900, userId: '00000000-0000-4000-8000-000000000001', roles: ['PATIENT'] }).pipe(delay(400));
  }

  logout(accessToken: string): Observable<void> {
    if (this.useMockData) return of(undefined).pipe(delay(200));
    return this.http.post<void>('/api/v1/auth/logout', {}, { headers: new HttpHeaders({ Authorization: `Bearer ${accessToken}` }) });
  }

  mfaStatus(session: Readonly<TokenResponse>): Observable<{ enabled: boolean }> {
    if (this.useMockData) return of({ enabled: this.mockMfaEnabled.has(session.userId) }).pipe(delay(300));
    return this.http.get<{ enabled: boolean }>('/api/v1/auth/mfa/status', { headers: new HttpHeaders({ Authorization: `Bearer ${session.accessToken}` }) });
  }

  setupMfa(session: Readonly<TokenResponse>): Observable<{ sharedSecret: string; provisioningUri: string }> {
    if (this.useMockData) return of({ sharedSecret: 'JBSWY3DPEHPK3PXP', provisioningUri: 'otpauth://totp/mediRdv:demo?secret=JBSWY3DPEHPK3PXP&issuer=mediRdv' }).pipe(delay(300));
    return this.http.post<{ sharedSecret: string; provisioningUri: string }>('/api/v1/auth/mfa/setup', {}, { headers: new HttpHeaders({ Authorization: `Bearer ${session.accessToken}` }) });
  }

  changeMfa(session: Readonly<TokenResponse>, action: 'enable' | 'disable', code: string): Observable<void> {
    if (!this.useMockData) return this.http.post<void>(`/api/v1/auth/mfa/${action}`, { code }, { headers: new HttpHeaders({ Authorization: `Bearer ${session.accessToken}` }) });
    if (code !== '123456') return throwError(() => new HttpErrorResponse({ status: 400 })).pipe(delay(300));
    if (action === 'enable') this.mockMfaEnabled.add(session.userId); else this.mockMfaEnabled.delete(session.userId);
    return of(undefined).pipe(delay(300));
  }
}
