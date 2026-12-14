import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { RouterTestingModule } from '@angular/router/testing';
import { of, throwError } from 'rxjs';
import { Appointment } from '../../../core/appointments/appointment-api.models';
import { DoctorDashboardService } from '../../../core/appointments/doctor-dashboard.service';
import { SessionService } from '../../../core/auth/session.service';
import { DoctorDashboardComponent } from './doctor-dashboard.component';

describe('DoctorDashboardComponent', () => {
  let session: SessionService;
  let service: jasmine.SpyObj<DoctorDashboardService>;
  let component: DoctorDashboardComponent;
  const appointment = (status: Appointment['status'], days: number): Appointment => ({
    appointmentId: String(days), patientId: 'patient', doctorId: 'doctor', slotId: 'slot', status,
    startAt: new Date(Date.now() + days * 86400000).toISOString(), requestedAt: new Date().toISOString()
  });

  beforeEach(() => {
    session = new SessionService();
    service = jasmine.createSpyObj<DoctorDashboardService>('DoctorDashboardService', ['listAppointments']);
    component = new DoctorDashboardComponent(service, session);
  });

  it('requires a doctor session without requesting appointment data', () => {
    component.load();
    expect(component.state).toBe('signed-out');
    session.start({ accessToken: 'patient', tokenType: 'Bearer', expiresIn: 900, userId: 'patient', roles: ['PATIENT'] });
    component.load();
    expect(component.state).toBe('forbidden');
    expect(service.listAppointments).not.toHaveBeenCalled();
  });

  it('offers a way out of the refusal that the home redirect cannot loop back from', () => {
    TestBed.configureTestingModule({
      imports: [RouterTestingModule],
      declarations: [DoctorDashboardComponent],
      providers: [{ provide: DoctorDashboardService, useValue: service }]
    });
    const shared = TestBed.inject(SessionService);
    shared.start({ accessToken: 'patient', tokenType: 'Bearer', expiresIn: 900, userId: 'patient', roles: ['PATIENT'] });
    const fixture = TestBed.createComponent(DoctorDashboardComponent);
    fixture.detectChanges();
    const root = fixture.nativeElement as HTMLElement;
    expect(root.querySelector('[role="alert"] a[href="/doctors"]')).toBeTruthy();
    expect(root.querySelector('[role="alert"] a[href="/"]')).toBeNull();
    shared.clear();
  });

  it('shows pending requests separately from the earliest future confirmed appointment', () => {
    session.start({ accessToken: 'doctor', tokenType: 'Bearer', expiresIn: 900, userId: 'doctor', roles: ['DOCTOR'] });
    service.listAppointments.and.returnValue(of([appointment('CONFIRMED', 4), appointment('PENDING_CONFIRMATION', 1), appointment('CONFIRMED', 2), appointment('CONFIRMED', -1), appointment('DECLINED', 3)]));
    component.load();
    expect(component.state).toBe('ready');
    expect(component.pending.length).toBe(1);
    expect(component.nextAppointment?.appointmentId).toBe('2');
  });

  it('clears an expired session and handles an empty list', () => {
    session.start({ accessToken: 'doctor', tokenType: 'Bearer', expiresIn: 900, userId: 'doctor', roles: ['DOCTOR'] });
    service.listAppointments.and.returnValue(of([]));
    component.load();
    expect(component.pending).toEqual([]);
    expect(component.nextAppointment).toBeUndefined();
    service.listAppointments.and.returnValue(throwError(() => new HttpErrorResponse({ status: 401 })));
    component.load();
    expect(component.state).toBe('signed-out');
    expect(session.current).toBeUndefined();
  });

  it('asks a doctor without a profile to complete it instead of refusing access', () => {
    session.start({ accessToken: 'doctor', tokenType: 'Bearer', expiresIn: 900, userId: 'doctor', roles: ['DOCTOR'] });
    service.listAppointments.and.returnValue(throwError(() => new HttpErrorResponse({ status: 403, error: { code: 'PROFILE_REQUIRED', message: 'Complete your doctor profile first.' } })));
    component.load();
    expect(component.state).toBe('profile-required');
    session.clear();
  });
});
