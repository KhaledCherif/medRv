import { HttpErrorResponse } from '@angular/common/http';
import { ActivatedRoute, convertToParamMap } from '@angular/router';
import { of, throwError } from 'rxjs';
import { Appointment } from '../../../core/appointments/appointment-api.models';
import { DoctorDashboardService } from '../../../core/appointments/doctor-dashboard.service';
import { DoctorCompletionService } from '../../../core/appointments/doctor-completion.service';
import { DoctorCancellationService } from '../../../core/appointments/doctor-cancellation.service';
import { SessionService } from '../../../core/auth/session.service';
import { DoctorAppointmentDetailComponent } from './doctor-appointment-detail.component';

describe('DoctorAppointmentDetailComponent', () => {
  let component: DoctorAppointmentDetailComponent;
  let service: jasmine.SpyObj<DoctorDashboardService>;
  let session: SessionService;
  let completions: DoctorCompletionService;
  const appointment: Appointment = { appointmentId: 'a', patientId: 'p', doctorId: 'd', slotId: 's', status: 'CONFIRMED', startAt: '2030-01-01T10:00:00Z', requestedAt: '2029-01-01T10:00:00Z' };

  beforeEach(() => {
    const route = { snapshot: { paramMap: convertToParamMap({ appointmentId: 'a' }) } } as ActivatedRoute;
    service = jasmine.createSpyObj('DoctorDashboardService', ['getAppointment', 'complete', 'cancel']);
    session = new SessionService();
    completions = new DoctorCompletionService();
    component = new DoctorAppointmentDetailComponent(route, service, session, completions, new DoctorCancellationService());
  });

  it('does not request data without a doctor session', () => {
    component.load(); expect(component.state).toBe('signed-out');
    session.start({ accessToken: 't', tokenType: 'Bearer', expiresIn: 10, userId: 'p', roles: ['PATIENT'] });
    component.load(); expect(component.state).toBe('forbidden');
    expect(service.getAppointment).not.toHaveBeenCalled();
  });

  it('loads the requested appointment', () => {
    session.start({ accessToken: 't', tokenType: 'Bearer', expiresIn: 10, userId: 'd', roles: ['DOCTOR'] });
    service.getAppointment.and.returnValue(of(appointment));
    component.load();
    expect(service.getAppointment).toHaveBeenCalledWith('a', 't');
    expect(component.appointment).toEqual(appointment);
    expect(component.state).toBe('ready');
  });

  it('handles authorization, missing appointments and expired sessions', () => {
    session.start({ accessToken: 't', tokenType: 'Bearer', expiresIn: 10, userId: 'd', roles: ['DOCTOR'] });
    service.getAppointment.and.returnValue(throwError(() => new HttpErrorResponse({ status: 403 })));
    component.load(); expect(component.state).toBe('forbidden');
    service.getAppointment.and.returnValue(throwError(() => new HttpErrorResponse({ status: 404 })));
    component.load(); expect(component.state).toBe('not-found');
    service.getAppointment.and.returnValue(throwError(() => new HttpErrorResponse({ status: 401 })));
    component.load(); expect(component.state).toBe('signed-out'); expect(session.current).toBeUndefined();
  });

  it('only enables completion for a confirmed appointment at or after its start', () => {
    jasmine.clock().install();
    jasmine.clock().mockDate(new Date('2030-01-01T10:00:00Z'));
    component.appointment = { ...appointment, startAt: '2030-01-01T10:00:01Z' };
    expect(component.canComplete).toBeFalse();
    component.appointment = appointment;
    expect(component.canComplete).toBeTrue();
    component.appointment = { ...appointment, status: 'PENDING_CONFIRMATION' };
    expect(component.canComplete).toBeFalse();
    jasmine.clock().uninstall();
  });

  it('retries an uncertain completion with the same idempotency key', () => {
    session.start({ accessToken: 't', tokenType: 'Bearer', expiresIn: 10, userId: 'd', roles: ['DOCTOR'] });
    component.appointment = { ...appointment, startAt: '2020-01-01T00:00:00Z' };
    service.complete.and.returnValues(throwError(() => new HttpErrorResponse({ status: 0 })), of({ ...appointment, status: 'COMPLETED' }));
    component.complete();
    const attempt = completions.get('a')!;
    expect(attempt.outcome).toBe('uncertain');
    component.complete();
    expect(service.complete.calls.mostRecent().args).toEqual(['a', attempt.key, 't']);
    expect(attempt.outcome).toBe('success');
  });

  it('does not report completion for an unexpected response', () => {
    session.start({ accessToken: 't', tokenType: 'Bearer', expiresIn: 10, userId: 'd', roles: ['DOCTOR'] });
    component.appointment = { ...appointment, startAt: '2020-01-01T00:00:00Z' };
    service.complete.and.returnValue(of(appointment));
    component.complete();
    expect(completions.get('a')?.outcome).toBe('uncertain');
  });
  it('retries uncertain doctor cancellation with the same idempotency key', () => {
    session.start({ accessToken: 't', tokenType: 'Bearer', expiresIn: 10, userId: 'd', roles: ['DOCTOR'] });
    component.appointment = appointment;
    service.cancel.and.returnValues(throwError(() => new HttpErrorResponse({ status: 0 })), of({ ...appointment, status: 'CANCELLED_BY_DOCTOR' }));
    component.cancelAppointment(); const attempt = component.cancellations.get('a')!;
    expect(attempt.outcome).toBe('uncertain'); component.cancelAppointment();
    expect(service.cancel.calls.mostRecent().args).toEqual(['a', attempt.key, 't']); expect(attempt.outcome).toBe('success');
  });
});
