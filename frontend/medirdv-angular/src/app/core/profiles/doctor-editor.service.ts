import { HttpClient, HttpErrorResponse, HttpHeaders } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable, of, throwError } from 'rxjs';
import { TokenResponse } from '../auth/auth-api.models';
import { DoctorDirectoryService } from './doctor-directory.service';
import { DoctorProfile, DoctorProfileInput, SpecialtyRef } from './profile-api.models';
import { environment } from '../../../environments/environment';

@Injectable({ providedIn: 'root' })
export class DoctorEditorService {
  private readonly useMockData = environment.useMockProfile;
  private readonly profiles = new Map<string, DoctorProfile>();
  private readonly url = '/api/v1/doctors/me';

  constructor(private readonly http: HttpClient, private readonly directory: DoctorDirectoryService) {}

  get(session: Readonly<TokenResponse>): Observable<DoctorProfile> {
    if (!this.useMockData) return this.http.get<DoctorProfile>(this.url, this.options(session));
    const profile = this.profiles.get(session.userId);
    return profile ? of({ ...profile, specialties: [...profile.specialties] }) : throwError(() => new HttpErrorResponse({ status: 404 }));
  }

  specialties(): Observable<SpecialtyRef[]> {
    return this.useMockData ? this.directory.listSpecialties() : this.http.get<SpecialtyRef[]>('/api/v1/specialties');
  }

  save(session: Readonly<TokenResponse>, input: DoctorProfileInput, catalog: SpecialtyRef[]): Observable<DoctorProfile> {
    if (!this.useMockData) return this.http.put<DoctorProfile>(this.url, input, this.options(session));
    const existing = this.profiles.get(session.userId);
    const specialties = input.specialtyIds === undefined ? (existing?.specialties ?? []) : input.specialtyIds.map(id => catalog.find(item => item.specialtyId === id)).filter((item): item is SpecialtyRef => !!item);
    const profile: DoctorProfile = {
      doctorId: existing?.doctorId ?? '2fe49d6e-42bd-451b-aad0-4f9042e5c1f0',
      displayName: input.displayName, bio: input.bio ?? existing?.bio, phone: input.phone ?? existing?.phone,
      specialties, timezone: input.timezone ?? existing?.timezone
    };
    this.profiles.set(session.userId, profile);
    return of({ ...profile, specialties: [...profile.specialties] });
  }

  private options(session: Readonly<TokenResponse>): { headers: HttpHeaders } {
    return { headers: new HttpHeaders({ Authorization: `Bearer ${session.accessToken}` }) };
  }
}
