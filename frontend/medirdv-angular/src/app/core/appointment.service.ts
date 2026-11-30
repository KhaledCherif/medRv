import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable, delay, expand, of, reduce, EMPTY } from 'rxjs';
import { Appointment, AppointmentPage } from './appointment-api.models';

@Injectable({ providedIn: 'root' })
export class AppointmentService {
  private readonly useMockData = true;

  constructor(private readonly http: HttpClient) {}

  listAll(accessToken: string): Observable<Appointment[]> {
    if (this.useMockData) {
      const now = Date.now();
      return of<Appointment[]>([
        { appointmentId: 'aa000000-0000-4000-8000-000000000001', patientId: '00000000-0000-4000-8000-000000000001', doctorId: '2fe49d6e-42bd-451b-aad0-4f9042e5c1f0', slotId: 'bb000000-0000-4000-8000-000000000001', startAt: new Date(now + 7 * 86400000).toISOString(), requestedAt: new Date(now - 86400000).toISOString(), status: 'PENDING_CONFIRMATION' },
        { appointmentId: 'aa000000-0000-4000-8000-000000000002', patientId: '00000000-0000-4000-8000-000000000001', doctorId: 'b92d1d78-6527-4b14-a1b9-f7f7a86b7d72', slotId: 'bb000000-0000-4000-8000-000000000002', startAt: new Date(now - 14 * 86400000).toISOString(), requestedAt: new Date(now - 20 * 86400000).toISOString(), status: 'COMPLETED' }
      ]).pipe(delay(400));
    }
    const getPage = (page: number) => this.http.get<AppointmentPage>('/api/v1/appointments/me', {
      headers: new HttpHeaders({ Authorization: `Bearer ${accessToken}` }),
      params: new HttpParams().set('page', page).set('size', 100)
    });
    return getPage(0).pipe(
      expand(page => page.items.length > 0 && (page.page + 1) * page.size < page.totalItems ? getPage(page.page + 1) : EMPTY),
      reduce((items, page) => items.concat(page.items), [] as Appointment[])
    );
  }
}
