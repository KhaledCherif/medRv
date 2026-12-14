import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { DoctorScheduleService } from '../../../core/scheduling/doctor-schedule.service';
import { Schedule, ScheduleInput } from '../../../core/scheduling/scheduling-api.models';
import { SessionService } from '../../../core/auth/session.service';
import { ToastService } from '../../../core/toast/toast.service';
import { isProfileRequired } from '../../shared/profile-required/profile-required.component';

/** Every save or delete result shares one toast: the newest replaces the last. */
const SCHEDULE_TOAST = 'schedule';

type State = 'loading' | 'signed-out' | 'forbidden' | 'profile-required' | 'error' | 'ready';

@Component({ selector: 'app-doctor-schedule', templateUrl: './doctor-schedule.component.html' })
export class DoctorScheduleComponent implements OnInit {
  state: State = 'loading';
  schedules: Schedule[] = [];
  editing?: Schedule;
  showForm = false;
  saving = false;
  errorMessage?: string;
  needsReview = false;
  reviewed = false;
  dateFilter = '';
  deleteCandidate?: Schedule;
  readonly timezone = Intl.DateTimeFormat().resolvedOptions().timeZone;
  readonly labels = { FREE: 'Libre', PENDING: 'En attente', BOOKED: 'Réservé' };
  readonly form = this.fb.group({ slots: this.fb.array([this.newSlot()]) });
  readonly periodForm = this.fb.group({ date: this.fb.nonNullable.control('', Validators.required), duration: this.fb.nonNullable.control(30, [Validators.required, Validators.min(1), Validators.max(480)]), periods: this.fb.array([this.newPeriod()]) });
  previewReady = false;
  weekStart = this.startOfDay(new Date());

  constructor(private readonly fb: FormBuilder, private readonly schedulesApi: DoctorScheduleService, private readonly session: SessionService, private readonly toasts: ToastService) {
    this.periodForm.valueChanges.subscribe(() => { this.previewReady = false; });
  }

  get slots() { return this.form.controls.slots; }
  get periods() { return this.periodForm.controls.periods; }
  ngOnInit(): void { this.load(); }

  load(): void {
    const session = this.session.current;
    if (!session) { this.state = 'signed-out'; return; }
    if (!session.roles.includes('DOCTOR')) { this.state = 'forbidden'; return; }
    this.state = 'loading';
    this.schedulesApi.list(session).subscribe({
      next: schedules => {
        this.schedules = schedules;
        this.needsReview = this.schedulesApi.isUncertain(session.userId);
        if (this.needsReview) this.dateFilter = '';
        this.reviewed = this.needsReview;
        this.state = 'ready';
      },
      error: (error: HttpErrorResponse) => this.accessError(error, 'error')
    });
  }

  acknowledge(): void {
    const session = this.session.current;
    if (!session || !this.reviewed) return;
    this.schedulesApi.acknowledge(session.userId);
    this.needsReview = false;
    this.reviewed = false;
    this.showForm = false;
    this.deleteCandidate = undefined;
    this.errorMessage = undefined;
  }

  newSchedule(): void {
    if (this.needsReview || this.saving) return;
    this.editing = undefined;
    this.slots.clear(); this.slots.push(this.newSlot());
    this.periodForm.reset({ date: '', duration: 30 });
    this.periods.clear(); this.periods.push(this.newPeriod());
    this.previewReady = false;
    this.errorMessage = undefined; this.showForm = true;
  }

  edit(schedule: Schedule): void {
    if (!this.canChange(schedule) || this.needsReview || this.saving) return;
    this.editing = schedule;
    this.slots.clear();
    schedule.slots.forEach(slot => this.slots.push(this.newSlot(this.localValue(slot.startAt), this.localValue(slot.endAt))));
    this.errorMessage = undefined; this.showForm = true;
  }

  addSlot(): void { this.slots.push(this.newSlot()); }
  removeSlot(index: number): void { if (this.slots.length > 1) this.slots.removeAt(index); }
  addPeriod(): void { this.periods.push(this.newPeriod()); this.previewReady = false; }
  removePeriod(index: number): void { if (this.periods.length > 1) this.periods.removeAt(index); this.previewReady = false; }
  generatePreview(): void {
    this.errorMessage = undefined;
    this.previewReady = false;
    if (this.periodForm.invalid) { this.periodForm.markAllAsTouched(); this.errorMessage = 'Renseignez la date, la durée et les horaires de chaque période.'; return; }
    const { date, duration } = this.periodForm.getRawValue();
    if (!Number.isInteger(Number(duration)) || Number(duration) < 1 || Number(duration) > 480) { this.errorMessage = 'La durée doit être comprise entre 1 et 480 minutes.'; return; }
    const generated: Array<{ start: Date; end: Date }> = [];
    for (const period of this.periods.getRawValue()) {
      const start = new Date(`${date}T${period.start}`), end = new Date(`${date}T${period.end}`);
      if (!/^\d{2}:\d{2}$/.test(period.start) || !/^\d{2}:\d{2}$/.test(period.end) || !Number.isFinite(start.getTime()) || !Number.isFinite(end.getTime()) || this.localMinute(start) !== `${date}T${period.start}` || this.localMinute(end) !== `${date}T${period.end}` || start >= end) {
        this.errorMessage = 'Vérifiez les horaires : chaque début doit précéder la fin sur la même journée.'; return;
      }
      if (this.isAmbiguous(start) || this.isAmbiguous(end) || start.getTimezoneOffset() !== end.getTimezoneOffset()) { this.errorMessage = 'Cette période traverse un changement d’heure. Choisissez des horaires non ambigus.'; return; }
      const durationMs = Number(duration) * 60000, length = end.getTime() - start.getTime();
      if (length % durationMs !== 0) { this.errorMessage = `La période ${period.start}–${period.end} laisse ${length / 60000 % Number(duration)} minute(s) inutilisée(s). Ajustez les horaires ou la durée.`; return; }
      for (let time = start.getTime(); time < end.getTime(); time += durationMs) generated.push({ start: new Date(time), end: new Date(time + durationMs) });
    }
    generated.sort((a, b) => a.start.getTime() - b.start.getTime());
    if (generated.some((slot, index) => index > 0 && slot.start < generated[index - 1].end)) { this.errorMessage = 'Les périodes ne doivent pas se chevaucher.'; return; }
    if (generated.some(slot => slot.start.getTime() <= Date.now())) { this.errorMessage = 'Chaque créneau doit commencer dans le futur.'; return; }
    this.slots.clear(); generated.forEach(slot => this.slots.push(this.newSlot(this.localMinute(slot.start), this.localMinute(slot.end))));
    this.previewReady = true;
  }
  get weekDays(): Date[] { return Array.from({ length: 7 }, (_, i) => { const day = new Date(this.weekStart); day.setDate(day.getDate() + i); return day; }); }
  dayLabel(day: Date): string { return day.toLocaleDateString('fr-FR', { weekday: 'short', day: '2-digit', month: '2-digit' }); }
  changeWeek(amount: number): void { const date = new Date(this.weekStart); date.setDate(date.getDate() + amount * 7); this.weekStart = date; }
  slotsForDay(day: Date) { const key = this.localMinute(day).slice(0, 10); return this.schedules.flatMap(schedule => schedule.slots).filter(slot => this.localValue(slot.startAt).slice(0, 10) === key).sort((a, b) => Date.parse(a.startAt) - Date.parse(b.startAt)); }
  showDay(day: Date): void { this.dateFilter = this.localMinute(day).slice(0, 10); }
  canChange(schedule: Schedule): boolean { return schedule.slots.length > 0 && schedule.slots.every(slot => slot.status === 'FREE'); }
  visibleSlots(schedule: Schedule) { return schedule.slots.filter(slot => !this.dateFilter || this.localValue(slot.startAt).slice(0, 10) === this.dateFilter); }
  get hasVisibleSlots(): boolean { return this.schedules.some(schedule => this.visibleSlots(schedule).length > 0); }

  save(): void {
    const session = this.session.current;
    if (!session || this.saving || this.needsReview || !this.showForm || (!this.editing && !this.previewReady)) return;
    this.errorMessage = undefined;
    const values = this.slots.getRawValue();
    if (this.form.invalid) { this.form.markAllAsTouched(); this.errorMessage = 'Renseignez le début et la fin de chaque créneau.'; return; }
    const intervals = values.map(value => ({ start: new Date(value.start), end: new Date(value.end), raw: value }));
    if (intervals.some(item => !Number.isFinite(item.start.getTime()) || !Number.isFinite(item.end.getTime()) || this.localMinute(item.start) !== item.raw.start.slice(0, 16) || this.localMinute(item.end) !== item.raw.end.slice(0, 16) || item.start >= item.end)) {
      this.errorMessage = 'Vérifiez les dates et heures : chaque début doit précéder la fin et correspondre à une heure locale valide.'; return;
    }
    if (intervals.some(item => item.start.getTime() <= Date.now())) {
      this.errorMessage = 'Chaque créneau doit commencer dans le futur.'; return;
    }
    if (intervals.some(item => this.isAmbiguous(item.start) || this.isAmbiguous(item.end))) {
      this.errorMessage = 'Une heure choisie existe deux fois lors du changement d’heure. Choisissez une heure non ambiguë.'; return;
    }
    const ordered = [...intervals].sort((a, b) => a.start.getTime() - b.start.getTime());
    if (ordered.some((item, index) => index > 0 && item.start < ordered[index - 1].end)) { this.errorMessage = 'Les créneaux ne doivent pas se chevaucher.'; return; }
    const input: ScheduleInput = { timezone: this.editing?.timezone ?? this.timezone, slots: intervals.map(item => ({ startAt: item.start.toISOString(), endAt: item.end.toISOString() })) };
    this.saving = true;
    this.toasts.dismissKey(SCHEDULE_TOAST);
    const request = this.editing ? this.schedulesApi.update(session, this.editing.scheduleId, input) : this.schedulesApi.create(session, input);
    request.subscribe({
      next: () => { this.saving = false; this.showForm = false; this.weekStart = this.startOfDay(ordered[0].start); this.dateFilter = ''; this.toasts.success('Disponibilités enregistrées', undefined, SCHEDULE_TOAST); this.load(); },
      error: (error: HttpErrorResponse) => { this.saving = false; this.handleMutationError(error, session.userId); }
    });
  }

  confirmDelete(): void {
    const session = this.session.current, schedule = this.deleteCandidate;
    if (!session || !schedule || this.saving || this.needsReview || !this.canChange(schedule)) return;
    this.saving = true; this.errorMessage = undefined; this.toasts.dismissKey(SCHEDULE_TOAST);
    this.schedulesApi.delete(session, schedule.scheduleId).subscribe({
      next: () => { this.saving = false; this.deleteCandidate = undefined; this.toasts.success('Disponibilités supprimées', undefined, SCHEDULE_TOAST); this.load(); },
      error: (error: HttpErrorResponse) => { this.saving = false; this.handleMutationError(error, session.userId); }
    });
  }

  private handleMutationError(error: HttpErrorResponse, userId: string): void {
    if (error.status === 401 || error.status === 403) { this.accessError(error, 'ready'); return; }
    if (error.status === 409) { this.toasts.error('Créneaux en conflit', 'Un créneau existe déjà ou une réservation empêche ce changement. Actualisez la liste.', undefined, SCHEDULE_TOAST); return; }
    if (error.status === 400 && error.error?.code === 'SLOT_IN_PAST') { this.toasts.error('Créneau dans le passé', 'Chaque créneau doit commencer dans le futur. Vérifiez les horaires et réessayez.', undefined, SCHEDULE_TOAST); return; }
    if (error.status === 0 || error.status >= 500) {
      // The "Vérification nécessaire" panel carries this outcome and its recovery; no toast on top.
      this.schedulesApi.markUncertain(userId); this.needsReview = true; this.reviewed = false; this.dateFilter = ''; return;
    }
    this.toasts.error('Modification refusée', 'Vérifiez les informations et actualisez la liste si nécessaire.', undefined, SCHEDULE_TOAST);
  }

  private accessError(error: HttpErrorResponse, fallback: State): void {
    if (error.status === 401) { this.session.clear(); this.state = 'signed-out'; }
    else if (isProfileRequired(error)) this.state = 'profile-required';
    else if (error.status === 403) this.state = 'forbidden';
    else this.state = fallback;
  }

  private newSlot(start = '', end = '') { return this.fb.nonNullable.group({ start: [start, Validators.required], end: [end, Validators.required] }); }
  private newPeriod() { return this.fb.nonNullable.group({ start: ['', Validators.required], end: ['', Validators.required] }); }
  private startOfDay(date: Date): Date { const result = new Date(date); result.setHours(0, 0, 0, 0); return result; }
  private localValue(instant: string): string {
    const date = new Date(instant);
    const pad = (value: number, width = 2) => String(value).padStart(width, '0');
    return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}.${pad(date.getMilliseconds(), 3)}`;
  }
  private localMinute(date: Date): string { return this.localValue(date.toISOString()).slice(0, 16); }
  private isAmbiguous(date: Date): boolean {
    const local = this.localValue(date.toISOString());
    for (let minutes = -180; minutes <= 180; minutes += 1) {
      if (minutes && this.localValue(new Date(date.getTime() + minutes * 60000).toISOString()) === local) return true;
    }
    return false;
  }
}
