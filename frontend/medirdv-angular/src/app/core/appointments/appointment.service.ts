import { HttpClient, HttpErrorResponse, HttpHeaders, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { environment } from '../../../environments/environment';
import { Observable, delay, expand, map, of, reduce, switchMap, throwError, EMPTY } from 'rxjs';
import { Appointment, AppointmentPage, AppointmentStatus, BookingRequest } from './appointment-api.models';
import { AvailableSlot } from '../scheduling/scheduling-api.models';

@Injectable({ providedIn: 'root' })
export class AppointmentService {
  private readonly useMockData = environment.useMockAppointment;
  private readonly mockCancelled = new Map<string, Appointment>();
  private readonly mockCancellationKeys = new Map<string, Appointment>();

  constructor(private readonly http: HttpClient) {}

  cancelAppointment(appointmentId: string, key: string, accessToken: string): Observable<Appointment> {
    if (!this.useMockData) return this.http.post<Appointment>(`/api/v1/appointments/${encodeURIComponent(appointmentId)}/cancel`, {}, {
      headers: new HttpHeaders({ Authorization: `Bearer ${accessToken}`, 'Idempotency-Key': key })
    });
    const previous = this.mockCancellationKeys.get(key);
    if (previous) return previous.appointmentId === appointmentId ? of(previous) : throwError(() => new HttpErrorResponse({ status: 409 }));
    return this.getAppointment(appointmentId, accessToken).pipe(switchMap(appointment => {
      if (appointment.status === 'PENDING_CONFIRMATION') return throwError(() => new HttpErrorResponse({ status: 503 }));
      if (appointment.status !== 'CONFIRMED' || Date.parse(appointment.startAt) - Date.now() < 24 * 60 * 60 * 1000) return throwError(() => new HttpErrorResponse({ status: 409 }));
      const cancelled: Appointment = { ...appointment, status: 'CANCELLED_BY_PATIENT', cancelledAt: new Date().toISOString() };
      this.mockCancelled.set(appointmentId, cancelled);
      this.mockCancellationKeys.set(key, cancelled);
      return of(cancelled);
    }));
  }

  getAppointment(appointmentId: string, accessToken: string): Observable<Appointment> {
    if (!this.useMockData) return this.http.get<Appointment>(`/api/v1/appointments/${encodeURIComponent(appointmentId)}`, {
      headers: new HttpHeaders({ Authorization: `Bearer ${accessToken}` })
    });
    return this.listAll(accessToken).pipe(switchMap(items => {
      const appointment = items.find(item => item.appointmentId === appointmentId);
      return appointment ? of(appointment) : throwError(() => new HttpErrorResponse({ status: 404 }));
    }));
  }

  listPage(accessToken: string, page: number, size: number, status?: AppointmentStatus): Observable<AppointmentPage> {
    if (this.useMockData) return this.listAll(accessToken).pipe(map(items => {
      const filtered = status ? items.filter(item => item.status === status) : items;
      return { items: filtered.slice(page * size, (page + 1) * size), page, size, totalItems: filtered.length };
    }));
    let params = new HttpParams().set('page', page).set('size', size);
    if (status) params = params.set('status', status);
    return this.http.get<AppointmentPage>('/api/v1/appointments/me', { headers: new HttpHeaders({ Authorization: `Bearer ${accessToken}` }), params });
  }

  requestBooking(request: BookingRequest, key: string, accessToken: string, mockContext: { slot: AvailableSlot; patientId: string }): Observable<Appointment> {
    if (!this.useMockData) return this.http.post<Appointment>('/api/v1/appointments', request, {
      headers: new HttpHeaders({ Authorization: `Bearer ${accessToken}`, 'Idempotency-Key': key })
    });
    return of<Appointment>({
      appointmentId: 'aa000000-0000-4000-8000-000000000003',
      patientId: mockContext.patientId, doctorId: request.doctorId, slotId: request.slotId,
      eligibilityCheckId: request.eligibilityCheckId, proceedDespiteOutcome: request.proceedDespiteOutcome,
      startAt: mockContext.slot.startAt, requestedAt: new Date().toISOString(), status: 'PENDING_CONFIRMATION'
    }).pipe(delay(500));
  }

  listAll(accessToken: string): Observable<Appointment[]> {
    if (this.useMockData) {
      const now = Date.now();
      return of<Appointment[]>([
        { appointmentId: 'aa000000-0000-4000-8000-000000000001', patientId: '00000000-0000-4000-8000-000000000001', doctorId: '2fe49d6e-42bd-451b-aad0-4f9042e5c1f0', slotId: 'bb000000-0000-4000-8000-000000000001', startAt: new Date(now + 7 * 86400000).toISOString(), requestedAt: new Date(now - 86400000).toISOString(), status: 'PENDING_CONFIRMATION' },
        { appointmentId: 'aa000000-0000-4000-8000-000000000002', patientId: '00000000-0000-4000-8000-000000000001', doctorId: 'b92d1d78-6527-4b14-a1b9-f7f7a86b7d72', slotId: 'bb000000-0000-4000-8000-000000000002', startAt: new Date(now - 14 * 86400000).toISOString(), requestedAt: new Date(now - 20 * 86400000).toISOString(), status: 'COMPLETED' },
        { appointmentId: 'aa000000-0000-4000-8000-000000000004', patientId: '00000000-0000-4000-8000-000000000001', doctorId: 'b92d1d78-6527-4b14-a1b9-f7f7a86b7d72', slotId: 'bb000000-0000-4000-8000-000000000004', startAt: new Date(now + 10 * 86400000).toISOString(), requestedAt: new Date(now - 86400000).toISOString(), status: 'CONFIRMED' }
      ]).pipe(map(items => items.map(item => this.mockCancelled.get(item.appointmentId) ?? item)), delay(400));
    }
    return this.listAllFromApi(accessToken);
  }

  listAllFromApi(accessToken: string): Observable<Appointment[]> {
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
