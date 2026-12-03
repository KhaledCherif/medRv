import { HttpErrorResponse } from '@angular/common/http';
import { FormBuilder } from '@angular/forms';
import { of, throwError } from 'rxjs';
import { DoctorEditorService } from '../../../core/profiles/doctor-editor.service';
import { DoctorProfile, SpecialtyRef } from '../../../core/profiles/profile-api.models';
import { SessionService } from '../../../core/auth/session.service';
import { DoctorEditorComponent } from './doctor-editor.component';

describe('DoctorEditorComponent', () => {
  let session: SessionService;
  let editor: jasmine.SpyObj<DoctorEditorService>;
  let component: DoctorEditorComponent;
  const specialty: SpecialtyRef = { specialtyId: 'specialty', name: 'Cardiologie' };
  const profile: DoctorProfile = { doctorId: 'doctor', displayName: 'Dr Demo', bio: 'Présentation', phone: '123', specialties: [specialty], timezone: 'Africa/Tunis' };

  beforeEach(() => {
    session = new SessionService();
    session.start({ accessToken: 'doctor-token', tokenType: 'Bearer', expiresIn: 900, userId: 'user', roles: ['DOCTOR'] });
    editor = jasmine.createSpyObj<DoctorEditorService>('DoctorEditorService', ['get', 'specialties', 'save']);
    editor.specialties.and.returnValue(of([specialty]));
    component = new DoctorEditorComponent(new FormBuilder(), editor, session);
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
  });

  it('preserves omitted values and sends explicitly cleared specialties', () => {
    editor.get.and.returnValue(of(profile));
    editor.save.and.returnValue(of({ ...profile, specialties: [] }));
    component.load();
    component.setSpecialty('specialty', false);
    component.save();
    expect(editor.save.calls.mostRecent().args[1]).toEqual({ displayName: 'Dr Demo', specialtyIds: [] });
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
