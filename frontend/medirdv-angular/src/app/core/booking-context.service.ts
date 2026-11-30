import { Injectable } from '@angular/core';
import { AvailableSlot } from './scheduling-api.models';
import { EligibilityCheckResult } from './eligibility-api.models';

@Injectable({ providedIn: 'root' })
export class BookingContextService {
  slot?: AvailableSlot;
  result?: EligibilityCheckResult;
  proceedDespiteOutcome?: boolean;

  selectSlot(slot: AvailableSlot): void { this.slot = slot; this.result = undefined; this.proceedDespiteOutcome = undefined; }
  clear(): void { this.slot = undefined; this.result = undefined; this.proceedDespiteOutcome = undefined; }
}
