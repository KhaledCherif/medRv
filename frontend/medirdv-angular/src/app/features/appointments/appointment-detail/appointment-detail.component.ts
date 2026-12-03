import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, OnDestroy, OnInit, ViewChild } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { catchError, defer, map, of, Subscription, switchMap } from 'rxjs';
import { APPOINTMENT_STATUS_LABELS, Appointment } from '../../../core/appointments/appointment-api.models';
import { AppointmentService } from '../../../core/appointments/appointment.service';
import { DoctorDirectoryService } from '../../../core/profiles/doctor-directory.service';
import { SessionService } from '../../../core/auth/session.service';
import { CancellationContextService } from '../../../core/appointments/cancellation-context.service';

type DetailState = 'signed-out' | 'forbidden' | 'loading' | 'ready' | 'not-found' | 'error';

@Component({ selector: 'app-appointment-detail', templateUrl: './appointment-detail.component.html' })
export class AppointmentDetailComponent implements OnInit, OnDestroy {
  state: DetailState = 'loading';
  appointment?: Appointment;
  doctorName = '';
  readonly labels = APPOINTMENT_STATUS_LABELS;
  private routeSubscription?: Subscription;
  private request?: Subscription;
  private cancellationUpdates?: Subscription;
  @ViewChild('cancelDialog') cancelDialog?: ElementRef<HTMLDialogElement>;
  cancelState: 'idle' | 'loading' | 'uncertain' | 'conflict' | 'success' = 'idle';

  constructor(private readonly route: ActivatedRoute, private readonly appointments: AppointmentService, private readonly directory: DoctorDirectoryService, private readonly session: SessionService, readonly cancellations: CancellationContextService) {}

  ngOnInit(): void {
    this.cancellationUpdates = this.cancellations.updates.subscribe(id => { if (this.appointment?.appointmentId === id) this.syncCancellation(); });
    this.routeSubscription = this.route.paramMap.subscribe(() => this.load());
  }
  ngOnDestroy(): void { this.routeSubscription?.unsubscribe(); this.request?.unsubscribe(); this.cancellationUpdates?.unsubscribe(); }

  load(): void {
    this.request?.unsubscribe();
    this.appointment = undefined;
    this.doctorName = '';
    const session = this.session.current;
    if (!session) { this.state = 'signed-out'; return; }
    if (!session.roles.includes('PATIENT')) { this.state = 'forbidden'; return; }
    const id = this.route.snapshot.paramMap.get('appointmentId');
    if (!id) { this.state = 'not-found'; return; }
    if (this.cancellations.get(id)?.outcome === 'conflict') this.cancellations.finish(id);
    this.state = 'loading';
    this.request = this.appointments.getAppointment(id, session.accessToken).pipe(
      switchMap(appointment => defer(() => this.directory.getDoctor(appointment.doctorId)).pipe(
        map(doctor => ({ appointment, doctorName: doctor.displayName })),
        catchError(() => of({ appointment, doctorName: '' }))
      ))
    ).subscribe({
      next: ({ appointment, doctorName }) => { this.appointment = appointment; this.doctorName = doctorName; this.state = 'ready'; this.syncCancellation(); },
      error: (error: HttpErrorResponse) => {
        if (error.status === 401) { this.session.clear(); this.state = 'signed-out'; }
        else if (error.status === 403) this.state = 'forbidden';
        else if (error.status === 404) this.state = 'not-found';
        else this.state = 'error';
      }
    });
  }

  openCancellation(): void {
    if (!this.appointment) return;
    this.syncCancellation();
    this.cancelDialog?.nativeElement.showModal();
  }

  closeCancellation(): void {
    if (this.cancelState !== 'loading') this.cancelDialog?.nativeElement.close();
  }

  onDialogCancel(event: Event): void { if (this.cancelState === 'loading') event.preventDefault(); }

  confirmCancellation(): void {
    const appointment = this.appointment;
    const session = this.session.current;
    if (!appointment || !session || !session.roles.includes('PATIENT') || this.cancelState === 'loading' || this.cancelState === 'conflict' || this.cancelState === 'success') return;
    const attempt = this.cancellations.begin(appointment.appointmentId, session.userId);
    if (attempt.patientId !== session.userId || attempt.inFlight) { this.state = attempt.patientId !== session.userId ? 'forbidden' : this.state; return; }
    attempt.inFlight = true;
    attempt.outcome = undefined;
    this.cancelState = 'loading';
    this.appointments.cancelAppointment(appointment.appointmentId, attempt.key, session.accessToken).subscribe({
      next: result => {
        attempt.inFlight = false;
        if (result.appointmentId !== appointment.appointmentId || result.status !== 'CANCELLED_BY_PATIENT') { attempt.uncertain = true; attempt.outcome = 'uncertain'; }
        else { attempt.uncertain = false; attempt.appointment = result; attempt.outcome = 'success'; }
        this.cancellations.updates.next(appointment.appointmentId);
      },
      error: (error: HttpErrorResponse) => {
        attempt.inFlight = false;
        if (error.status === 401) { this.session.clear(); attempt.uncertain = true; attempt.outcome = 'uncertain'; }
        else if (error.status === 403) attempt.outcome = 'forbidden';
        else if (error.status === 409) attempt.outcome = 'conflict';
        else { attempt.uncertain = true; attempt.outcome = 'uncertain'; }
        this.cancellations.updates.next(appointment.appointmentId);
      }
    });
  }

  private syncCancellation(): void {
    if (!this.appointment) return;
    const attempt = this.cancellations.get(this.appointment.appointmentId);
    if (!attempt) { this.cancelState = 'idle'; return; }
    if (!this.session.current) { this.cancelDialog?.nativeElement.close(); this.state = 'signed-out'; return; }
    if (attempt.patientId !== this.session.current.userId) { this.state = 'forbidden'; return; }
    if (attempt.inFlight) this.cancelState = 'loading';
    else if (attempt.outcome === 'success' && attempt.appointment) { this.appointment = attempt.appointment; this.cancelState = 'success'; }
    else if (attempt.outcome === 'conflict') this.cancelState = 'conflict';
    else if (attempt.outcome === 'signed-out') { this.cancelDialog?.nativeElement.close(); this.state = 'signed-out'; }
    else if (attempt.outcome === 'forbidden') { this.cancelDialog?.nativeElement.close(); this.state = 'forbidden'; }
    else this.cancelState = attempt.uncertain ? 'uncertain' : 'idle';
  }
}
