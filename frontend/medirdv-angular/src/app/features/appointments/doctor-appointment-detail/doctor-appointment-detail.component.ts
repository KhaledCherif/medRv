import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnDestroy, OnInit } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { Subscription } from 'rxjs';
import { APPOINTMENT_STATUS_LABELS, Appointment } from '../../../core/appointments/appointment-api.models';
import { DoctorDashboardService } from '../../../core/appointments/doctor-dashboard.service';
import { DoctorCompletionService } from '../../../core/appointments/doctor-completion.service';
import { DoctorCancellationService } from '../../../core/appointments/doctor-cancellation.service';
import { SessionService } from '../../../core/auth/session.service';
import { ToastService } from '../../../core/toast/toast.service';
import { isProfileRequired } from '../../shared/profile-required/profile-required.component';

@Component({ selector: 'app-doctor-appointment-detail', templateUrl: './doctor-appointment-detail.component.html' })
export class DoctorAppointmentDetailComponent implements OnInit, OnDestroy {
  state: 'loading' | 'ready' | 'signed-out' | 'forbidden' | 'profile-required' | 'not-found' | 'error' = 'loading';
  appointment?: Appointment;
  readonly labels = APPOINTMENT_STATUS_LABELS;
  private routeSubscription?: Subscription;
  private request?: Subscription;
  private updates?: Subscription;
  private cancellationUpdates?: Subscription;
  showConfirmation = false;
  showCancellation = false;

  constructor(private readonly route: ActivatedRoute, private readonly appointments: DoctorDashboardService, private readonly session: SessionService, readonly completions: DoctorCompletionService, readonly cancellations: DoctorCancellationService, private readonly toasts: ToastService) {}

  ngOnInit(): void {
    this.updates = this.completions.updates.subscribe(id => { if (this.appointment?.appointmentId === id) this.syncCompletion(); });
    this.cancellationUpdates = this.cancellations.updates.subscribe(id => { if (this.appointment?.appointmentId === id) this.syncCancellation(); });
    this.routeSubscription = this.route.paramMap.subscribe(() => this.load());
  }
  ngOnDestroy(): void { this.routeSubscription?.unsubscribe(); this.request?.unsubscribe(); this.updates?.unsubscribe(); this.cancellationUpdates?.unsubscribe(); }

  get attempt() { return this.appointment && this.completions.get(this.appointment.appointmentId); }
  get cancellation() { return this.appointment && this.cancellations.get(this.appointment.appointmentId); }
  get canComplete(): boolean { return !!this.appointment && this.appointment.status === 'CONFIRMED' && Date.parse(this.appointment.startAt) <= Date.now(); }

  load(): void {
    this.request?.unsubscribe();
    this.appointment = undefined;
    const session = this.session.current;
    if (!session) { this.state = 'signed-out'; return; }
    if (!session.roles.includes('DOCTOR')) { this.state = 'forbidden'; return; }
    const id = this.route.snapshot.paramMap.get('appointmentId');
    if (!id) { this.state = 'not-found'; return; }
    this.state = 'loading';
    this.request = this.appointments.getAppointment(id, session.accessToken).subscribe({
      next: appointment => { this.appointment = appointment; this.state = 'ready'; this.syncCompletion(); this.syncCancellation(); },
      error: (error: HttpErrorResponse) => {
        if (error.status === 401) { this.session.clear(); this.state = 'signed-out'; }
        else if (isProfileRequired(error)) this.state = 'profile-required';
        else if (error.status === 403) this.state = 'forbidden';
        else if (error.status === 404) this.state = 'not-found';
        else this.state = 'error';
      }
    });
  }

  complete(): void {
    const appointment = this.appointment;
    const session = this.session.current;
    if (!appointment || !session || !session.roles.includes('DOCTOR') || this.cancellation) return;
    const existing = this.completions.get(appointment.appointmentId);
    if (!existing && !this.canComplete) return;
    const attempt = existing ?? this.completions.begin(appointment.appointmentId, session.userId);
    if (attempt.doctorId !== session.userId || attempt.inFlight || (attempt.outcome && attempt.outcome !== 'uncertain')) return;
    attempt.inFlight = true;
    attempt.outcome = undefined;
    this.appointments.complete(appointment.appointmentId, attempt.key, session.accessToken).subscribe({
      next: result => {
        attempt.inFlight = false;
        if (!result || result.appointmentId !== appointment.appointmentId || result.status !== 'COMPLETED') attempt.outcome = 'uncertain';
        else { attempt.appointment = result; attempt.outcome = 'success'; this.toasts.success('Rendez-vous terminé', 'La demande de déclaration est lancée ; son acceptation n’est pas encore confirmée.'); }
        this.completions.updates.next(appointment.appointmentId);
      },
      error: (error: HttpErrorResponse) => {
        attempt.inFlight = false;
        if (error.status === 401) { attempt.outcome = 'uncertain'; this.session.clear(); }
        else if (error.status === 403) attempt.outcome = 'forbidden';
        else if (error.status === 409) attempt.outcome = 'conflict';
        else attempt.outcome = 'uncertain';
        this.completions.updates.next(appointment.appointmentId);
      }
    });
  }

  cancelAppointment(): void {
    const appointment = this.appointment, session = this.session.current;
    if (!appointment || !session || !session.roles.includes('DOCTOR') || this.attempt) return;
    const existing = this.cancellations.get(appointment.appointmentId);
    if (!existing && appointment.status !== 'CONFIRMED') return;
    const attempt = existing ?? this.cancellations.begin(appointment.appointmentId, session.userId);
    if (attempt.doctorId !== session.userId || attempt.inFlight || (attempt.outcome && attempt.outcome !== 'uncertain')) return;
    attempt.inFlight = true; attempt.outcome = undefined;
    this.appointments.cancel(appointment.appointmentId, attempt.key, session.accessToken).subscribe({
      next: result => { attempt.inFlight = false; if (!result || result.appointmentId !== appointment.appointmentId || result.status !== 'CANCELLED_BY_DOCTOR') attempt.outcome = 'uncertain'; else { attempt.appointment = result; attempt.outcome = 'success'; this.toasts.success('Rendez-vous annulé'); } this.cancellations.updates.next(appointment.appointmentId); },
      error: (error: HttpErrorResponse) => { attempt.inFlight = false; if (error.status === 401) { attempt.outcome = 'uncertain'; this.session.clear(); } else if (error.status === 403) attempt.outcome = 'forbidden'; else if (error.status === 409) attempt.outcome = 'conflict'; else attempt.outcome = 'uncertain'; this.cancellations.updates.next(appointment.appointmentId); }
    });
  }

  refreshCancellation(): void { if (!this.appointment) return; this.cancellations.clear(this.appointment.appointmentId); this.showCancellation = false; this.load(); }
  private syncCancellation(): void {
    const attempt = this.cancellation;
    if (!attempt) return;
    if (!this.session.current) { this.state = 'signed-out'; return; }
    if (attempt.doctorId !== this.session.current.userId || attempt.outcome === 'forbidden') { this.state = 'forbidden'; return; }
    if (attempt.outcome === 'success' && attempt.appointment) { this.appointment = attempt.appointment; this.showCancellation = false; }
  }

  refreshAfterConflict(): void {
    if (!this.appointment) return;
    this.completions.clear(this.appointment.appointmentId);
    this.showConfirmation = false;
    this.load();
  }

  private syncCompletion(): void {
    const attempt = this.attempt;
    if (!attempt) return;
    if (!this.session.current) { this.state = 'signed-out'; return; }
    if (attempt.doctorId !== this.session.current.userId || attempt.outcome === 'forbidden') { this.state = 'forbidden'; return; }
    if (attempt.outcome === 'success' && attempt.appointment) { this.appointment = attempt.appointment; this.showConfirmation = false; }
  }
}
