import { Injectable } from '@angular/core';
import { environment } from '../../../environments/environment';
import { HttpClient, HttpErrorResponse, HttpHeaders } from '@angular/common/http';
import { Observable, delay, of, switchMap, throwError } from 'rxjs';
import { Appointment } from './appointment-api.models';
import { AppointmentService } from './appointment.service';

@Injectable({ providedIn: 'root' })
export class DoctorDashboardService {
  private readonly useMockData = environment.useMockAppointment;

  private mockAppointments?: Appointment[];
  private readonly mockDecisions = new Map<string, { id: string; action: string; result: Appointment }>();
  private readonly mockCompletions = new Map<string, { id: string; result: Appointment }>();
  private readonly mockCancellations = new Map<string, { id: string; result: Appointment }>();

  constructor(private readonly appointments: AppointmentService, private readonly http: HttpClient) {}

  listAppointments(accessToken: string): Observable<Appointment[]> {
    if (!this.useMockData) return this.appointments.listAllFromApi(accessToken);
    const now = Date.now();
    const doctorId = '2fe49d6e-42bd-451b-aad0-4f9042e5c1f0';
    this.mockAppointments ??= [
      { appointmentId: 'da000000-0000-4000-8000-000000000001', patientId: '00000000-0000-4000-8000-000000000001', doctorId, slotId: 'db000000-0000-4000-8000-000000000001', startAt: new Date(now + 2 * 86400000).toISOString(), requestedAt: new Date(now - 86400000).toISOString(), status: 'PENDING_CONFIRMATION' },
      { appointmentId: 'da000000-0000-4000-8000-000000000002', patientId: '00000000-0000-4000-8000-000000000002', doctorId, slotId: 'db000000-0000-4000-8000-000000000002', startAt: new Date(now + 4 * 86400000).toISOString(), requestedAt: new Date(now - 2 * 86400000).toISOString(), status: 'PENDING_CONFIRMATION' },
      { appointmentId: 'da000000-0000-4000-8000-000000000003', patientId: '00000000-0000-4000-8000-000000000003', doctorId, slotId: 'db000000-0000-4000-8000-000000000003', startAt: new Date(now + 86400000).toISOString(), requestedAt: new Date(now - 4 * 86400000).toISOString(), status: 'CONFIRMED' },
      { appointmentId: 'da000000-0000-4000-8000-000000000004', patientId: '00000000-0000-4000-8000-000000000004', doctorId, slotId: 'db000000-0000-4000-8000-000000000004', startAt: new Date(now - 86400000).toISOString(), requestedAt: new Date(now - 7 * 86400000).toISOString(), status: 'CONFIRMED' }
    ];
    return of(this.mockAppointments.map(item => ({ ...item }))).pipe(delay(400));
  }

  complete(id: string, key: string, token: string): Observable<Appointment> {
    if (!this.useMockData) return this.http.post<Appointment>(`/api/v1/appointments/${encodeURIComponent(id)}/complete`, {}, {
      headers: new HttpHeaders({ Authorization: `Bearer ${token}`, 'Idempotency-Key': key })
    });
    const prior = this.mockCompletions.get(key);
    if (prior) return prior.id === id ? of({ ...prior.result }) : throwError(() => new HttpErrorResponse({ status: 409 }));
    const appointment = this.mockAppointments?.find(item => item.appointmentId === id);
    if (!appointment || appointment.status !== 'CONFIRMED' || Date.parse(appointment.startAt) > Date.now()) return throwError(() => new HttpErrorResponse({ status: 409 }));
    appointment.status = 'COMPLETED';
    appointment.completedAt = new Date().toISOString();
    this.mockCompletions.set(key, { id, result: { ...appointment } });
    return of({ ...appointment }).pipe(delay(400));
  }

  cancel(id: string, key: string, token: string): Observable<Appointment> {
    if (!this.useMockData) return this.http.post<Appointment>(`/api/v1/appointments/${encodeURIComponent(id)}/cancel`, {}, { headers: new HttpHeaders({ Authorization: `Bearer ${token}`, 'Idempotency-Key': key }) });
    const prior = this.mockCancellations.get(key);
    if (prior) return prior.id === id ? of({ ...prior.result }) : throwError(() => new HttpErrorResponse({ status: 409 }));
    const appointment = this.mockAppointments?.find(item => item.appointmentId === id);
    if (!appointment || appointment.status !== 'CONFIRMED') return throwError(() => new HttpErrorResponse({ status: 409 }));
    appointment.status = 'CANCELLED_BY_DOCTOR'; appointment.cancelledAt = new Date().toISOString();
    this.mockCancellations.set(key, { id, result: { ...appointment } });
    return of({ ...appointment }).pipe(delay(400));
  }

  getAppointment(id: string, accessToken: string): Observable<Appointment> {
    if (!this.useMockData) return this.http.get<Appointment>(`/api/v1/appointments/${encodeURIComponent(id)}`, {
      headers: new HttpHeaders({ Authorization: `Bearer ${accessToken}` })
    });
    return this.listAppointments(accessToken).pipe(switchMap(items => {
      const appointment = items.find(item => item.appointmentId === id);
      return appointment ? of(appointment) : throwError(() => new HttpErrorResponse({ status: 404 }));
    }));
  }

  getPatientName(id: string, accessToken: string): Observable<{ appointmentId: string; displayName: string; phone?: string }> {
    if (!this.useMockData) return this.http.get<{ appointmentId: string; displayName: string; phone?: string }>(`/api/v1/appointments/${encodeURIComponent(id)}/patient-name`, { headers: new HttpHeaders({ Authorization: `Bearer ${accessToken}` }) });
    return this.getAppointment(id, accessToken).pipe(switchMap(appointment => of({ appointmentId: appointment.appointmentId, displayName: 'Patient démo' })));
  }

  decide(id: string, action: 'confirm' | 'decline', reason: string, key: string, token: string): Observable<Appointment> {
    if (!this.useMockData) return this.http.post<Appointment>(`/api/v1/appointments/${encodeURIComponent(id)}/${action}`, action === 'decline' && reason ? { reason } : {}, {
      headers: new HttpHeaders({ Authorization: `Bearer ${token}`, 'Idempotency-Key': key })
    });
    const prior = this.mockDecisions.get(key);
    if (prior) return prior.id === id && prior.action === action ? of({ ...prior.result }) : throwError(() => new HttpErrorResponse({ status: 409 }));
    const appointment = this.mockAppointments?.find(item => item.appointmentId === id);
    if (!appointment || appointment.status !== 'PENDING_CONFIRMATION') return throwError(() => new HttpErrorResponse({ status: 409 }));
    appointment.status = action === 'confirm' ? 'CONFIRMED' : 'DECLINED';
    if (action === 'confirm') appointment.confirmedAt = new Date().toISOString();
    this.mockDecisions.set(key, { id, action, result: { ...appointment } });
    return of({ ...appointment }).pipe(delay(400));
  }
}
