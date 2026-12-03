import { Injectable } from '@angular/core';
import { AvailableSlot } from '../scheduling/scheduling-api.models';
import { EligibilityCheckResult } from './eligibility-api.models';
import { Appointment, BookingRequest } from './appointment-api.models';
import { Subject } from 'rxjs';

@Injectable({ providedIn: 'root' })
export class BookingContextService {
  slot?: AvailableSlot;
  result?: EligibilityCheckResult;
  proceedDespiteOutcome?: boolean;
  withoutInsurance = false;
  doctorName?: string;
  pendingRequest?: { key: string; patientId: string; body: BookingRequest };
  appointment?: Appointment;
  submitting = false;
  lastFailure?: number;
  readonly updates = new Subject<void>();

  selectSlot(slot: AvailableSlot, doctorName?: string): void { this.clear(); this.slot = slot; this.doctorName = doctorName; }
  clear(): void { this.slot = undefined; this.doctorName = undefined; this.result = undefined; this.proceedDespiteOutcome = undefined; this.withoutInsurance = false; this.pendingRequest = undefined; this.appointment = undefined; this.submitting = false; this.lastFailure = undefined; }
}
