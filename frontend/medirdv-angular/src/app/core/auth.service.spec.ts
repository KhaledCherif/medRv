import { TestBed } from '@angular/core/testing';
import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { AuthService } from './auth.service';

describe('AuthService verification request', () => {
  it('sends the verification token in the reviewed REST request body', () => {
    TestBed.configureTestingModule({ imports: [HttpClientTestingModule] });
    const service = TestBed.inject(AuthService);
    Object.defineProperty(service, 'useMockData', { value: false });
    const http = TestBed.inject(HttpTestingController);
    service.verifyEmail('synthetic-token').subscribe();
    const request = http.expectOne('/api/v1/auth/verify-email');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({ token: 'synthetic-token' });
    request.flush(null);
    http.verify();
  });
});
