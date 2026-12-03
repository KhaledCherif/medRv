import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { DeclarationService } from './declaration.service';

describe('DeclarationService', () => {
  it('requests status through the authenticated Appointment REST endpoint', () => {
    TestBed.configureTestingModule({ imports: [HttpClientTestingModule] });
    const service = TestBed.inject(DeclarationService);
    Object.defineProperty(service, 'useMockData', { value: false });
    const http = TestBed.inject(HttpTestingController);
    service.getStatus('appointment', 'token').subscribe();
    const request = http.expectOne('/api/v1/appointments/appointment/declaration');
    expect(request.request.method).toBe('GET');
    expect(request.request.headers.get('Authorization')).toBe('Bearer token');
    request.flush({ appointmentId: 'appointment', status: 'PENDING' });
    http.verify();
  });
});
