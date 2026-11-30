import { HttpErrorResponse } from '@angular/common/http';
import { ActivatedRoute, convertToParamMap } from '@angular/router';
import { of, throwError } from 'rxjs';
import { Appointment } from '../../core/appointment-api.models';
import { DoctorDashboardService } from '../../core/doctor-dashboard.service';
import { SessionService } from '../../core/session.service';
import { DoctorAppointmentDetailComponent } from './doctor-appointment-detail.component';

describe('DoctorAppointmentDetailComponent', () => {
  let component: DoctorAppointmentDetailComponent;
  let service: jasmine.SpyObj<DoctorDashboardService>;
  let session: SessionService;
  const appointment: Appointment = { appointmentId: 'a', patientId: 'p', doctorId: 'd', slotId: 's', status: 'CONFIRMED', startAt: '2030-01-01T10:00:00Z', requestedAt: '2029-01-01T10:00:00Z' };

  beforeEach(() => {
    const route = { snapshot: { paramMap: convertToParamMap({ appointmentId: 'a' }) } } as ActivatedRoute;
    service = jasmine.createSpyObj('DoctorDashboardService', ['getAppointment']);
    session = new SessionService();
    component = new DoctorAppointmentDetailComponent(route, service, session);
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
});
