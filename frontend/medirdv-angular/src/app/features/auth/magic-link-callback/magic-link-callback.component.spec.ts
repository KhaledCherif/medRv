import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { ActivatedRoute } from '@angular/router';
import { HttpClientTestingModule } from '@angular/common/http/testing';
import { RouterTestingModule } from '@angular/router/testing';
import { convertToParamMap } from '@angular/router';
import { MagicLinkCallbackComponent } from './magic-link-callback.component';
import { SessionService } from '../../../core/auth/session.service';
import { ReactiveFormsModule } from '@angular/forms';
import { Location } from '@angular/common';

describe('MagicLinkCallbackComponent', () => {
  let fixture: ComponentFixture<MagicLinkCallbackComponent>;
  let component: MagicLinkCallbackComponent;
  let session: SessionService;

  beforeEach(() => {
    TestBed.configureTestingModule({ declarations: [MagicLinkCallbackComponent], imports: [HttpClientTestingModule, RouterTestingModule, ReactiveFormsModule], providers: [{ provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: convertToParamMap({ token: 'one-time-token' }) } } }] });
    fixture = TestBed.createComponent(MagicLinkCallbackComponent);
    component = fixture.componentInstance;
    session = TestBed.inject(SessionService);
  });

  it('starts a session after consuming the access token', fakeAsync(() => {
    const location = TestBed.inject(Location);
    spyOn(location, 'replaceState');
    component.ngOnInit();
    expect(location.replaceState).toHaveBeenCalledWith('/auth/magic-link');
    tick(650);

    expect(component.state).toBe('success');
    expect(component.profileState).toBe('missing');
    expect(session.current?.accessToken).toBe('mock-access-token');
  }));

  it('prompts a doctor without a profile to complete setup', fakeAsync(() => {
    const route = TestBed.inject(ActivatedRoute);
    Object.defineProperty(route.snapshot, 'queryParamMap', { value: convertToParamMap({ token: 'demo-doctor' }) });
    component.ngOnInit();
    tick(650);
    expect(component.isDoctor).toBeTrue();
    expect(component.profileState).toBe('missing');
  }));

  it('starts a session only after the MFA challenge succeeds', fakeAsync(() => {
    const route = TestBed.inject(ActivatedRoute);
    Object.defineProperty(route.snapshot, 'queryParamMap', { value: convertToParamMap({ token: 'demo-mfa' }) });
    component.ngOnInit(); tick(650);
    expect(component.state).toBe('mfa'); expect(session.current).toBeUndefined();
    component.mfaCode.setValue('000000'); component.verifyMfa(); tick(400);
    expect(component.state).toBe('mfa'); expect(session.current).toBeUndefined(); expect(component.mfaError).toBeTruthy();
    component.mfaCode.setValue('123456'); component.verifyMfa(); tick(400);
    expect(component.state).toBe('success'); expect(session.current?.accessToken).toBe('mock-access-token');
    expect(component.profileState).toBe('missing');
  }));

  it('submits the MFA form without navigating away', () => {
    fixture.detectChanges();
    component.state = 'mfa';
    fixture.detectChanges();
    spyOn(component, 'verifyMfa');
    const event = new Event('submit', { bubbles: true, cancelable: true });
    fixture.nativeElement.querySelector('form').dispatchEvent(event);
    expect(event.defaultPrevented).toBeTrue();
    expect(component.verifyMfa).toHaveBeenCalled();
  });

  it('rejects invalid codes and expired challenges without starting a session', fakeAsync(() => {
    const route = TestBed.inject(ActivatedRoute);
    Object.defineProperty(route.snapshot, 'queryParamMap', { value: convertToParamMap({ token: 'demo-mfa' }) });
    component.ngOnInit(); tick(650);
    component.mfaCode.setValue('12a456'); component.verifyMfa();
    expect(component.mfaCode.invalid).toBeTrue(); expect(session.current).toBeUndefined();
    tick(300000); component.mfaCode.setValue('123456'); component.verifyMfa();
    expect(component.mfaError).toContain('expiré'); expect(session.current).toBeUndefined();
  }));
});
