import { HttpErrorResponse } from '@angular/common/http';
import { of, throwError } from 'rxjs';
import { Appointment } from '../../../core/appointments/appointment-api.models';
import { DoctorDashboardService } from '../../../core/appointments/doctor-dashboard.service';
import { SessionService } from '../../../core/auth/session.service';
import { DoctorAppointmentsComponent } from './doctor-appointments.component';

describe('DoctorAppointmentsComponent', () => {
  it('separates upcoming from past appointments for doctors', () => {
    const service = jasmine.createSpyObj<DoctorDashboardService>('DoctorDashboardService', ['listAppointments']);
    const session = new SessionService(), component = new DoctorAppointmentsComponent(service, session);
    component.load(); expect(component.state).toBe('signed-out');
    session.start({ accessToken: 't', tokenType: 'Bearer', expiresIn: 900, userId: 'd', roles: ['DOCTOR'] });
    const item = (id: string, offset: number): Appointment => ({ appointmentId: id, patientId: 'p', doctorId: 'd', slotId: 's', status: 'CONFIRMED', startAt: new Date(Date.now() + offset).toISOString(), requestedAt: new Date().toISOString() });
    service.listAppointments.and.returnValue(of([item('future', 86400000), item('past', -86400000)])); component.load();
    expect(component.visible[0].appointmentId).toBe('future'); component.select('past'); expect(component.visible[0].appointmentId).toBe('past');
  });

  it('asks a doctor without a profile to complete it instead of refusing access', () => {
    const service = jasmine.createSpyObj<DoctorDashboardService>('DoctorDashboardService', ['listAppointments']);
    const session = new SessionService(), component = new DoctorAppointmentsComponent(service, session);
    session.start({ accessToken: 'doctor', tokenType: 'Bearer', expiresIn: 900, userId: 'doctor', roles: ['DOCTOR'] });
    service.listAppointments.and.returnValue(throwError(() => new HttpErrorResponse({ status: 403, error: { code: 'PROFILE_REQUIRED', message: 'Complete your doctor profile first.' } })));
    component.load();
    expect(component.state).toBe('profile-required');
    session.clear();
  });
});
