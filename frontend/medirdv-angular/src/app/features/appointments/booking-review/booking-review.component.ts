import { HttpErrorResponse } from '@angular/common/http';
import { Component, ElementRef, OnDestroy, OnInit } from '@angular/core';
import { Router } from '@angular/router';
import { Subscription } from 'rxjs';
import { BookingRequest } from '../../../core/appointments/appointment-api.models';
import { AppointmentService } from '../../../core/appointments/appointment.service';
import { BookingContextService } from '../../../core/appointments/booking-context.service';
import { SessionService } from '../../../core/auth/session.service';

type ReviewState = 'missing' | 'expired' | 'signed-out' | 'forbidden' | 'review' | 'loading' | 'success' | 'conflict' | 'invalid' | 'error' | 'mismatch';
type CoverageKind = 'covered' | 'not-covered' | 'unavailable' | 'none';

/** Patient-facing wording for each insurance outcome, kept out of the template so it can be reviewed in one place. */
const COVERAGE_COPY: Record<CoverageKind, { chip: string; tone: 'accent' | 'warning'; detail: string }> = {
  covered: { chip: 'Couverte', tone: 'accent', detail: 'Votre assurance indique que cette consultation est couverte.' },
  'not-covered': { chip: 'Non couverte', tone: 'warning', detail: 'Selon la vérification, cette consultation n’est pas couverte. Vous avez choisi de continuer : elle pourrait rester à votre charge.' },
  unavailable: { chip: 'Non vérifiée', tone: 'warning', detail: 'L’assurance n’a pas pu répondre. Vous avez choisi de continuer : la prise en charge n’est pas connue.' },
  none: { chip: 'Sans assurance', tone: 'warning', detail: 'Vous continuez sans assurance : aucune déclaration ne sera envoyée à un assureur pour ce rendez-vous.' }
};

/** What a screen reader hears when the panel changes; the new heading also receives focus. */
const ANNOUNCEMENTS: Partial<Record<ReviewState, string>> = {
  loading: 'Envoi de votre demande en cours.',
  success: 'Demande envoyée. Elle est en attente de confirmation par le médecin.',
  error: 'La réponse n’a pas été reçue. Vous pouvez réessayer sans risque de doublon.',
  mismatch: 'La réponse reçue ne correspond pas à votre demande. Consultez vos rendez-vous.',
  conflict: 'Ce créneau n’est plus disponible.',
  invalid: 'Votre vérification d’assurance doit être refaite.',
  expired: 'Votre vérification d’assurance a expiré.',
  missing: 'Votre demande n’est plus disponible.',
  forbidden: 'Ce compte ne peut pas envoyer cette demande.',
  'signed-out': 'Votre session a expiré. Votre demande n’a pas été envoyée.'
};

@Component({ selector: 'app-booking-review', templateUrl: './booking-review.component.html' })
export class BookingReviewComponent implements OnInit, OnDestroy {
  state: ReviewState = 'missing';
  announcement = '';
  confirmingAbandon = false;
  private updates?: Subscription;
  private expiryTimer?: ReturnType<typeof setTimeout>;
  private initialised = false;

  constructor(readonly booking: BookingContextService, private readonly session: SessionService, private readonly appointments: AppointmentService, private readonly router: Router, private readonly host?: ElementRef<HTMLElement>) {}

  ngOnInit(): void {
    this.updates?.unsubscribe();
    this.updates = this.booking.updates.subscribe(() => this.refreshState());
    this.initialised = false;
    this.refreshState();
    this.initialised = true;
  }

  ngOnDestroy(): void { this.updates?.unsubscribe(); clearTimeout(this.expiryTimer); }

  get isReviewing(): boolean { return this.state === 'review' || this.state === 'loading' || this.state === 'error'; }
  get submitLabel(): string { return this.state === 'loading' ? 'Envoi en cours…' : this.state === 'error' ? 'Réessayer la même demande' : 'Envoyer ma demande'; }

  /** The request can still be edited only before anything was sent. */
  get canEdit(): boolean { return !this.booking.pendingRequest; }
  get sessionExpired(): boolean { return this.booking.lastFailure === 401; }

  get coverage(): (typeof COVERAGE_COPY)[CoverageKind] { return COVERAGE_COPY[this.coverageKind]; }
  get coverageKind(): CoverageKind {
    if (this.booking.withoutInsurance) return 'none';
    const outcome = this.booking.result?.outcome;
    return outcome === 'COVERED' ? 'covered' : outcome === 'NOT_COVERED' ? 'not-covered' : 'unavailable';
  }
  /** Shown until the request is sent; after that the check no longer gates anything. */
  get checkValidUntil(): string | undefined { return this.canEdit ? this.booking.result?.decisionExpiresAt : undefined; }

  private refreshState(): void {
    const previous = this.state;
    this.state = this.resolveState();
    this.scheduleExpiryCheck();
    if (this.state !== 'review') this.confirmingAbandon = false;
    if (this.initialised && this.state !== previous) this.announce();
  }

  private resolveState(): ReviewState {
    const session = this.session.current;
    if (!session) return 'signed-out';
    if (!session.roles.includes('PATIENT') || (this.booking.pendingRequest && this.booking.pendingRequest.patientId !== session.userId)) return 'forbidden';
    if (this.booking.appointment) return 'success';
    const slot = this.booking.slot;
    const result = this.booking.result;
    if (!slot || (!this.booking.withoutInsurance && (!result || result.doctorId !== slot.doctorId || result.slotId !== slot.slotId || (result.outcome !== 'COVERED' && this.booking.proceedDespiteOutcome !== true)))) return 'missing';
    if (!this.booking.pendingRequest) {
      if (Date.parse(slot.startAt) <= Date.now()) return 'missing';
      if (result?.decisionExpiresAt && Date.parse(result.decisionExpiresAt) <= Date.now()) return 'expired';
    }
    if (this.booking.submitting) return 'loading';
    switch (this.booking.lastFailure) {
      case undefined: return 'review';
      case 409: return 'conflict';
      case 400: case 422: return 'invalid';
      case 403: return 'forbidden';
      case -1: return 'mismatch';
      default: return 'error';
    }
  }

  /** Re-evaluate the moment the eligibility check expires, so the patient is told instead of finding out on click. */
  private scheduleExpiryCheck(): void {
    clearTimeout(this.expiryTimer);
    const expiresAt = this.checkValidUntil;
    if (this.state !== 'review' || !expiresAt) return;
    const delay = Date.parse(expiresAt) - Date.now();
    if (delay > 0) this.expiryTimer = setTimeout(() => this.refreshState(), delay + 50);
  }

  private announce(): void {
    this.announcement = ANNOUNCEMENTS[this.state] ?? '';
    // Review, loading and error share one panel and keep the send button focused (it is aria-disabled, not removed).
    // Any other state replaces the panel: move focus to its heading so keyboard users are not left on a removed button.
    if (this.state === 'review' || this.state === 'loading' || this.state === 'error') return;
    setTimeout(() => this.host?.nativeElement.querySelector<HTMLElement>('[data-state-heading]')?.focus());
  }

  submit(): void {
    if (this.state !== 'review' && this.state !== 'error') return;
    const slot = this.booking.slot;
    const result = this.booking.result;
    const session = this.session.current;
    if (!slot || (!result && !this.booking.withoutInsurance) || !session || this.booking.submitting) return;
    if (!this.booking.pendingRequest) {
      if (Date.parse(slot.startAt) <= Date.now()) { this.refreshState(); return; }
      if (result?.decisionExpiresAt && Date.parse(result.decisionExpiresAt) <= Date.now()) { this.refreshState(); return; }
      const body: BookingRequest = this.booking.withoutInsurance
        ? { doctorId: slot.doctorId, slotId: slot.slotId, withoutInsurance: true, slotStartAt: slot.startAt }
        : { doctorId: slot.doctorId, slotId: slot.slotId, eligibilityCheckId: result!.eligibilityCheckId };
      if (!this.booking.withoutInsurance && result!.outcome !== 'COVERED') body.proceedDespiteOutcome = true;
      this.booking.pendingRequest = { key: crypto.randomUUID(), patientId: session.userId, body };
    }
    const pending = this.booking.pendingRequest!;
    if (pending.patientId !== session.userId) { this.refreshState(); return; }
    this.booking.submitting = true;
    this.booking.lastFailure = undefined;
    this.refreshState();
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

  /** Discard the check (and a rejected request) but keep the slot, then verify insurance again. */
  recheckInsurance(): void {
    this.booking.result = undefined;
    this.booking.proceedDespiteOutcome = undefined;
    this.booking.withoutInsurance = false;
    this.booking.pendingRequest = undefined;
    this.booking.lastFailure = undefined;
    this.router.navigate(['/booking/eligibility']);
  }

  /** After a conflict, return to the same doctor's availability rather than to the search page. */
  chooseAnotherSlot(): void {
    const doctorId = this.booking.slot?.doctorId;
    this.booking.clear();
    this.router.navigate(doctorId ? ['/doctors', doctorId] : ['/doctors']);
  }

  askAbandon(): void {
    this.confirmingAbandon = true;
    setTimeout(() => this.host?.nativeElement.querySelector<HTMLElement>('#abandon-heading')?.focus());
  }

  keepRequest(): void {
    this.confirmingAbandon = false;
    setTimeout(() => this.host?.nativeElement.querySelector<HTMLElement>('#abandon-button')?.focus());
  }

  restart(): void { this.booking.clear(); this.router.navigate(['/doctors']); }
}
