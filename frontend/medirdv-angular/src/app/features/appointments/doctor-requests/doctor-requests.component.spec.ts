import { HttpErrorResponse } from '@angular/common/http';
import { of, throwError } from 'rxjs';
import { Appointment } from '../../../core/appointments/appointment-api.models';
import { DoctorDashboardService } from '../../../core/appointments/doctor-dashboard.service';
import { DoctorDecisionService } from '../../../core/appointments/doctor-decision.service';
import { SessionService } from '../../../core/auth/session.service';
import { DoctorRequestsComponent } from './doctor-requests.component';

describe('DoctorRequestsComponent', () => {
  let component: DoctorRequestsComponent;
  let service: jasmine.SpyObj<DoctorDashboardService>;
  let session: SessionService;
  let decisions: DoctorDecisionService;
  const appointment: Appointment = { appointmentId: 'a', patientId: 'p', doctorId: 'd', slotId: 's', status: 'PENDING_CONFIRMATION', startAt: '2030-01-01T10:00:00Z', requestedAt: '2029-01-01T10:00:00Z' };

  beforeEach(() => {
    service = jasmine.createSpyObj('DoctorDashboardService', ['listAppointments', 'decide']);
    session = new SessionService(); decisions = new DoctorDecisionService();
    component = new DoctorRequestsComponent(service, decisions, session);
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
    const key = decisions.attempt!.key;
    component.send();
    expect(service.decide.calls.mostRecent().args).toEqual(['a', 'decline', 'Indisponible', key, 't']);
    expect(decisions.attempt).toBeUndefined();
    expect(component.message).toContain('refusée');
  });

  it('does not report success when the returned status is wrong', () => {
    session.start({ accessToken: 't', tokenType: 'Bearer', expiresIn: 10, userId: 'd', roles: ['DOCTOR'] });
    service.decide.and.returnValue(of(appointment));
    component.start(appointment, 'confirm');
    expect(decisions.attempt?.uncertain).toBeTrue();
    expect(component.message).toBe('');
  });

  it('reloads after a conflict without claiming success', () => {
    session.start({ accessToken: 't', tokenType: 'Bearer', expiresIn: 10, userId: 'd', roles: ['DOCTOR'] });
    service.decide.and.returnValue(throwError(() => new HttpErrorResponse({ status: 409 })));
    component.start(appointment, 'confirm');
    expect(decisions.attempt).toBeUndefined();
    expect(component.error).toContain('changé');
    expect(service.listAppointments).toHaveBeenCalled();
  });
});
