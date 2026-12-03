import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit } from '@angular/core';
import { FormControl, Validators } from '@angular/forms';
import { Appointment } from '../../../core/appointments/appointment-api.models';
import { DoctorDashboardService } from '../../../core/appointments/doctor-dashboard.service';
import { DoctorDecisionService } from '../../../core/appointments/doctor-decision.service';
import { SessionService } from '../../../core/auth/session.service';

@Component({ selector: 'app-doctor-requests', templateUrl: './doctor-requests.component.html' })
export class DoctorRequestsComponent implements OnInit {
  state: 'loading' | 'ready' | 'error' | 'signed-out' | 'forbidden' = 'loading';
  pending: Appointment[] = [];
  declining?: string;
  reason = new FormControl('', { nonNullable: true, validators: [Validators.maxLength(500)] });
  message = '';
  error = '';

  constructor(private readonly dashboard: DoctorDashboardService, public readonly decisions: DoctorDecisionService, private readonly session: SessionService) {}
  ngOnInit(): void { this.load(); }

  load(): void {
    const session = this.session.current;
    if (!session) { this.state = 'signed-out'; return; }
    if (!session.roles.includes('DOCTOR')) { this.state = 'forbidden'; return; }
    if (this.decisions.attempt && this.decisions.attempt.doctorId !== session.userId) this.decisions.attempt = undefined;
    this.state = 'loading';
    this.dashboard.listAppointments(session.accessToken).subscribe({
      next: items => {
        this.pending = items.filter(item => item.status === 'PENDING_CONFIRMATION').sort((a, b) => Date.parse(a.startAt) - Date.parse(b.startAt));
        this.state = 'ready';
      },
      error: (err: HttpErrorResponse) => this.handleLoadError(err)
    });
  }

  start(appointment: Appointment, action: 'confirm' | 'decline'): void {
    const session = this.session.current;
    if (!session || this.decisions.attempt || (action === 'decline' && this.reason.invalid)) return;
    this.error = ''; this.message = '';
    this.decisions.attempt = { appointment, doctorId: session.userId, action, reason: action === 'decline' ? this.reason.value.trim() : '', key: crypto.randomUUID(), inFlight: false, uncertain: false };
    this.send();
  }

  send(): void {
    const attempt = this.decisions.attempt;
    const session = this.session.current;
    if (!attempt || attempt.inFlight || !session || session.userId !== attempt.doctorId || !session.roles.includes('DOCTOR')) return;
    attempt.inFlight = true;
    this.error = '';
    this.dashboard.decide(attempt.appointment.appointmentId, attempt.action, attempt.reason, attempt.key, session.accessToken).subscribe({
      next: result => {
        attempt.inFlight = false;
        if (!result || result.appointmentId !== attempt.appointment.appointmentId || result.status !== (attempt.action === 'confirm' ? 'CONFIRMED' : 'DECLINED')) {
          attempt.uncertain = true; this.error = 'La réponse ne permet pas de vérifier la décision. Réessayez la même action.'; return;
        }
        this.decisions.attempt = undefined;
        this.declining = undefined; this.reason.reset();
        this.message = attempt.action === 'confirm' ? 'Le rendez-vous est confirmé.' : 'La demande a été refusée.';
        this.load();
      },
      error: (err: HttpErrorResponse) => {
        attempt.inFlight = false;
        if (err.status === 401) { attempt.uncertain = true; this.session.clear(); this.state = 'signed-out'; }
        else if (err.status === 403) { this.decisions.attempt = undefined; this.state = 'forbidden'; }
        else if (err.status === 409) { this.decisions.attempt = undefined; this.error = 'Cette demande a changé. Actualisez la liste avant de continuer.'; this.load(); }
        else { attempt.uncertain = true; this.error = 'Le résultat est incertain. Réessayez la même action pour vérifier la décision.'; }
      }
    });
  }

  private handleLoadError(err: HttpErrorResponse): void {
    if (err.status === 401) { this.session.clear(); this.state = 'signed-out'; }
    else if (err.status === 403) this.state = 'forbidden';
    else this.state = 'error';
  }
}
