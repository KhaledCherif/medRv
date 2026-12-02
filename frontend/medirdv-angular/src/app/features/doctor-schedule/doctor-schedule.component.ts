import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit } from '@angular/core';
import { FormBuilder, Validators } from '@angular/forms';
import { DoctorScheduleService } from '../../core/doctor-schedule.service';
import { Schedule, ScheduleInput } from '../../core/scheduling-api.models';
import { SessionService } from '../../core/session.service';

type State = 'loading' | 'signed-out' | 'forbidden' | 'error' | 'ready';

@Component({ selector: 'app-doctor-schedule', templateUrl: './doctor-schedule.component.html' })
export class DoctorScheduleComponent implements OnInit {
  state: State = 'loading';
  schedules: Schedule[] = [];
  editing?: Schedule;
  showForm = false;
  saving = false;
  errorMessage?: string;
  successMessage?: string;
  needsReview = false;
  reviewed = false;
  dateFilter = '';
  deleteCandidate?: Schedule;
  readonly timezone = Intl.DateTimeFormat().resolvedOptions().timeZone;
  readonly labels = { FREE: 'Libre', PENDING: 'En attente', BOOKED: 'Réservé' };
  readonly form = this.fb.group({ slots: this.fb.array([this.newSlot()]) });

  constructor(private readonly fb: FormBuilder, private readonly schedulesApi: DoctorScheduleService, private readonly session: SessionService) {}

  get slots() { return this.form.controls.slots; }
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
    this.errorMessage = undefined; this.successMessage = undefined; this.showForm = true;
  }

  edit(schedule: Schedule): void {
    if (!this.canChange(schedule) || this.needsReview || this.saving) return;
    this.editing = schedule;
    this.slots.clear();
    schedule.slots.forEach(slot => this.slots.push(this.newSlot(this.localValue(slot.startAt), this.localValue(slot.endAt))));
    this.errorMessage = undefined; this.successMessage = undefined; this.showForm = true;
  }

  addSlot(): void { this.slots.push(this.newSlot()); }
  removeSlot(index: number): void { if (this.slots.length > 1) this.slots.removeAt(index); }
  canChange(schedule: Schedule): boolean { return schedule.slots.length > 0 && schedule.slots.every(slot => slot.status === 'FREE'); }
  visibleSlots(schedule: Schedule) { return schedule.slots.filter(slot => !this.dateFilter || this.localValue(slot.startAt).slice(0, 10) === this.dateFilter); }
  get hasVisibleSlots(): boolean { return this.schedules.some(schedule => this.visibleSlots(schedule).length > 0); }

  save(): void {
    const session = this.session.current;
    if (!session || this.saving || this.needsReview || !this.showForm) return;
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
    const request = this.editing ? this.schedulesApi.update(session, this.editing.scheduleId, input) : this.schedulesApi.create(session, input);
    request.subscribe({
      next: () => { this.saving = false; this.showForm = false; this.successMessage = 'Disponibilités enregistrées.'; this.load(); },
      error: (error: HttpErrorResponse) => { this.saving = false; this.handleMutationError(error, session.userId); }
    });
  }

  confirmDelete(): void {
    const session = this.session.current, schedule = this.deleteCandidate;
    if (!session || !schedule || this.saving || this.needsReview || !this.canChange(schedule)) return;
    this.saving = true; this.errorMessage = undefined;
    this.schedulesApi.delete(session, schedule.scheduleId).subscribe({
      next: () => { this.saving = false; this.deleteCandidate = undefined; this.successMessage = 'Disponibilités supprimées.'; this.load(); },
      error: (error: HttpErrorResponse) => { this.saving = false; this.handleMutationError(error, session.userId); }
    });
  }

  private handleMutationError(error: HttpErrorResponse, userId: string): void {
    if (error.status === 401 || error.status === 403) { this.accessError(error, 'ready'); return; }
    if (error.status === 409) { this.errorMessage = 'Conflit : un créneau existe déjà ou une réservation empêche ce changement. Actualisez la liste.'; return; }
    if (error.status === 400 && error.error?.code === 'SLOT_IN_PAST') { this.errorMessage = 'Chaque créneau doit commencer dans le futur. Vérifiez les horaires et réessayez.'; return; }
    if (error.status === 0 || error.status >= 500) {
      this.schedulesApi.markUncertain(userId); this.needsReview = true; this.reviewed = false; this.dateFilter = '';
      this.errorMessage = 'Nous ne pouvons pas confirmer le résultat. Actualisez et vérifiez la liste avant toute nouvelle modification.'; return;
    }
    this.errorMessage = 'Modification refusée. Vérifiez les informations et actualisez la liste si nécessaire.';
  }

  private accessError(error: HttpErrorResponse, fallback: State): void {
    if (error.status === 401) { this.session.clear(); this.state = 'signed-out'; }
    else if (error.status === 403) this.state = 'forbidden';
    else this.state = fallback;
  }

  private newSlot(start = '', end = '') { return this.fb.nonNullable.group({ start: [start, Validators.required], end: [end, Validators.required] }); }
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
