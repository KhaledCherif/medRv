import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnDestroy, OnInit } from '@angular/core';
import { Router } from '@angular/router';
import { Subscription } from 'rxjs';
import { BookingRequest } from '../../../core/appointments/appointment-api.models';
import { AppointmentService } from '../../../core/appointments/appointment.service';
import { BookingContextService } from '../../../core/appointments/booking-context.service';
import { SessionService } from '../../../core/auth/session.service';

type ReviewState = 'missing' | 'signed-out' | 'forbidden' | 'review' | 'loading' | 'success' | 'conflict' | 'invalid' | 'error';

@Component({ selector: 'app-booking-review', templateUrl: './booking-review.component.html' })
export class BookingReviewComponent implements OnInit, OnDestroy {
  state: ReviewState = 'missing';
  private updates?: Subscription;
  constructor(readonly booking: BookingContextService, private readonly session: SessionService, private readonly appointments: AppointmentService, private readonly router: Router) {}

  ngOnInit(): void {
    this.updates = this.booking.updates.subscribe(() => this.refreshState());
    this.refreshState();
  }

  ngOnDestroy(): void { this.updates?.unsubscribe(); }

  private refreshState(): void {
    const session = this.session.current;
    if (!session) { this.state = 'signed-out'; return; }
    if (!session.roles.includes('PATIENT') || (this.booking.pendingRequest && this.booking.pendingRequest.patientId !== session.userId)) { this.state = 'forbidden'; return; }
    if (this.booking.appointment) { this.state = 'success'; return; }
    const slot = this.booking.slot;
    const result = this.booking.result;
    if (!slot || (!this.booking.withoutInsurance && (!result || result.doctorId !== slot.doctorId || result.slotId !== slot.slotId || (result.outcome !== 'COVERED' && this.booking.proceedDespiteOutcome !== true)))) { this.state = 'missing'; return; }
    if (!this.booking.pendingRequest && (Date.parse(slot.startAt) <= Date.now() || (result?.decisionExpiresAt && Date.parse(result.decisionExpiresAt) <= Date.now()))) { this.state = 'missing'; return; }
    if (this.booking.submitting) this.state = 'loading';
    else if (this.booking.lastFailure === 409) this.state = 'conflict';
    else if (this.booking.lastFailure === 422 || this.booking.lastFailure === 400) this.state = 'invalid';
    else if (this.booking.lastFailure === 403) this.state = 'forbidden';
    else if (this.booking.lastFailure !== undefined) this.state = 'error';
    else this.state = 'review';
  }

  submit(): void {
    if (this.state !== 'review' && this.state !== 'error') return;
    const slot = this.booking.slot;
    const result = this.booking.result;
    const session = this.session.current;
    if (!slot || (!result && !this.booking.withoutInsurance) || !session || this.booking.submitting) return;
    if (!this.booking.pendingRequest) {
      if (Date.parse(slot.startAt) <= Date.now() || (result?.decisionExpiresAt && Date.parse(result.decisionExpiresAt) <= Date.now())) { this.state = 'missing'; return; }
      const body: BookingRequest = this.booking.withoutInsurance
        ? { doctorId: slot.doctorId, slotId: slot.slotId, withoutInsurance: true, slotStartAt: slot.startAt }
        : { doctorId: slot.doctorId, slotId: slot.slotId, eligibilityCheckId: result!.eligibilityCheckId };
      if (!this.booking.withoutInsurance && result!.outcome !== 'COVERED') body.proceedDespiteOutcome = true;
      this.booking.pendingRequest = { key: crypto.randomUUID(), patientId: session.userId, body };
    }
    const pending = this.booking.pendingRequest;
    if (pending.patientId !== session.userId) { this.state = 'forbidden'; return; }
    this.booking.submitting = true;
    this.booking.lastFailure = undefined;
    this.state = 'loading';
    this.appointments.requestBooking(pending.body, pending.key, session.accessToken, { slot, patientId: session.userId }).subscribe({
      next: appointment => {
        this.booking.submitting = false;
        if (appointment.status !== 'PENDING_CONFIRMATION' || appointment.doctorId !== pending.body.doctorId || appointment.slotId !== pending.body.slotId) this.booking.lastFailure = -1;
        else this.booking.appointment = appointment;
        this.booking.updates.next();
      },
      error: (error: HttpErrorResponse) => {
        this.booking.submitting = false;
        this.booking.lastFailure = error.status;
        if (error.status === 401) this.session.clear();
        this.booking.updates.next();
      }
    });
  }

  restart(): void { this.booking.clear(); this.router.navigate(['/doctors']); }
}
