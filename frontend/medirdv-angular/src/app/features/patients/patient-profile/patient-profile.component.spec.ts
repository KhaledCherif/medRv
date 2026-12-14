import { HttpErrorResponse } from '@angular/common/http';
import { FormBuilder } from '@angular/forms';
import { Subject, of, throwError } from 'rxjs';
import { BookingContextService } from '../../../core/appointments/booking-context.service';
import { PatientProfileService } from '../../../core/profiles/patient-profile.service';
import { SessionService } from '../../../core/auth/session.service';
import { ToastService } from '../../../core/toast/toast.service';
import { PatientProfileComponent } from './patient-profile.component';

describe('PatientProfileComponent', () => {
  let component: PatientProfileComponent;
  let service: jasmine.SpyObj<PatientProfileService>;
  let session: SessionService;
  let toasts: ToastService;
  const profile = { patientId: 'patient', firstName: 'Alice', lastName: 'Martin', phone: '123' };

  beforeEach(() => {
    session = new SessionService();
    session.start({ userId: 'patient', accessToken: 'token', tokenType: 'Bearer', expiresIn: 900, roles: ['PATIENT'] });
    service = jasmine.createSpyObj<PatientProfileService>('PatientProfileService', ['get', 'create', 'update']);
    toasts = new ToastService();
    component = new PatientProfileComponent(new FormBuilder(), service, session, new BookingContextService(), toasts);
  });

  afterEach(() => toasts.toasts.forEach(toast => toasts.dismiss(toast.id)));

  it('offers setup on 404 and validates names before creating a profile', () => {
    service.get.and.returnValue(throwError(() => new HttpErrorResponse({ status: 404 })));
    component.load();
    expect(component.isNew).toBeTrue();
    component.save();
    expect(service.create).not.toHaveBeenCalled();
    service.create.and.returnValue(of(profile));
    component.form.patchValue({ firstName: 'Alice', lastName: 'Martin' });
    component.save();
    expect(service.create.calls.mostRecent().args[1]).toEqual({ firstName: 'Alice', lastName: 'Martin' });
    expect(component.isNew).toBeFalse();
  });

  it('shows the saved number and does not resend it when unchanged', () => {
    service.get.and.returnValue(of({ ...profile, insuranceNumber: 'DEMO-ACTIVE' }));
    service.update.and.returnValue(of({ ...profile, phone: '456', insuranceNumber: 'DEMO-ACTIVE' }));
    component.load();
    expect(component.form.controls.insuranceNumber.value).toBe('DEMO-ACTIVE');
    component.form.patchValue({ phone: '456' });
    component.save();
    expect(service.update.calls.mostRecent().args[1]).toEqual({ phone: '456' });
    expect(component.form.controls.insuranceNumber.value).toBe('DEMO-ACTIVE');
  });

  it('sends a replacement number for verification', () => {
    service.get.and.returnValue(of({ ...profile, insuranceNumber: 'DEMO-ACTIVE' }));
    service.update.and.returnValue(of({ ...profile, insuranceNumber: 'NEW-ACTIVE' }));
    component.load(); component.form.patchValue({ insuranceNumber: 'NEW-ACTIVE' }); component.save();
    expect(service.update.calls.mostRecent().args[1]).toEqual({ insuranceNumber: 'NEW-ACTIVE' });
    expect(component.form.controls.insuranceNumber.value).toBe('NEW-ACTIVE');
  });

  it('explains failed insurance checks and lets the patient save other fields separately', () => {
    service.get.and.returnValue(of(profile));
    service.update.and.returnValues(throwError(() => new HttpErrorResponse({ status: 503, error: { code: 'MEMBERSHIP_VERIFICATION_UNAVAILABLE' } })), of({ ...profile, phone: '456' }));
    component.load();
    component.form.patchValue({ phone: '456', insuranceNumber: 'DEMO-UNAVAILABLE' });
    component.save();
    expect(component.errorMessage).toContain('indisponible');
    component.form.patchValue({ insuranceNumber: '' });
    component.save();
    expect(service.update.calls.mostRecent().args[1]).toEqual({ phone: '456' });
    expect(toasts.toasts.map(toast => [toast.kind, toast.title])).toEqual([['success', 'Votre profil est à jour']]);
  });

  it('explains when another account already uses the number', () => {
    service.get.and.returnValue(of(profile));
    service.update.and.returnValue(throwError(() => new HttpErrorResponse({ status: 409, error: { code: 'INSURANCE_NUMBER_IN_USE' } })));
    component.load(); component.form.patchValue({ insuranceNumber: 'DEMO-ACTIVE' }); component.save();
    expect(component.errorMessage).toContain('autre compte');
  });

  it('offers no reload action once the person has left the page', () => {
    service.get.and.returnValue(of(profile));
    const pending = new Subject<never>();
    service.update.and.returnValue(pending);
    component.load();
    component.form.patchValue({ phone: '456' });
    component.save();
    component.ngOnDestroy();
    pending.error(new HttpErrorResponse({ status: 500 }));
    expect(toasts.toasts[0]).toEqual(jasmine.objectContaining({ kind: 'uncertain', title: 'Enregistrement à vérifier' }));
    expect(toasts.toasts[0].action).toBeUndefined();
    toasts.toasts.forEach(toast => toasts.dismiss(toast.id));
  });

  it('reports an unconfirmed save as a toast that reloads the profile', () => {
    service.get.and.returnValue(of(profile));
    service.update.and.returnValues(throwError(() => new HttpErrorResponse({ status: 500 })), of({ ...profile, phone: '456' }));
    component.load();
    component.form.patchValue({ phone: '456' });
    component.save();
    expect(component.errorMessage).toBeUndefined();
    const toast = toasts.toasts[0];
    expect(toast).toEqual(jasmine.objectContaining({ kind: 'uncertain', title: 'Enregistrement à vérifier' }));
    expect(toast.action?.label).toBe('Actualiser');
    component.form.patchValue({ phone: '456' });
    component.save();
    expect(toasts.toasts.map(item => item.title)).withContext('a new save replaces the stale warning').toEqual(['Votre profil est à jour']);
    toasts.runAction(toast);
    expect(service.get).toHaveBeenCalledTimes(2);
  });

  it('does not access a profile without a patient session', () => {
    session.clear();
    component.load();
    expect(component.state).toBe('signed-out');
    expect(service.get).not.toHaveBeenCalled();
  });
});
