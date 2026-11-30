import { Injectable } from '@angular/core';
import { Observable, delay, of } from 'rxjs';
import { Appointment } from './appointment-api.models';
import { AppointmentService } from './appointment.service';

@Injectable({ providedIn: 'root' })
export class DoctorDashboardService {
  private readonly useMockData = true;

  constructor(private readonly appointments: AppointmentService) {}

  listAppointments(accessToken: string): Observable<Appointment[]> {
    if (!this.useMockData) return this.appointments.listAllFromApi(accessToken);
    const now = Date.now();
    const doctorId = '2fe49d6e-42bd-451b-aad0-4f9042e5c1f0';
    return of<Appointment[]>([
      { appointmentId: 'da000000-0000-4000-8000-000000000001', patientId: '00000000-0000-4000-8000-000000000001', doctorId, slotId: 'db000000-0000-4000-8000-000000000001', startAt: new Date(now + 2 * 86400000).toISOString(), requestedAt: new Date(now - 86400000).toISOString(), status: 'PENDING_CONFIRMATION' },
      { appointmentId: 'da000000-0000-4000-8000-000000000002', patientId: '00000000-0000-4000-8000-000000000002', doctorId, slotId: 'db000000-0000-4000-8000-000000000002', startAt: new Date(now + 4 * 86400000).toISOString(), requestedAt: new Date(now - 2 * 86400000).toISOString(), status: 'PENDING_CONFIRMATION' },
      { appointmentId: 'da000000-0000-4000-8000-000000000003', patientId: '00000000-0000-4000-8000-000000000003', doctorId, slotId: 'db000000-0000-4000-8000-000000000003', startAt: new Date(now + 86400000).toISOString(), requestedAt: new Date(now - 4 * 86400000).toISOString(), status: 'CONFIRMED' }
    ]).pipe(delay(400));
  }
}
