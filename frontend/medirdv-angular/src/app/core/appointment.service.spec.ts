import { TestBed } from '@angular/core/testing';
import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { AppointmentService } from './appointment.service';

describe('AppointmentService listPage', () => {
  let service: AppointmentService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [HttpClientTestingModule] });
    service = TestBed.inject(AppointmentService);
    http = TestBed.inject(HttpTestingController);
    (service as unknown as { useMockData: boolean }).useMockData = false;
  });

  afterEach(() => http.verify());

  it('requests the authenticated page and status defined by the contract', () => {
    service.listPage('test-token', 2, 5, 'CONFIRMED').subscribe();
    const request = http.expectOne(req => req.url === '/api/v1/appointments/me');
    expect(request.request.method).toBe('GET');
    expect(request.request.headers.get('Authorization')).toBe('Bearer test-token');
    expect(request.request.params.get('page')).toBe('2');
    expect(request.request.params.get('size')).toBe('5');
    expect(request.request.params.get('status')).toBe('CONFIRMED');
    request.flush({ items: [], page: 2, size: 5, totalItems: 0 });
  });

  it('requests an appointment detail with the bearer token', () => {
    service.getAppointment('appointment-id', 'test-token').subscribe();
    const request = http.expectOne('/api/v1/appointments/appointment-id');
    expect(request.request.method).toBe('GET');
    expect(request.request.headers.get('Authorization')).toBe('Bearer test-token');
    request.flush({ appointmentId: 'appointment-id', patientId: 'patient', doctorId: 'doctor', slotId: 'slot', status: 'CONFIRMED', startAt: '2030-01-01T10:00:00Z', requestedAt: '2029-01-01T10:00:00Z' });
  });
});
