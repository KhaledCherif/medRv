import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { TestBed, fakeAsync, tick } from '@angular/core/testing';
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
  it('reads the authenticated account MFA status', () => {
    TestBed.configureTestingModule({ imports: [HttpClientTestingModule] });
    const service = TestBed.inject(AuthService);
    Object.defineProperty(service, 'useMockData', { value: false });
    const http = TestBed.inject(HttpTestingController);
    service.mfaStatus({ accessToken: 't', tokenType: 'Bearer', expiresIn: 900, userId: 'id', roles: ['DOCTOR'] }).subscribe();
    const request = http.expectOne('/api/v1/auth/mfa/status');
    expect(request.request.headers.get('Authorization')).toBe('Bearer t');
    request.flush({ enabled: true }); http.verify();
  });
  it('requires an MFA challenge in the synthetic sign-in after enablement', fakeAsync(() => {
    TestBed.configureTestingModule({ imports: [HttpClientTestingModule] });
    const service = TestBed.inject(AuthService);
    service.changeMfa({ accessToken: 't', tokenType: 'Bearer', expiresIn: 900, userId: '00000000-0000-4000-8000-000000000004', roles: ['DOCTOR'] }, 'enable', '123456').subscribe();
    tick(300);
    let challenge = '';
    service.consumeMagicLink('demo-doctor').subscribe(result => { if ('mfaRequired' in result) challenge = result.challengeToken; });
    tick(650); expect(challenge).toBe('demo-settings-challenge');
    let role = '';
    service.verifyMfa(challenge, '123456').subscribe(result => { role = result.roles[0]; });
    tick(400); expect(role).toBe('DOCTOR');
  }));
});
