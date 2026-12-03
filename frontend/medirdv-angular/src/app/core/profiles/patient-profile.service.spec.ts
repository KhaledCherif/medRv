import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { PatientProfileService } from './patient-profile.service';
import { TokenResponse } from '../auth/auth-api.models';

describe('PatientProfileService', () => {
  const session: TokenResponse = { accessToken: 'synthetic', tokenType: 'Bearer', expiresIn: 900, userId: 'patient', roles: ['PATIENT'] };

  beforeEach(() => TestBed.configureTestingModule({ imports: [HttpClientTestingModule] }));

  it('sends a partial update with authorization through the profile REST route', () => {
    const service = TestBed.inject(PatientProfileService);
    Object.defineProperty(service, 'useMockData', { value: false });
    const http = TestBed.inject(HttpTestingController);
    service.update(session, { phone: '123' }).subscribe();
    const req = http.expectOne('/api/v1/patients/me');
    expect(req.request.method).toBe('PATCH');
    expect(req.request.headers.get('Authorization')).toBe('Bearer synthetic');
    expect(req.request.body).toEqual({ phone: '123' });
    req.flush({ patientId: 'patient', firstName: 'Alice', lastName: 'Martin', phone: '123' });
    http.verify();
  });

  it('mock rejection leaves the existing profile unchanged', () => {
    const service = TestBed.inject(PatientProfileService);
    service.create(session, { firstName: 'Alice', lastName: 'Martin' }).subscribe();
    service.update(session, { firstName: 'Other', insuranceNumber: 'DEMO-INACTIVE' }).subscribe({ error: error => expect(error.error.code).toBe('MEMBERSHIP_INACTIVE') });
    service.get(session).subscribe(profile => expect(profile.firstName).toBe('Alice'));
  });
});
