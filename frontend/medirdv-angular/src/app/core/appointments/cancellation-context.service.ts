import { Injectable } from '@angular/core';
import { Subject } from 'rxjs';
import { Appointment } from './appointment-api.models';

export interface CancellationAttempt {
  patientId: string;
  key: string;
  inFlight: boolean;
  uncertain: boolean;
  outcome?: 'success' | 'conflict' | 'forbidden' | 'signed-out' | 'uncertain';
  appointment?: Appointment;
}

@Injectable({ providedIn: 'root' })
export class CancellationContextService {
  private readonly attempts = new Map<string, CancellationAttempt>();
  readonly updates = new Subject<string>();

  get(appointmentId: string): CancellationAttempt | undefined { return this.attempts.get(appointmentId); }
  begin(appointmentId: string, patientId: string): CancellationAttempt {
    const existing = this.attempts.get(appointmentId);
    if (existing) return existing;
    const attempt = { patientId, key: crypto.randomUUID(), inFlight: false, uncertain: false };
    this.attempts.set(appointmentId, attempt);
    return attempt;
  }
  finish(appointmentId: string): void { this.attempts.delete(appointmentId); }
}
