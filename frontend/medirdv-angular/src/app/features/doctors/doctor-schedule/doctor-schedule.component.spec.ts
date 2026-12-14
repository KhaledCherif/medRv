import { HttpErrorResponse } from '@angular/common/http';
import { FormBuilder } from '@angular/forms';
import { of, throwError } from 'rxjs';
import { DoctorScheduleService } from '../../../core/scheduling/doctor-schedule.service';
import { Schedule } from '../../../core/scheduling/scheduling-api.models';
import { SessionService } from '../../../core/auth/session.service';
import { ToastService } from '../../../core/toast/toast.service';
import { DoctorScheduleComponent } from './doctor-schedule.component';

describe('DoctorScheduleComponent', () => {
  let session: SessionService;
  let api: jasmine.SpyObj<DoctorScheduleService>;
  let component: DoctorScheduleComponent;
  let toasts: ToastService;
  const schedule = (status: 'FREE' | 'PENDING' | 'BOOKED'): Schedule => ({ scheduleId: 'schedule', doctorId: 'doctor', timezone: 'Africa/Tunis', slots: [
    { slotId: 'slot', doctorId: 'doctor', startAt: '2030-01-02T10:00:00.000Z', endAt: '2030-01-02T10:30:00.000Z', status }
  ] });

  beforeEach(() => {
    session = new SessionService();
    session.start({ userId: 'doctor-user', accessToken: 'doctor-token', tokenType: 'Bearer', expiresIn: 900, roles: ['DOCTOR'] });
    api = jasmine.createSpyObj<DoctorScheduleService>('DoctorScheduleService', ['list', 'create', 'update', 'delete', 'isUncertain', 'markUncertain', 'acknowledge']);
    api.isUncertain.and.returnValue(false);
    api.list.and.returnValue(of([]));
    toasts = new ToastService();
    component = new DoctorScheduleComponent(new FormBuilder(), api, session, toasts);
    component.load();
  });

  it('rejects invalid and overlapping intervals before making a request', () => {
    component.newSchedule();
    component.previewReady = true;
    component.slots.at(0).setValue({ start: '2030-01-02T10:00', end: '2030-01-02T09:00' });
    component.save();
    expect(api.create).not.toHaveBeenCalled();
    component.slots.at(0).setValue({ start: '2030-01-02T10:00', end: '2030-01-02T11:00' });
    component.addSlot();
    component.slots.at(1).setValue({ start: '2030-01-02T10:30', end: '2030-01-02T11:30' });
    component.save();
    expect(component.errorMessage).toContain('chevaucher');
    expect(api.create).not.toHaveBeenCalled();
  });

  it('never offers edits or deletes for pending or booked schedules', () => {
    expect(component.canChange(schedule('FREE'))).toBeTrue();
    expect(component.canChange(schedule('PENDING'))).toBeFalse();
    expect(component.canChange(schedule('BOOKED'))).toBeFalse();
    component.edit(schedule('BOOKED'));
    component.deleteCandidate = schedule('PENDING');
    component.confirmDelete();
    expect(component.showForm).toBeFalse();
    expect(api.delete).not.toHaveBeenCalled();
  });

  it('rejects past slots and explains server time rejection', () => {
    component.newSchedule();
    component.previewReady = true;
    component.slots.at(0).setValue({ start: '2000-01-02T10:00', end: '2000-01-02T10:30' });
    component.save();
    expect(api.create).not.toHaveBeenCalled();
    expect(component.errorMessage).toContain('futur');
    api.create.and.returnValue(throwError(() => new HttpErrorResponse({ status: 400, error: { code: 'SLOT_IN_PAST' } })));
    component.slots.at(0).setValue({ start: '2030-01-02T10:00', end: '2030-01-02T10:30' });
    component.save();
    expect(toasts.toasts[0]).toEqual(jasmine.objectContaining({ kind: 'error', title: 'Créneau dans le passé' }));
    expect(toasts.toasts[0].detail).toContain('futur');
    expect(component.errorMessage).toBeUndefined();
  });

  it('announces a saved schedule and a deleted schedule with success toasts', () => {
    api.create.and.returnValue(of(schedule('FREE')));
    api.delete.and.returnValue(of(undefined));
    component.newSchedule();
    component.previewReady = true;
    component.slots.at(0).setValue({ start: '2030-01-02T10:00', end: '2030-01-02T10:30' });
    component.save();
    expect(toasts.toasts.map(toast => [toast.kind, toast.title])).toEqual([['success', 'Disponibilités enregistrées']]);
    component.deleteCandidate = schedule('FREE');
    component.confirmDelete();
    expect(toasts.toasts.map(toast => toast.title)).withContext('the newest schedule result replaces the last').toEqual(['Disponibilités supprimées']);
    toasts.toasts.forEach(toast => toasts.dismiss(toast.id));
  });

  it('reports a conflict as an error toast, not as a form message', () => {
    api.create.and.returnValue(throwError(() => new HttpErrorResponse({ status: 409 })));
    component.newSchedule();
    component.previewReady = true;
    component.slots.at(0).setValue({ start: '2030-01-02T10:00', end: '2030-01-02T10:30' });
    component.save();
    expect(toasts.toasts[0]).toEqual(jasmine.objectContaining({ kind: 'error', title: 'Créneaux en conflit' }));
    expect(component.errorMessage).toBeUndefined();
    api.create.and.returnValue(of(schedule('FREE')));
    component.save();
    expect(toasts.toasts.map(toast => toast.title)).withContext('the success replaces the conflict').toEqual(['Disponibilités enregistrées']);
    toasts.toasts.forEach(toast => toasts.dismiss(toast.id));
  });

  it('blocks further attempts after an uncertain create until the list is reloaded and reviewed', () => {
    api.create.and.returnValue(throwError(() => new HttpErrorResponse({ status: 0 })));
    component.newSchedule();
    component.previewReady = true;
    component.slots.at(0).setValue({ start: '2030-01-02T10:00', end: '2030-01-02T10:30' });
    component.save();
    expect(component.needsReview).toBeTrue();
    expect(toasts.toasts.length).withContext('the review panel already says it').toBe(0);
    expect(api.markUncertain).toHaveBeenCalledWith('doctor-user');
    component.save();
    expect(api.create).toHaveBeenCalledTimes(1);
    api.isUncertain.and.returnValue(true);
    component.load();
    expect(component.reviewed).toBeTrue();
    component.acknowledge();
    expect(api.acknowledge).toHaveBeenCalledWith('doctor-user');
    expect(component.needsReview).toBeFalse();
  });

  it('preserves the original schedule timezone when editing', () => {
    const existing = schedule('FREE');
    api.update.and.returnValue(of(existing));
    component.edit(existing);
    component.save();
    expect(api.update.calls.mostRecent().args[2].timezone).toBe('Africa/Tunis');
    expect(api.update.calls.mostRecent().args[2].slots[0].startAt).toBe(existing.slots[0].startAt);
  });

  it('generates a preview from multiple work periods and sends explicit slots', () => {
    api.create.and.returnValue(of(schedule('FREE')));
    component.newSchedule();
    component.periodForm.patchValue({ date: '2030-01-02', duration: 30 });
    component.periods.at(0).setValue({ start: '09:00', end: '10:00' });
    component.addPeriod();
    component.periods.at(1).setValue({ start: '11:00', end: '12:00' });
    component.generatePreview();
    expect(component.previewReady).toBeTrue();
    expect(component.slots.length).toBe(4);
    component.save();
    expect(api.create.calls.mostRecent().args[1].slots.length).toBe(4);
    expect(api.create.calls.mostRecent().args[1].slots[0].endAt).toBe(new Date('2030-01-02T09:30').toISOString());
  });

  it('rejects leftover time and invalidates the preview when the period changes', () => {
    component.newSchedule();
    component.periodForm.patchValue({ date: '2030-01-02', duration: 30 });
    component.periods.at(0).setValue({ start: '09:00', end: '10:10' });
    component.generatePreview();
    expect(component.previewReady).toBeFalse();
    expect(component.errorMessage).toContain('10 minute');
    component.periods.at(0).setValue({ start: '09:00', end: '10:00' });
    component.generatePreview();
    expect(component.previewReady).toBeTrue();
    component.periods.at(0).patchValue({ end: '10:30' });
    expect(component.previewReady).toBeFalse();
  });

  it('rejects overlapping work periods and past generated slots', () => {
    component.newSchedule();
    component.periodForm.patchValue({ date: '2030-01-02', duration: 30 });
    component.periods.at(0).setValue({ start: '09:00', end: '10:00' });
    component.addPeriod();
    component.periods.at(1).setValue({ start: '09:30', end: '10:30' });
    component.generatePreview();
    expect(component.previewReady).toBeFalse();
    expect(component.errorMessage).toContain('chevaucher');
    component.removePeriod(1);
    component.periodForm.patchValue({ date: '2000-01-02' });
    component.generatePreview();
    expect(component.errorMessage).toContain('futur');
  });

  it('asks a doctor without a profile to complete it instead of refusing access', () => {
    api.list.and.returnValue(throwError(() => new HttpErrorResponse({ status: 403, error: { code: 'PROFILE_REQUIRED', message: 'Complete your doctor profile first.' } })));
    component.load();
    expect(component.state).toBe('profile-required');
  });
});
