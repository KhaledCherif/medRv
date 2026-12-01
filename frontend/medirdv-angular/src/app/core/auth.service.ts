import { Injectable } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Observable, delay, of, throwError } from 'rxjs';
import { AcceptedMessage, MagicLinkConsumeResponse, MagicLinkRequest, RegisterRequest, TokenResponse } from './auth-api.models';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly useMockData = true;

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
    if (token === 'demo-doctor') return of({ accessToken: 'mock-doctor-token', tokenType: 'Bearer' as const, expiresIn: 900, userId: '00000000-0000-4000-8000-000000000004', roles: ['DOCTOR' as const] }).pipe(delay(650));
    return of({ accessToken: 'mock-access-token', tokenType: 'Bearer' as const, expiresIn: 900, userId: '00000000-0000-4000-8000-000000000001', roles: ['PATIENT' as const] }).pipe(delay(650));
  }

  verifyMfa(challengeToken: string, code: string): Observable<TokenResponse> {
    if (!this.useMockData) return this.http.post<TokenResponse>('/api/v1/auth/mfa/verify', { challengeToken, code });
    if (challengeToken !== 'demo-mfa-challenge' || code !== '123456') return throwError(() => new HttpErrorResponse({ status: 401 })).pipe(delay(400));
    return of<TokenResponse>({ accessToken: 'mock-access-token', tokenType: 'Bearer', expiresIn: 900, userId: '00000000-0000-4000-8000-000000000001', roles: ['PATIENT'] }).pipe(delay(400));
  }
}
