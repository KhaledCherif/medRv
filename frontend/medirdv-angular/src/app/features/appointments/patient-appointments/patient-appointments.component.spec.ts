import { HttpErrorResponse } from '@angular/common/http';
import { of, Subject, throwError } from 'rxjs';
import { AppointmentPage } from '../../../core/appointments/appointment-api.models';
import { AppointmentService } from '../../../core/appointments/appointment.service';
import { DoctorDirectoryService } from '../../../core/profiles/doctor-directory.service';
import { SessionService } from '../../../core/auth/session.service';
import { PatientAppointmentsComponent } from './patient-appointments.component';

describe('PatientAppointmentsComponent', () => {
  let component: PatientAppointmentsComponent;
  let appointments: jasmine.SpyObj<AppointmentService>;
  let directory: jasmine.SpyObj<DoctorDirectoryService>;
  let session: SessionService;
  const page = (number: number, totalItems = 6): AppointmentPage => ({ page: number, size: 5, totalItems, items: [{ appointmentId: 'appointment', patientId: 'patient', doctorId: 'doctor', slotId: 'slot', startAt: '2030-01-01T10:00:00Z', requestedAt: '2029-01-01T10:00:00Z', status: 'PENDING_CONFIRMATION' }] });

  beforeEach(() => {
    session = new SessionService();
    session.start({ accessToken: 'test', tokenType: 'Bearer', expiresIn: 900, userId: 'patient', roles: ['PATIENT'] });
    appointments = jasmine.createSpyObj<AppointmentService>('AppointmentService', ['listPage']);
    directory = jasmine.createSpyObj<DoctorDirectoryService>('DoctorDirectoryService', ['getDoctor']);
    appointments.listPage.and.returnValue(of(page(0)));
    directory.getDoctor.and.returnValue(of({ doctorId: 'doctor', displayName: 'Dr Exemple', specialties: [] }));
    component = new PatientAppointmentsComponent(appointments, directory, session);
  });

  it('requests the next page and resets to page zero when filtering', () => {
    component.load();
    component.changePage(1);
    expect(appointments.listPage).toHaveBeenCalledWith('test', 1, 5, undefined);
    component.filter('CONFIRMED');
    expect(appointments.listPage).toHaveBeenCalledWith('test', 0, 5, 'CONFIRMED');
  });

  it('keeps appointments visible if a doctor profile is unavailable', () => {
    directory.getDoctor.and.returnValue(throwError(() => new Error('unavailable')));
    component.load();
    expect(component.state).toBe('ready');
    expect(component.result?.items.length).toBe(1);
  });

  it('clears the session after an unauthorized response', () => {
    appointments.listPage.and.returnValue(throwError(() => new HttpErrorResponse({ status: 401 })));
    component.load();
    expect(component.state).toBe('signed-out');
    expect(session.current).toBeUndefined();
  });

  it('ignores a stale page when the status changes', () => {
    const oldPage = new Subject<AppointmentPage>();
    const newPage = new Subject<AppointmentPage>();
    appointments.listPage.and.returnValues(oldPage, newPage);
    component.load();
    component.filter('CONFIRMED');
    newPage.next(page(0, 1));
    oldPage.next(page(1, 6));
    expect(component.result?.totalItems).toBe(1);
  });
});
