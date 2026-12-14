import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit } from '@angular/core';
import { FormControl, Validators } from '@angular/forms';
import { Appointment } from '../../../core/appointments/appointment-api.models';
import { DoctorDashboardService } from '../../../core/appointments/doctor-dashboard.service';
import { DoctorDecisionService } from '../../../core/appointments/doctor-decision.service';
import { SessionService } from '../../../core/auth/session.service';
import { ToastService } from '../../../core/toast/toast.service';
import { isProfileRequired } from '../../shared/profile-required/profile-required.component';

@Component({ selector: 'app-doctor-requests', templateUrl: './doctor-requests.component.html' })
export class DoctorRequestsComponent implements OnInit {
  state: 'loading' | 'ready' | 'error' | 'signed-out' | 'forbidden' | 'profile-required' = 'loading';
  pending: Appointment[] = [];
  declining?: string;
  reason = new FormControl('', { nonNullable: true, validators: [Validators.maxLength(500)] });

  constructor(private readonly dashboard: DoctorDashboardService, public readonly decisions: DoctorDecisionService, private readonly session: SessionService, private readonly toasts: ToastService) {}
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
    this.decisions.attempt = { appointment, doctorId: session.userId, action, reason: action === 'decline' ? this.reason.value.trim() : '', key: crypto.randomUUID(), inFlight: false, uncertain: false };
    this.send();
  }

  send(): void {
    const attempt = this.decisions.attempt;
    const session = this.session.current;
    if (!attempt || attempt.inFlight || !session || session.userId !== attempt.doctorId || !session.roles.includes('DOCTOR')) return;
    attempt.inFlight = true;
    // Keyed by appointment, so the outcome toast survives leaving and coming back like the attempt does.
    const key = 'decision:' + attempt.appointment.appointmentId;
    this.toasts.dismissKey(key);
    this.dashboard.decide(attempt.appointment.appointmentId, attempt.action, attempt.reason, attempt.key, session.accessToken).subscribe({
      next: result => {
        attempt.inFlight = false;
        if (!result || result.appointmentId !== attempt.appointment.appointmentId || result.status !== (attempt.action === 'confirm' ? 'CONFIRMED' : 'DECLINED')) {
          attempt.uncertain = true; this.toasts.uncertain('Décision non confirmée', 'La réponse ne permet pas de vérifier la décision. Réessayez la même action.', undefined, key); return;
        }
        this.decisions.attempt = undefined;
        this.declining = undefined; this.reason.reset();
        this.toasts.success(attempt.action === 'confirm' ? 'Rendez-vous confirmé' : 'Demande refusée', undefined, key);
        this.load();
      },
      error: (err: HttpErrorResponse) => {
        attempt.inFlight = false;
        if (err.status === 401) { attempt.uncertain = true; this.session.clear(); this.state = 'signed-out'; }
        else if (err.status === 403) { this.decisions.attempt = undefined; this.state = 'forbidden'; }
        else if (err.status === 409) { this.decisions.attempt = undefined; this.toasts.error('Cette demande a changé', 'Actualisez la liste avant de continuer.', undefined, key); this.load(); }
        else { attempt.uncertain = true; this.toasts.uncertain('Décision non confirmée', 'Le résultat est incertain. Réessayez la même action pour vérifier la décision.', undefined, key); }
      }
    });
  }

  private handleLoadError(err: HttpErrorResponse): void {
    if (err.status === 401) { this.session.clear(); this.state = 'signed-out'; }
    else if (isProfileRequired(err)) this.state = 'profile-required';
    else if (err.status === 403) this.state = 'forbidden';
    else this.state = 'error';
  }
}
