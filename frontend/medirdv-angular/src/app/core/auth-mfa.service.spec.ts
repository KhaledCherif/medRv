import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { AuthService } from './auth.service';

describe('AuthService MFA', () => {
  it('posts the challenge and code to the reviewed verification endpoint', () => {
    TestBed.configureTestingModule({ imports: [HttpClientTestingModule] });
    const service = TestBed.inject(AuthService);
    Object.defineProperty(service, 'useMockData', { value: false });
    const http = TestBed.inject(HttpTestingController);
    service.verifyMfa('challenge', '123456').subscribe();
    const request = http.expectOne('/api/v1/auth/mfa/verify');
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({ challengeToken: 'challenge', code: '123456' });
    request.flush({ accessToken: 'token', tokenType: 'Bearer', expiresIn: 900, userId: 'id', roles: ['PATIENT'] });
    http.verify();
  });
});
