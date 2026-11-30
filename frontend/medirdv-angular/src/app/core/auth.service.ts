import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, delay, of } from 'rxjs';
import { AcceptedMessage, RegisterRequest } from './auth-api.models';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly useMockData = true;

  constructor(private readonly http: HttpClient) {}

  register(request: RegisterRequest): Observable<AcceptedMessage> {
    if (!this.useMockData) return this.http.post<AcceptedMessage>('/api/v1/auth/register', request);
    return of({ message: 'Si votre inscription peut être traitée, vous recevrez des instructions de vérification par e-mail.' }).pipe(delay(650));
  }
}
