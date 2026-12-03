import { Injectable } from '@angular/core';
import { Subject } from 'rxjs';
import { Appointment } from './appointment-api.models';

export interface CompletionAttempt {
  doctorId: string;
  key: string;
  inFlight: boolean;
  outcome?: 'uncertain' | 'success' | 'conflict' | 'forbidden';
  appointment?: Appointment;
}

@Injectable({ providedIn: 'root' })
export class DoctorCompletionService {
  private readonly attempts = new Map<string, CompletionAttempt>();
  readonly updates = new Subject<string>();
  get(id: string): CompletionAttempt | undefined { return this.attempts.get(id); }
  begin(id: string, doctorId: string): CompletionAttempt {
    const existing = this.attempts.get(id);
    if (existing) return existing;
    const attempt = { doctorId, key: crypto.randomUUID(), inFlight: false };
    this.attempts.set(id, attempt);
    return attempt;
  }
  clear(id: string): void { this.attempts.delete(id); }
}
