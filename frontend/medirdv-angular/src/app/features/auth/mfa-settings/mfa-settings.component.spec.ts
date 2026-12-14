import { HttpErrorResponse } from '@angular/common/http';
import { of, throwError } from 'rxjs';
import { AuthService } from '../../../core/auth/auth.service';
import { SessionService } from '../../../core/auth/session.service';
import { ToastService } from '../../../core/toast/toast.service';
import { MfaSettingsComponent } from './mfa-settings.component';
import { TestBed } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { RouterTestingModule } from '@angular/router/testing';

describe('MfaSettingsComponent', () => {
  let component: MfaSettingsComponent;
  let auth: jasmine.SpyObj<AuthService>;
  let session: SessionService;
  let toasts: ToastService;
  beforeEach(() => {
    auth = jasmine.createSpyObj('AuthService', ['mfaStatus', 'setupMfa', 'changeMfa']);
    session = new SessionService();
    toasts = new ToastService();
    component = new MfaSettingsComponent(auth, session, toasts);
  });
  afterEach(() => toasts.toasts.forEach(toast => toasts.dismiss(toast.id)));
  const signIn = () => session.start({ accessToken: 't', tokenType: 'Bearer', expiresIn: 900, userId: 'u', roles: ['PATIENT'] });

  it('requires a session and loads the authenticated status', () => {
    component.load(); expect(component.state).toBe('signed-out'); expect(auth.mfaStatus).not.toHaveBeenCalled();
    signIn(); auth.mfaStatus.and.returnValue(of({ enabled: true })); component.load();
    expect(component.state).toBe('ready'); expect(component.enabled).toBeTrue();
  });
  it('requires six digits and clears setup material after activation', () => {
    signIn(); component.state = 'ready'; component.mode = 'setup';
    component.setup = { sharedSecret: 'secret', provisioningUri: 'otpauth://totp/demo?secret=secret' };
    component.code.setValue('123'); component.submit('enable'); expect(auth.changeMfa).not.toHaveBeenCalled();
    auth.changeMfa.and.returnValue(of(undefined)); component.code.setValue('123456'); component.submit('enable');
    expect(component.enabled).toBeTrue(); expect(component.setup).toBeUndefined(); expect(component.code.value).toBe('');
    expect(toasts.toasts.map(toast => [toast.kind, toast.title])).toEqual([['success', 'Vérification en deux étapes activée']]);
  });
  it('reports an unavailable setup as an error toast', () => {
    signIn(); component.state = 'ready'; component.enabled = false;
    auth.setupMfa.and.returnValue(throwError(() => new HttpErrorResponse({ status: 503 })));
    component.startSetup();
    expect(toasts.toasts[0]).toEqual(jasmine.objectContaining({ kind: 'error', title: 'Configuration indisponible' }));
    expect(component.error).toBe('');
    auth.setupMfa.and.returnValue(of({ sharedSecret: 'secret', provisioningUri: 'otpauth://totp/demo?secret=secret' }));
    component.startSetup();
    expect(component.mode).toBe('setup');
    expect(toasts.toasts.length).withContext('a new attempt closes the old failure').toBe(0);
  });
  it('does not claim a change succeeded after an uncertain response', () => {
    signIn(); component.state = 'ready'; component.enabled = true; component.mode = 'disable'; component.code.setValue('123456');
    auth.changeMfa.and.returnValue(throwError(() => new HttpErrorResponse({ status: 503 })));
    component.submit('disable'); expect(component.state).toBe('error'); expect(component.enabled).toBeTrue();
    auth.mfaStatus.and.returnValue(of({ enabled: false })); component.load(); expect(component.enabled).toBeFalse();
  });
  it('keeps setup available after an invalid code', () => {
    signIn(); component.state = 'ready'; component.mode = 'setup'; component.setup = { sharedSecret: 'secret', provisioningUri: 'otpauth://totp/demo?secret=secret' }; component.code.setValue('000000');
    auth.changeMfa.and.returnValue(throwError(() => new HttpErrorResponse({ status: 400 })));
    component.submit('enable'); expect(component.enabled).toBeFalse(); expect(component.setup?.sharedSecret).toBe('secret'); expect(component.error).toBeTruthy();
  });
  it('keeps the session when a disable code is wrong', () => {
    signIn(); component.state = 'ready'; component.enabled = true; component.mode = 'disable'; component.code.setValue('000000');
    auth.changeMfa.and.returnValue(throwError(() => new HttpErrorResponse({ status: 401, error: { code: 'INVALID_MFA_CODE' } })));
    component.submit('disable'); expect(component.enabled).toBeTrue(); expect(component.error).toBeTruthy(); expect(session.current).toBeTruthy();
  });
  it('signs out when the server rejects the session during activation', () => {
    signIn(); component.state = 'ready'; component.mode = 'setup'; component.code.setValue('123456');
    auth.changeMfa.and.returnValue(throwError(() => new HttpErrorResponse({ status: 401, error: { code: 'UNAUTHORIZED' } })));
    component.submit('enable'); expect(component.state).toBe('signed-out'); expect(session.current).toBeUndefined();
  });
  it('generates a local QR image from the setup URI', async () => {
    signIn(); component.state = 'ready';
    auth.setupMfa.and.returnValue(of({ sharedSecret: 'JBSWY3DPEHPK3PXP', provisioningUri: 'otpauth://totp/mediRdv:demo?secret=JBSWY3DPEHPK3PXP&issuer=mediRdv' }));
    component.startSetup();
    await new Promise(resolve => setTimeout(resolve, 100));
    expect(component.mode).toBe('setup'); expect(component.qrData.startsWith('data:image/png')).toBeTrue();
    component.ngOnDestroy(); expect(component.qrData).toBe(''); expect(component.setup).toBeUndefined();
  });
});

describe('MFA settings form', () => {
  it('submits activation without navigating away', () => {
    const auth = jasmine.createSpyObj('AuthService', ['mfaStatus', 'changeMfa']);
    auth.mfaStatus.and.returnValue(of({ enabled: false }));
    auth.changeMfa.and.returnValue(of(undefined));
    TestBed.configureTestingModule({ declarations: [MfaSettingsComponent], imports: [ReactiveFormsModule, RouterTestingModule], providers: [{ provide: AuthService, useValue: auth }] });
    const session = TestBed.inject(SessionService);
    session.start({ accessToken: 't', tokenType: 'Bearer', expiresIn: 900, userId: 'u', roles: ['PATIENT'] });
    const fixture = TestBed.createComponent(MfaSettingsComponent);
    fixture.detectChanges();
    fixture.componentInstance.mode = 'setup';
    fixture.componentInstance.code.setValue('123456');
    fixture.detectChanges();
    const event = new Event('submit', { bubbles: true, cancelable: true });
    fixture.nativeElement.querySelector('form').dispatchEvent(event);
    expect(event.defaultPrevented).toBeTrue();
    expect(auth.changeMfa).toHaveBeenCalledWith(jasmine.anything(), 'enable', '123456');
    expect(fixture.componentInstance.enabled).toBeTrue();
  });
});
