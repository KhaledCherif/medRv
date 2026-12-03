import { Injectable } from '@angular/core';
import { Subject } from 'rxjs';
import { CompletionAttempt } from './doctor-completion.service';

@Injectable({ providedIn: 'root' })
export class DoctorCancellationService {
  private readonly attempts = new Map<string, CompletionAttempt>();
  readonly updates = new Subject<string>();
  get(id: string): CompletionAttempt | undefined { return this.attempts.get(id); }
  begin(id: string, doctorId: string): CompletionAttempt {
    const existing = this.attempts.get(id);
    if (existing) return existing;
    const attempt = { doctorId, key: crypto.randomUUID(), inFlight: false };
    this.attempts.set(id, attempt); return attempt;
  }
  clear(id: string): void { this.attempts.delete(id); }
}
