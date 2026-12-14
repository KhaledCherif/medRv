import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { RouterTestingModule } from '@angular/router/testing';
import { of, throwError } from 'rxjs';
import { Appointment } from '../../../core/appointments/appointment-api.models';
import { AppointmentService } from '../../../core/appointments/appointment.service';
import { SessionService } from '../../../core/auth/session.service';
import { PatientDashboardComponent } from './patient-dashboard.component';

describe('PatientDashboardComponent', () => {
  let session: SessionService;
  let service: jasmine.SpyObj<AppointmentService>;
  let component: PatientDashboardComponent;
  const appointment = (status: Appointment['status'], days: number): Appointment => ({
    appointmentId: String(days), patientId: 'patient', doctorId: 'doctor', slotId: 'slot', status,
    startAt: new Date(Date.now() + days * 86400000).toISOString(), requestedAt: new Date().toISOString()
  });

  beforeEach(() => {
    session = new SessionService();
    service = jasmine.createSpyObj<AppointmentService>('AppointmentService', ['listAll']);
    component = new PatientDashboardComponent(service, session);
  });

  it('offers a way out of the refusal that the home redirect cannot loop back from', () => {
    TestBed.configureTestingModule({
      imports: [RouterTestingModule],
      declarations: [PatientDashboardComponent],
      providers: [{ provide: AppointmentService, useValue: service }]
    });
    const shared = TestBed.inject(SessionService);
    service.listAll.and.returnValue(throwError(() => new HttpErrorResponse({ status: 403 })));
    shared.start({ accessToken: 'patient', tokenType: 'Bearer', expiresIn: 900, userId: 'patient', roles: ['PATIENT'] });
    const fixture = TestBed.createComponent(PatientDashboardComponent);
    fixture.detectChanges();
    const root = fixture.nativeElement as HTMLElement;
    expect(root.querySelector('[role="alert"] a[href="/doctors"]')).toBeTruthy();
    expect(root.querySelector('[role="alert"] a[href="/"]')).toBeNull();
    shared.clear();
  });

  it('requires a patient session before requesting appointments', () => {
    component.load();
    expect(component.state).toBe('signed-out');
    expect(service.listAll).not.toHaveBeenCalled();
  });

  it('selects the earliest future pending or confirmed appointment', () => {
    session.start({ accessToken: 'test', tokenType: 'Bearer', expiresIn: 900, userId: 'patient', roles: ['PATIENT'] });
    service.listAll.and.returnValue(of([appointment('CONFIRMED', 4), appointment('DECLINED', 1), appointment('PENDING_CONFIRMATION', 2), appointment('COMPLETED', -1)]));
    component.load();
    expect(component.nextAppointment?.status).toBe('PENDING_CONFIRMATION');
    expect(component.state).toBe('ready');
  });

  it('clears an expired session on unauthorized response', () => {
    session.start({ accessToken: 'test', tokenType: 'Bearer', expiresIn: 900, userId: 'patient', roles: ['PATIENT'] });
    service.listAll.and.returnValue(throwError(() => new HttpErrorResponse({ status: 401 })));
    component.load();
    expect(component.state).toBe('signed-out');
    expect(session.current).toBeUndefined();
  });
});
