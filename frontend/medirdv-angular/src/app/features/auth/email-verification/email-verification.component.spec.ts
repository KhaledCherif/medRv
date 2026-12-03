import { Location } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute, convertToParamMap } from '@angular/router';
import { RouterTestingModule } from '@angular/router/testing';
import { of, throwError } from 'rxjs';
import { AuthService } from '../../../core/auth/auth.service';
import { EmailVerificationComponent } from './email-verification.component';

describe('EmailVerificationComponent', () => {
  let fixture: ComponentFixture<EmailVerificationComponent>;
  let auth: jasmine.SpyObj<AuthService>;
  let route: { snapshot: { queryParamMap: ReturnType<typeof convertToParamMap> } };

  beforeEach(() => {
    auth = jasmine.createSpyObj<AuthService>('AuthService', ['verifyEmail', 'resendVerification']);
    route = { snapshot: { queryParamMap: convertToParamMap({ token: 'demo-verification' }) } };
    TestBed.configureTestingModule({ declarations: [EmailVerificationComponent], imports: [RouterTestingModule, ReactiveFormsModule], providers: [
      { provide: AuthService, useValue: auth }, { provide: ActivatedRoute, useValue: route }
    ] });
    fixture = TestBed.createComponent(EmailVerificationComponent);
  });

  it('submits the token and removes it from the address before showing success', () => {
    const location = TestBed.inject(Location);
    spyOn(location, 'replaceState');
    auth.verifyEmail.and.returnValue(of(undefined));
    fixture.componentInstance.ngOnInit();
    expect(location.replaceState).toHaveBeenCalledWith('/auth/verify-email');
    expect(auth.verifyEmail).toHaveBeenCalledWith('demo-verification');
    expect(fixture.componentInstance.state).toBe('success');
  });

  it('does not call the API when the token is missing', () => {
    route.snapshot.queryParamMap = convertToParamMap({});
    fixture.componentInstance.ngOnInit();
    expect(auth.verifyEmail).not.toHaveBeenCalled();
    expect(fixture.componentInstance.state).toBe('invalid');
  });

  it('distinguishes invalid tokens from service errors', () => {
    auth.verifyEmail.and.returnValue(throwError(() => new HttpErrorResponse({ status: 400 })));
    fixture.componentInstance.ngOnInit();
    expect(fixture.componentInstance.state).toBe('invalid');
    auth.verifyEmail.and.returnValue(throwError(() => new HttpErrorResponse({ status: 503 })));
    fixture.componentInstance.ngOnInit();
    expect(fixture.componentInstance.state).toBe('error');
  });

  it('validates the email and shows a generic accepted response', () => {
    const component = fixture.componentInstance;
    component.resend();
    expect(auth.resendVerification).not.toHaveBeenCalled();
    component.resendForm.controls.email.setValue('user@example.test');
    auth.resendVerification.and.returnValue(of({ message: 'accepted' }));
    component.resend();
    expect(auth.resendVerification).toHaveBeenCalledWith('user@example.test');
    expect(component.resendState).toBe('success');
  });

  it('shows an error when the resend fails', () => {
    fixture.componentInstance.resendForm.controls.email.setValue('user@example.test');
    auth.resendVerification.and.returnValue(throwError(() => new HttpErrorResponse({ status: 500 })));
    fixture.componentInstance.resend();
    expect(fixture.componentInstance.resendState).toBe('error');
  });
});
