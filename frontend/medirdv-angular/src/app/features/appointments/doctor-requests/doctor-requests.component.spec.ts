import { HttpErrorResponse } from '@angular/common/http';
import { of, throwError } from 'rxjs';
import { Appointment } from '../../../core/appointments/appointment-api.models';
import { DoctorDashboardService } from '../../../core/appointments/doctor-dashboard.service';
import { DoctorDecisionService } from '../../../core/appointments/doctor-decision.service';
import { SessionService } from '../../../core/auth/session.service';
import { ToastService } from '../../../core/toast/toast.service';
import { DoctorRequestsComponent } from './doctor-requests.component';

describe('DoctorRequestsComponent', () => {
  let component: DoctorRequestsComponent;
  let service: jasmine.SpyObj<DoctorDashboardService>;
  let session: SessionService;
  let decisions: DoctorDecisionService;
  let toasts: ToastService;
  const appointment: Appointment = { appointmentId: 'a', patientId: 'p', doctorId: 'd', slotId: 's', status: 'PENDING_CONFIRMATION', startAt: '2030-01-01T10:00:00Z', requestedAt: '2029-01-01T10:00:00Z' };

  beforeEach(() => {
    service = jasmine.createSpyObj('DoctorDashboardService', ['listAppointments', 'decide']);
    session = new SessionService(); decisions = new DoctorDecisionService();
    toasts = new ToastService();
    component = new DoctorRequestsComponent(service, decisions, session, toasts);
    service.listAppointments.and.returnValue(of([appointment]));
  });

  it('requires a doctor session before loading', () => {
    component.load(); expect(component.state).toBe('signed-out');
    session.start({ accessToken: 't', tokenType: 'Bearer', expiresIn: 10, userId: 'p', roles: ['PATIENT'] });
    component.load(); expect(component.state).toBe('forbidden');
    expect(service.listAppointments).not.toHaveBeenCalled();
  });

  it('retries an uncertain decline with the same key and reason', () => {
    session.start({ accessToken: 't', tokenType: 'Bearer', expiresIn: 10, userId: 'd', roles: ['DOCTOR'] });
    service.decide.and.returnValues(throwError(() => new HttpErrorResponse({ status: 0 })), of({ ...appointment, status: 'DECLINED' }));
    component.load(); component.reason.setValue('Indisponible'); component.start(appointment, 'decline');
    expect(decisions.attempt?.uncertain).toBeTrue();
    expect(toasts.toasts[0]).toEqual(jasmine.objectContaining({ kind: 'uncertain', title: 'Décision non confirmée' }));
    expect(toasts.toasts[0].action).withContext('the panel keeps the retry').toBeUndefined();
    const key = decisions.attempt!.key;
    component.send();
    expect(service.decide.calls.mostRecent().args).toEqual(['a', 'decline', 'Indisponible', key, 't']);
    expect(decisions.attempt).toBeUndefined();
    expect(toasts.toasts.map(toast => [toast.kind, toast.title])).toEqual([['success', 'Demande refusée']]);
    toasts.toasts.forEach(toast => toasts.dismiss(toast.id));
  });

  it('does not report success when the returned status is wrong', () => {
    session.start({ accessToken: 't', tokenType: 'Bearer', expiresIn: 10, userId: 'd', roles: ['DOCTOR'] });
    service.decide.and.returnValue(of(appointment));
    component.start(appointment, 'confirm');
    expect(decisions.attempt?.uncertain).toBeTrue();
    expect(toasts.toasts.some(toast => toast.kind === 'success')).toBeFalse();
  });

  it('reloads after a conflict without claiming success', () => {
    session.start({ accessToken: 't', tokenType: 'Bearer', expiresIn: 10, userId: 'd', roles: ['DOCTOR'] });
    service.decide.and.returnValue(throwError(() => new HttpErrorResponse({ status: 409 })));
    component.start(appointment, 'confirm');
    expect(decisions.attempt).toBeUndefined();
    expect(toasts.toasts[0]).toEqual(jasmine.objectContaining({ kind: 'error', title: 'Cette demande a changé', detail: 'Actualisez la liste avant de continuer.' }));
    expect(service.listAppointments).toHaveBeenCalled();
  });

  it('announces a confirmed appointment with a success toast', () => {
    session.start({ accessToken: 't', tokenType: 'Bearer', expiresIn: 10, userId: 'd', roles: ['DOCTOR'] });
    service.decide.and.returnValue(of({ ...appointment, status: 'CONFIRMED' }));
    component.start(appointment, 'confirm');
    expect(toasts.toasts.map(toast => [toast.kind, toast.title])).toEqual([['success', 'Rendez-vous confirmé']]);
    toasts.toasts.forEach(toast => toasts.dismiss(toast.id));
  });

  it('replaces the unverified-decision toast when a retry succeeds after coming back to the page', () => {
    session.start({ accessToken: 't', tokenType: 'Bearer', expiresIn: 10, userId: 'd', roles: ['DOCTOR'] });
    service.decide.and.returnValues(throwError(() => new HttpErrorResponse({ status: 0 })), of({ ...appointment, status: 'CONFIRMED' }));
    component.start(appointment, 'confirm');
    expect(toasts.toasts.map(toast => toast.kind)).toEqual(['uncertain']);
    const revisited = new DoctorRequestsComponent(service, decisions, session, toasts);
    revisited.load(); revisited.send();
    expect(toasts.toasts.map(toast => [toast.kind, toast.title])).toEqual([['success', 'Rendez-vous confirmé']]);
    toasts.toasts.forEach(toast => toasts.dismiss(toast.id));
  });

  it('asks a doctor without a profile to complete it instead of refusing access', () => {
    session.start({ accessToken: 'doctor', tokenType: 'Bearer', expiresIn: 900, userId: 'doctor', roles: ['DOCTOR'] });
    service.listAppointments.and.returnValue(throwError(() => new HttpErrorResponse({ status: 403, error: { code: 'PROFILE_REQUIRED', message: 'Complete your doctor profile first.' } })));
    component.load();
    expect(component.state).toBe('profile-required');
    session.clear();
  });
});
