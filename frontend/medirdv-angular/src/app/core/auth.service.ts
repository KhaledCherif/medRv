import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, delay, of } from 'rxjs';
import { AcceptedMessage, MagicLinkConsumeResponse, MagicLinkRequest, RegisterRequest } from './auth-api.models';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly useMockData = true;

  constructor(private readonly http: HttpClient) {}

  register(request: RegisterRequest): Observable<AcceptedMessage> {
    if (!this.useMockData) return this.http.post<AcceptedMessage>('/api/v1/auth/register', request);
    return of({ message: 'Si votre inscription peut être traitée, vous recevrez des instructions de vérification par e-mail.' }).pipe(delay(650));
  }

  requestMagicLink(request: MagicLinkRequest): Observable<AcceptedMessage> {
    if (!this.useMockData) return this.http.post<AcceptedMessage>('/api/v1/auth/magic-link', request);
    return of({ message: 'Si un compte peut recevoir ce lien, des instructions de connexion seront envoyées par e-mail.' }).pipe(delay(650));
  }

  consumeMagicLink(token: string): Observable<MagicLinkConsumeResponse> {
    if (!this.useMockData) return this.http.post<MagicLinkConsumeResponse>('/api/v1/auth/magic-link/consume', { token });
    return of({ accessToken: 'mock-access-token', tokenType: 'Bearer' as const, expiresIn: 900, userId: '00000000-0000-4000-8000-000000000001', roles: ['PATIENT' as const] }).pipe(delay(650));
  }
}
