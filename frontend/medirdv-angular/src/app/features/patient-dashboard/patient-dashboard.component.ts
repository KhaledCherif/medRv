import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit } from '@angular/core';
import { Appointment, AppointmentStatus } from '../../core/appointment-api.models';
import { AppointmentService } from '../../core/appointment.service';
import { SessionService } from '../../core/session.service';

type DashboardState = 'signed-out' | 'forbidden' | 'loading' | 'ready' | 'error';

@Component({ selector: 'app-patient-dashboard', templateUrl: './patient-dashboard.component.html' })
export class PatientDashboardComponent implements OnInit {
  state: DashboardState = 'loading';
  nextAppointment?: Appointment;
  recent: Appointment[] = [];
  readonly labels: Record<AppointmentStatus, string> = {
    PENDING_CONFIRMATION: 'En attente de confirmation', CONFIRMED: 'Confirmé', DECLINED: 'Refusé',
    CANCELLED_BY_PATIENT: 'Annulé par le patient', CANCELLED_BY_DOCTOR: 'Annulé par le médecin', COMPLETED: 'Terminé'
  };

  constructor(private readonly appointments: AppointmentService, private readonly session: SessionService) {}

  ngOnInit(): void { this.load(); }

  load(): void {
    const session = this.session.current;
    if (!session) { this.state = 'signed-out'; return; }
    if (!session.roles.includes('PATIENT')) { this.state = 'forbidden'; return; }
    this.state = 'loading';
    this.appointments.listAll(session.accessToken).subscribe({
      next: items => {
        this.nextAppointment = items.filter(item => (item.status === 'CONFIRMED' || item.status === 'PENDING_CONFIRMATION') && Date.parse(item.startAt) >= Date.now()).sort((a, b) => Date.parse(a.startAt) - Date.parse(b.startAt))[0];
        this.recent = [...items].sort((a, b) => Date.parse(b.requestedAt) - Date.parse(a.requestedAt)).slice(0, 3);
        this.state = 'ready';
      },
      error: (error: HttpErrorResponse) => {
        if (error.status === 401) { this.session.clear(); this.state = 'signed-out'; }
        else if (error.status === 403) { this.state = 'forbidden'; }
        else { this.state = 'error'; }
      }
    });
  }
}
