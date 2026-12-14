import { HttpErrorResponse } from '@angular/common/http';
import { FormBuilder } from '@angular/forms';
import { Subject, of, throwError } from 'rxjs';
import { DoctorEditorService } from '../../../core/profiles/doctor-editor.service';
import { DoctorProfile, SpecialtyRef } from '../../../core/profiles/profile-api.models';
import { SessionService } from '../../../core/auth/session.service';
import { ToastService } from '../../../core/toast/toast.service';
import { DoctorEditorComponent } from './doctor-editor.component';

describe('DoctorEditorComponent', () => {
  let session: SessionService;
  let editor: jasmine.SpyObj<DoctorEditorService>;
  let component: DoctorEditorComponent;
  let toasts: ToastService;
  const specialty: SpecialtyRef = { specialtyId: 'specialty', name: 'Cardiologie' };
  const profile: DoctorProfile = { doctorId: 'doctor', displayName: 'Dr Demo', bio: 'Présentation', phone: '123', specialties: [specialty], timezone: 'Africa/Tunis' };

  beforeEach(() => {
    session = new SessionService();
    session.start({ accessToken: 'doctor-token', tokenType: 'Bearer', expiresIn: 900, userId: 'user', roles: ['DOCTOR'] });
    editor = jasmine.createSpyObj<DoctorEditorService>('DoctorEditorService', ['get', 'specialties', 'save']);
    editor.specialties.and.returnValue(of([specialty]));
    toasts = new ToastService();
    component = new DoctorEditorComponent(new FormBuilder(), editor, session, toasts);
  });

  it('shows setup on 404 and requires a nonblank name', () => {
    editor.get.and.returnValue(throwError(() => new HttpErrorResponse({ status: 404 })));
    component.load();
    expect(component.state).toBe('ready');
    component.form.patchValue({ displayName: '   ' });
    component.save();
    expect(editor.save).not.toHaveBeenCalled();
    editor.save.and.returnValue(of(profile));
    component.form.patchValue({ displayName: 'Dr Demo' });
    component.setSpecialty('specialty', true);
    component.save();
    expect(editor.save.calls.mostRecent().args[1]).toEqual({ displayName: 'Dr Demo', specialtyIds: ['specialty'] });
    expect(toasts.toasts.map(toast => [toast.kind, toast.title])).toEqual([['success', 'Votre profil est à jour']]);
    toasts.toasts.forEach(toast => toasts.dismiss(toast.id));
  });

  it('preserves omitted values and sends explicitly cleared specialties', () => {
    editor.get.and.returnValue(of(profile));
    editor.save.and.returnValue(of({ ...profile, specialties: [] }));
    component.load();
    component.setSpecialty('specialty', false);
    component.save();
    expect(editor.save.calls.mostRecent().args[1]).toEqual({ displayName: 'Dr Demo', specialtyIds: [] });
  });

  it('offers no reload action once the person has left the page', () => {
    editor.get.and.returnValue(of(profile));
    const pending = new Subject<never>();
    editor.save.and.returnValue(pending);
    component.load();
    
    component.save();
    component.ngOnDestroy();
    pending.error(new HttpErrorResponse({ status: 500 }));
    expect(toasts.toasts[0]).toEqual(jasmine.objectContaining({ kind: 'uncertain', title: 'Enregistrement à vérifier' }));
    expect(toasts.toasts[0].action).toBeUndefined();
    toasts.toasts.forEach(toast => toasts.dismiss(toast.id));
  });

  it('reports an unconfirmed save as a toast that reloads the profile', () => {
    editor.get.and.returnValue(of(profile));
    editor.save.and.returnValue(throwError(() => new HttpErrorResponse({ status: 0 })));
    component.load();
    component.save();
    const toast = toasts.toasts[0];
    expect(toast).toEqual(jasmine.objectContaining({ kind: 'uncertain', title: 'Enregistrement à vérifier' }));
    toasts.runAction(toast);
    expect(editor.get).toHaveBeenCalledTimes(2);
  });

  it('does not offer an editor if the specialty catalog fails', () => {
    editor.get.and.returnValue(of(profile));
    editor.specialties.and.returnValue(throwError(() => new HttpErrorResponse({ status: 503 })));
    component.load();
    expect(component.state).toBe('error');
    expect(editor.save).not.toHaveBeenCalled();
  });

  it('rejects non-doctor sessions before loading', () => {
    session.start({ accessToken: 'patient-token', tokenType: 'Bearer', expiresIn: 900, userId: 'patient', roles: ['PATIENT'] });
    component.load();
    expect(component.state).toBe('forbidden');
    expect(editor.get).not.toHaveBeenCalled();
  });
});
