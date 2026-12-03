import { HttpClient, HttpErrorResponse, HttpHeaders } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable, of, throwError } from 'rxjs';
import { TokenResponse } from '../auth/auth-api.models';
import { PatientProfile, PatientProfileInput, PatientProfilePatch } from './profile-api.models';
import { environment } from '../../../environments/environment';

@Injectable({ providedIn: 'root' })
export class PatientProfileService {
  private readonly useMockData = environment.useMockProfile;
  private readonly profiles = new Map<string, PatientProfile>();
  private readonly url = '/api/v1/patients/me';

  constructor(private readonly http: HttpClient) {}

  get(session: Readonly<TokenResponse>): Observable<PatientProfile> {
    if (!this.useMockData) return this.http.get<PatientProfile>(this.url, this.options(session));
    const profile = this.profiles.get(session.userId);
    return profile ? of({ ...profile }) : this.failure(404, 'PROFILE_NOT_FOUND');
  }

  create(session: Readonly<TokenResponse>, input: PatientProfileInput): Observable<PatientProfile> {
    if (!this.useMockData) return this.http.put<PatientProfile>(this.url, input, this.options(session));
    return this.saveMock(session, input);
  }

  update(session: Readonly<TokenResponse>, input: PatientProfilePatch): Observable<PatientProfile> {
    if (!this.useMockData) return this.http.patch<PatientProfile>(this.url, input, this.options(session));
    if (!this.profiles.has(session.userId)) return this.failure(404, 'PROFILE_NOT_FOUND');
    return this.saveMock(session, input);
  }

  private saveMock(session: Readonly<TokenResponse>, input: PatientProfilePatch): Observable<PatientProfile> {
    if (input.insuranceNumber === 'DEMO-INACTIVE') return this.failure(422, 'MEMBERSHIP_INACTIVE');
    if (input.insuranceNumber === 'DEMO-UNKNOWN') return this.failure(422, 'MEMBERSHIP_NOT_FOUND');
    if (input.insuranceNumber === 'DEMO-UNAVAILABLE') return this.failure(503, 'SERVICE_UNAVAILABLE');
    if (input.insuranceNumber && !['DEMO-ACTIVE', 'DEMO-SECOND'].includes(input.insuranceNumber)) return this.failure(422, 'MEMBERSHIP_NOT_FOUND');
    if (input.insuranceNumber && [...this.profiles.entries()].some(([id, profile]) => id !== session.userId && profile.insuranceNumber === input.insuranceNumber)) return this.failure(409, 'INSURANCE_NUMBER_IN_USE');
    const previous = this.profiles.get(session.userId);
    const profile: PatientProfile = {
      patientId: session.userId,
      firstName: input.firstName ?? previous?.firstName ?? '',
      lastName: input.lastName ?? previous?.lastName ?? '',
      phone: input.phone ?? previous?.phone,
      insuranceNumber: input.insuranceNumber ?? previous?.insuranceNumber
    };
    this.profiles.set(session.userId, profile);
    return of({ ...profile });
  }

  private options(session: Readonly<TokenResponse>): { headers: HttpHeaders } {
    return { headers: new HttpHeaders({ Authorization: `Bearer ${session.accessToken}` }) };
  }

  private failure(status: number, code: string): Observable<never> {
    return throwError(() => new HttpErrorResponse({ status, error: { code } }));
  }
}
