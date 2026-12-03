import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { TokenResponse } from '../auth/auth-api.models';
import { DoctorEditorService } from './doctor-editor.service';

describe('DoctorEditorService', () => {
  it('uses authenticated own-profile GET and PUT requests without supplying a doctor ID', () => {
    TestBed.configureTestingModule({ imports: [HttpClientTestingModule] });
    const service = TestBed.inject(DoctorEditorService);
    Object.defineProperty(service, 'useMockData', { value: false });
    const http = TestBed.inject(HttpTestingController);
    const session: TokenResponse = { accessToken: 'synthetic', tokenType: 'Bearer', expiresIn: 900, userId: 'user', roles: ['DOCTOR'] };
    service.get(session).subscribe();
    const get = http.expectOne('/api/v1/doctors/me');
    expect(get.request.method).toBe('GET');
    expect(get.request.headers.get('Authorization')).toBe('Bearer synthetic');
    get.flush({ doctorId: 'doctor', displayName: 'Dr Demo', specialties: [] });
    service.save(session, { displayName: 'Dr Demo', phone: '' }, []).subscribe();
    const put = http.expectOne('/api/v1/doctors/me');
    expect(put.request.method).toBe('PUT');
    expect(put.request.body).toEqual({ displayName: 'Dr Demo', phone: '' });
    put.flush({ doctorId: 'doctor', displayName: 'Dr Demo', specialties: [] });
    http.verify();
  });
});
