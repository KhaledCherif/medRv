import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, delay, of } from 'rxjs';
import { AcceptedMessage, MagicLinkRequest, RegisterRequest } from './auth-api.models';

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
}
