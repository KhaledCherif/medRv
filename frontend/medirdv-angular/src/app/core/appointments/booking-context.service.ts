import { Injectable } from '@angular/core';
import { AvailableSlot } from '../scheduling/scheduling-api.models';
import { EligibilityCheckResult } from './eligibility-api.models';
import { Appointment, BookingRequest } from './appointment-api.models';
import { Subject } from 'rxjs';

export const BOOKING_STORAGE_KEY = 'medirdv-booking';

interface BookingState {
  slot?: AvailableSlot;
  result?: EligibilityCheckResult;
  proceedDespiteOutcome?: boolean;
  withoutInsurance: boolean;
  doctorName?: string;
  doctorSpecialty?: string;
  pendingRequest?: { key: string; patientId: string; body: BookingRequest };
  appointment?: Appointment;
  submitting: boolean;
  lastFailure?: number;
}

const EMPTY: BookingState = { withoutInsurance: false, submitting: false };

/**
 * Holds the booking in progress for this tab. It is mirrored to sessionStorage so a refresh
 * keeps the request (and its idempotency key) instead of inviting a duplicate.
 */
@Injectable({ providedIn: 'root' })
export class BookingContextService {
  readonly updates = new Subject<void>();
  private state: BookingState = restore();

  get slot() { return this.state.slot; }
  set slot(slot) { this.patch({ slot }); }
  get result() { return this.state.result; }
  set result(result) { this.patch({ result }); }
  get proceedDespiteOutcome() { return this.state.proceedDespiteOutcome; }
  set proceedDespiteOutcome(proceedDespiteOutcome) { this.patch({ proceedDespiteOutcome }); }
  get withoutInsurance() { return this.state.withoutInsurance; }
  set withoutInsurance(withoutInsurance) { this.patch({ withoutInsurance }); }
  get doctorName() { return this.state.doctorName; }
  set doctorName(doctorName) { this.patch({ doctorName }); }
  get doctorSpecialty() { return this.state.doctorSpecialty; }
  set doctorSpecialty(doctorSpecialty) { this.patch({ doctorSpecialty }); }
  get pendingRequest() { return this.state.pendingRequest; }
  set pendingRequest(pendingRequest) { this.patch({ pendingRequest }); }
  get appointment() { return this.state.appointment; }
  set appointment(appointment) { this.patch({ appointment }); }
  get submitting() { return this.state.submitting; }
  set submitting(submitting) { this.patch({ submitting }); }
  get lastFailure() { return this.state.lastFailure; }
  set lastFailure(lastFailure) { this.patch({ lastFailure }); }

  selectSlot(slot: AvailableSlot, doctorName?: string, doctorSpecialty?: string): void {
    this.state = { ...EMPTY, slot, doctorName, doctorSpecialty };
    persist(this.state);
  }

  clear(): void {
    this.state = { ...EMPTY };
    try { sessionStorage.removeItem(BOOKING_STORAGE_KEY); } catch { /* Storage unavailable. */ }
  }

  private patch(change: Partial<BookingState>): void {
    this.state = { ...this.state, ...change };
    persist(this.state);
  }
}

function persist(state: BookingState): void {
  try {
    if (!state.slot && !state.pendingRequest && !state.appointment) sessionStorage.removeItem(BOOKING_STORAGE_KEY);
    else sessionStorage.setItem(BOOKING_STORAGE_KEY, JSON.stringify(state));
  } catch { /* Keep the in-memory booking. */ }
}

function restore(): BookingState {
  try {
    const raw = sessionStorage.getItem(BOOKING_STORAGE_KEY);
    if (!raw) return { ...EMPTY };
    const saved = JSON.parse(raw) as Partial<BookingState> | null;
    const slotValid = !saved?.slot || (typeof saved.slot.slotId === 'string' && typeof saved.slot.doctorId === 'string' && typeof saved.slot.startAt === 'string');
    const pendingValid = !saved?.pendingRequest || (typeof saved.pendingRequest.key === 'string' && typeof saved.pendingRequest.patientId === 'string');
    if (!saved || typeof saved !== 'object' || !slotValid || !pendingValid) throw new Error('Invalid booking state');
    // A request that was in flight when the page unloaded has an unknown outcome: show it as uncertain, never as idle.
    const interrupted = saved.submitting === true;
    return { ...EMPTY, ...saved, withoutInsurance: saved.withoutInsurance === true, submitting: false, lastFailure: interrupted ? 0 : saved.lastFailure };
  } catch {
    try { sessionStorage.removeItem(BOOKING_STORAGE_KEY); } catch { /* Storage unavailable. */ }
    return { ...EMPTY };
  }
}
