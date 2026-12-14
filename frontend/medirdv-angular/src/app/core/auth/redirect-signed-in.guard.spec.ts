import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, RouterStateSnapshot, UrlTree } from '@angular/router';
import { RouterTestingModule } from '@angular/router/testing';
import { TokenResponse } from './auth-api.models';
import { redirectSignedInGuard } from './redirect-signed-in.guard';
import { SessionService } from './session.service';

describe('redirectSignedInGuard', () => {
  let session: SessionService;

  function signIn(roles: TokenResponse['roles'], expiresIn = 900): void {
    session.start({ accessToken: 't', tokenType: 'Bearer', expiresIn, userId: 'user', roles });
  }

  function run(): boolean | UrlTree {
    return TestBed.runInInjectionContext(() =>
      redirectSignedInGuard({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot)) as boolean | UrlTree;
  }

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [RouterTestingModule] });
    session = TestBed.inject(SessionService);
    session.clear();
  });

  afterEach(() => session.clear());

  it('lets visitors see the home page', () => {
    expect(run()).toBeTrue();
  });

  it('sends a patient to the patient space', () => {
    signIn(['PATIENT']);
    expect(run().toString()).toBe('/patient');
  });

  it('sends a doctor to the doctor space', () => {
    signIn(['DOCTOR']);
    expect(run().toString()).toBe('/doctor');
  });

  it('prefers the patient space for an account with both roles', () => {
    signIn(['DOCTOR', 'PATIENT']);
    expect(run().toString()).toBe('/patient');
  });

  it('shows the home page to an admin-only account', () => {
    signIn(['ADMIN']);
    expect(run()).toBeTrue();
  });

  it('ignores an expired session', () => {
    signIn(['PATIENT'], -1);
    expect(run()).toBeTrue();
  });
});
