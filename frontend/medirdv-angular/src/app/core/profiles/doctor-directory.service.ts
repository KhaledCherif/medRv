import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, delay, map, of } from 'rxjs';
import { DoctorProfile, DoctorSearchPage, DoctorSearchQuery, DoctorSummary, SpecialtyRef } from './profile-api.models';
import { environment } from '../../../environments/environment';

@Injectable({ providedIn: 'root' })
export class DoctorDirectoryService {
  private readonly useMockData = environment.useMockProfile;

  private readonly specialties: SpecialtyRef[] = [
    { specialtyId: '4d4ab929-2358-44e2-8e06-7d57c8220a16', name: 'Médecine générale' },
    { specialtyId: 'd4b81482-33f2-4ba8-a9ed-7b0b8de7a182', name: 'Cardiologie' },
    { specialtyId: '781a661f-517c-4843-9f95-972a31d9e7b8', name: 'Pédiatrie' },
    { specialtyId: '9a151c80-98a9-4bb2-a9ed-e15a1d5c829a', name: 'Dermatologie' }
  ];

  private readonly doctors: DoctorSummary[] = [
    { doctorId: '2fe49d6e-42bd-451b-aad0-4f9042e5c1f0', displayName: 'Dr Amel Ben Ali', specialties: [this.specialties[0]], bio: 'Consultations de médecine générale pour adultes et familles.', timezone: 'Africa/Tunis' },
    { doctorId: 'b92d1d78-6527-4b14-a1b9-f7f7a86b7d72', displayName: 'Dr Sami Trabelsi', specialties: [this.specialties[1]], bio: 'Accompagnement et suivi cardiovasculaire.', timezone: 'Africa/Tunis' },
    { doctorId: '46c8968b-1968-4dc7-b7e7-10a57acff4ed', displayName: 'Dr Leila Mansouri', specialties: [this.specialties[2]], bio: 'Soins et suivi de santé des enfants.', timezone: 'Africa/Tunis' }
  ];

  constructor(private readonly http: HttpClient) {}

  listSpecialties(): Observable<SpecialtyRef[]> {
    return this.useMockData ? of(this.specialties).pipe(delay(250)) : this.http.get<SpecialtyRef[]>('/api/v1/specialties');
  }

  searchDoctors(query: DoctorSearchQuery): Observable<DoctorSearchPage> {
    if (!this.useMockData) {
      let params = new HttpParams().set('page', query.page).set('size', query.size);
      if (query.q) params = params.set('q', query.q);
      if (query.specialtyId) params = params.set('specialtyId', query.specialtyId);
      return this.http.get<DoctorSearchPage>('/api/v1/doctors', { params });
    }

    return of(this.doctors).pipe(
      delay(400),
      map(doctors => {
        const text = query.q?.trim().toLocaleLowerCase() ?? '';
        const filtered = doctors.filter(doctor =>
          (!query.specialtyId || doctor.specialties.some(specialty => specialty.specialtyId === query.specialtyId)) &&
          (!text || `${doctor.displayName} ${doctor.specialties.map(specialty => specialty.name).join(' ')} ${doctor.bio ?? ''}`.toLocaleLowerCase().includes(text))
        );
        const start = query.page * query.size;
        return { items: filtered.slice(start, start + query.size), page: query.page, size: query.size, totalItems: filtered.length };
      })
    );
  }

  getDoctor(doctorId: string): Observable<DoctorProfile> {
    if (!this.useMockData) return this.http.get<DoctorProfile>(`/api/v1/doctors/${doctorId}`);
    const doctor = this.doctors.find(item => item.doctorId === doctorId);
    if (!doctor) throw new Error('Doctor not found');
    return of(doctor).pipe(delay(300));
  }
}
