import { HttpErrorResponse } from '@angular/common/http';
import { ActivatedRoute, convertToParamMap } from '@angular/router';
import { BehaviorSubject, of, Subject, throwError } from 'rxjs';
import { Appointment } from '../../../core/appointments/appointment-api.models';
import { AppointmentService } from '../../../core/appointments/appointment.service';
import { DoctorDirectoryService } from '../../../core/profiles/doctor-directory.service';
import { SessionService } from '../../../core/auth/session.service';
import { AppointmentDetailComponent } from './appointment-detail.component';
import { CancellationContextService } from '../../../core/appointments/cancellation-context.service';

describe('AppointmentDetailComponent', () => {
  let component: AppointmentDetailComponent;
  let appointments: jasmine.SpyObj<AppointmentService>;
  let directory: jasmine.SpyObj<DoctorDirectoryService>;
  let session: SessionService;
  const appointment: Appointment = { appointmentId: 'appointment', patientId: 'patient', doctorId: 'doctor', slotId: 'slot', startAt: '2030-01-01T10:00:00Z', requestedAt: '2029-01-01T10:00:00Z', status: 'PENDING_CONFIRMATION' };

  beforeEach(() => {
    const params = convertToParamMap({ appointmentId: 'appointment' });
    const route = { snapshot: { paramMap: params }, paramMap: new BehaviorSubject(params) } as unknown as ActivatedRoute;
    appointments = jasmine.createSpyObj<AppointmentService>('AppointmentService', ['getAppointment', 'cancelAppointment']);
    directory = jasmine.createSpyObj<DoctorDirectoryService>('DoctorDirectoryService', ['getDoctor']);
    appointments.getAppointment.and.returnValue(of(appointment));
    directory.getDoctor.and.returnValue(of({ doctorId: 'doctor', displayName: 'Dr Exemple', specialties: [] }));
    session = new SessionService();
    session.start({ accessToken: 'test', tokenType: 'Bearer', expiresIn: 900, userId: 'patient', roles: ['PATIENT'] });
    component = new AppointmentDetailComponent(route, appointments, directory, session, new CancellationContextService());
  });

  it('shows the returned status and doctor', () => {
    component.ngOnInit();
    expect(component.state).toBe('ready');
    expect(component.appointment?.status).toBe('PENDING_CONFIRMATION');
    expect(component.doctorName).toBe('Dr Exemple');
    expect(appointments.getAppointment).toHaveBeenCalledWith('appointment', 'test');
  });

  it('shows a missing appointment on 404', () => {
    appointments.getAppointment.and.returnValue(throwError(() => new HttpErrorResponse({ status: 404 })));
    component.ngOnInit();
    expect(component.state).toBe('not-found');
    expect(component.appointment).toBeUndefined();
  });

  it('clears the session on 401 and denies access on 403', () => {
    appointments.getAppointment.and.returnValue(throwError(() => new HttpErrorResponse({ status: 403 })));
    component.load();
    expect(component.state).toBe('forbidden');
    appointments.getAppointment.and.returnValue(throwError(() => new HttpErrorResponse({ status: 401 })));
    component.load();
    expect(component.state).toBe('signed-out');
    expect(session.current).toBeUndefined();
  });

  it('keeps appointment details visible if the public profile fails', () => {
    directory.getDoctor.and.returnValue(throwError(() => new Error('unavailable')));
    component.load();
    expect(component.state).toBe('ready');
    expect(component.appointment).toEqual(appointment);
    expect(component.doctorName).toBe('');
  });

  it('retries an uncertain cancellation with the same key and confirms only the returned cancelled status', () => {
    const cancelled: Appointment = { ...appointment, status: 'CANCELLED_BY_PATIENT' };
    appointments.cancelAppointment.and.returnValues(throwError(() => new HttpErrorResponse({ status: 0 })), of(cancelled));
    component.ngOnInit();
    component.confirmCancellation();
    expect(component.cancelState).toBe('uncertain');
    expect(component.appointment?.status).toBe('PENDING_CONFIRMATION');
    component.confirmCancellation();
    expect(appointments.cancelAppointment.calls.argsFor(0)[1]).toBe(appointments.cancelAppointment.calls.argsFor(1)[1]);
    expect(component.cancelState).toBe('success');
    expect(component.appointment?.status).toBe('CANCELLED_BY_PATIENT');
  });

  it('prevents duplicate in-flight cancellation requests', () => {
    const response = new Subject<Appointment>();
    appointments.cancelAppointment.and.returnValue(response);
    component.ngOnInit();
    component.confirmCancellation();
    component.confirmCancellation();
    expect(appointments.cancelAppointment).toHaveBeenCalledTimes(1);
  });

  it('shows a conflict without marking the appointment cancelled', () => {
    appointments.cancelAppointment.and.returnValue(throwError(() => new HttpErrorResponse({ status: 409 })));
    component.ngOnInit();
    component.confirmCancellation();
    expect(component.cancelState).toBe('conflict');
    expect(component.appointment?.status).toBe('PENDING_CONFIRMATION');
  });
});
