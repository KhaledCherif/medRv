import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { DoctorDashboardService } from './doctor-dashboard.service';

describe('DoctorDashboardService', () => {
  it('uses the authenticated appointment endpoint and fetches every page in real mode', () => {
    TestBed.configureTestingModule({ imports: [HttpClientTestingModule] });
    const service = TestBed.inject(DoctorDashboardService);
    Object.defineProperty(service, 'useMockData', { value: false });
    const http = TestBed.inject(HttpTestingController);
    let count = 0;
    service.listAppointments('doctor-token').subscribe(items => { count = items.length; });
    const first = http.expectOne(request => request.url === '/api/v1/appointments/me' && request.params.get('page') === '0');
    expect(first.request.headers.get('Authorization')).toBe('Bearer doctor-token');
    first.flush({ items: [{ appointmentId: 'first' }], page: 0, size: 1, totalItems: 2 });
    const second = http.expectOne(request => request.url === '/api/v1/appointments/me' && request.params.get('page') === '1');
    second.flush({ items: [{ appointmentId: 'second' }], page: 1, size: 1, totalItems: 2 });
    expect(count).toBe(2);
    http.verify();
  });

  it('sends the decision and idempotency key through the gateway', () => {
    TestBed.configureTestingModule({ imports: [HttpClientTestingModule] });
    const service = TestBed.inject(DoctorDashboardService);
    Object.defineProperty(service, 'useMockData', { value: false });
    const http = TestBed.inject(HttpTestingController);
    service.decide('appointment', 'decline', 'Reason', 'key', 'token').subscribe();
    const request = http.expectOne('/api/v1/appointments/appointment/decline');
    expect(request.request.method).toBe('POST');
    expect(request.request.headers.get('Idempotency-Key')).toBe('key');
    expect(request.request.headers.get('Authorization')).toBe('Bearer token');
    expect(request.request.body).toEqual({ reason: 'Reason' });
    request.flush({ status: 'DECLINED' });
    http.verify();
  });

  it('loads an appointment using the participant-authorized detail endpoint', () => {
    TestBed.configureTestingModule({ imports: [HttpClientTestingModule] });
    const service = TestBed.inject(DoctorDashboardService);
    Object.defineProperty(service, 'useMockData', { value: false });
    const http = TestBed.inject(HttpTestingController);
    service.getAppointment('appointment', 'doctor-token').subscribe();
    const request = http.expectOne('/api/v1/appointments/appointment');
    expect(request.request.method).toBe('GET');
    expect(request.request.headers.get('Authorization')).toBe('Bearer doctor-token');
    request.flush({ appointmentId: 'appointment' });
    http.verify();
  });

  it('sends completion with authorization and an idempotency key', () => {
    TestBed.configureTestingModule({ imports: [HttpClientTestingModule] });
    const service = TestBed.inject(DoctorDashboardService);
    Object.defineProperty(service, 'useMockData', { value: false });
    const http = TestBed.inject(HttpTestingController);
    service.complete('appointment', 'key', 'token').subscribe();
    const request = http.expectOne('/api/v1/appointments/appointment/complete');
    expect(request.request.method).toBe('POST');
    expect(request.request.headers.get('Idempotency-Key')).toBe('key');
    expect(request.request.headers.get('Authorization')).toBe('Bearer token');
    request.flush({ status: 'COMPLETED' });
    http.verify();
  });
  it('uses the doctor cancellation and patient name endpoints', () => {
    TestBed.configureTestingModule({ imports: [HttpClientTestingModule] });
    const service = TestBed.inject(DoctorDashboardService); Object.defineProperty(service, 'useMockData', { value: false });
    const http = TestBed.inject(HttpTestingController);
    service.cancel('a', 'key', 'token').subscribe(); const cancel = http.expectOne('/api/v1/appointments/a/cancel');
    expect(cancel.request.headers.get('Idempotency-Key')).toBe('key'); cancel.flush({ status: 'CANCELLED_BY_DOCTOR' });
    service.getPatientName('a', 'token').subscribe(); const name = http.expectOne('/api/v1/appointments/a/patient-name');
    expect(name.request.headers.get('Authorization')).toBe('Bearer token'); name.flush({ appointmentId: 'a', displayName: 'Patient' }); http.verify();
  });
});
