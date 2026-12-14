import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit } from '@angular/core';
import { APPOINTMENT_STATUS_LABELS, Appointment } from '../../../core/appointments/appointment-api.models';
import { DoctorDashboardService } from '../../../core/appointments/doctor-dashboard.service';
import { SessionService } from '../../../core/auth/session.service';
import { isProfileRequired } from '../../shared/profile-required/profile-required.component';

@Component({ selector: 'app-doctor-appointments', templateUrl: './doctor-appointments.component.html' })
export class DoctorAppointmentsComponent implements OnInit {
  state: 'signed-out' | 'forbidden' | 'profile-required' | 'loading' | 'ready' | 'error' = 'loading';
  readonly labels = APPOINTMENT_STATUS_LABELS;
  appointments: Appointment[] = [];
  group: 'upcoming' | 'past' = 'upcoming';
  page = 0;
  readonly size = 10;
  constructor(private readonly service: DoctorDashboardService, private readonly session: SessionService) {}
  ngOnInit(): void { this.load(); }
  get filtered(): Appointment[] { const now = Date.now(); return this.appointments.filter(a => this.group === 'upcoming' ? Date.parse(a.startAt) >= now : Date.parse(a.startAt) < now).sort((a, b) => this.group === 'upcoming' ? Date.parse(a.startAt) - Date.parse(b.startAt) : Date.parse(b.startAt) - Date.parse(a.startAt)); }
  get visible(): Appointment[] { return this.filtered.slice(this.page * this.size, (this.page + 1) * this.size); }
  select(group: 'upcoming' | 'past'): void { this.group = group; this.page = 0; }
  load(): void {
    const session = this.session.current;
    if (!session) { this.state = 'signed-out'; return; }
    if (!session.roles.includes('DOCTOR')) { this.state = 'forbidden'; return; }
    this.state = 'loading'; this.service.listAppointments(session.accessToken).subscribe({
      next: items => { this.appointments = items; this.state = 'ready'; },
      error: (error: HttpErrorResponse) => { if (error.status === 401) { this.session.clear(); this.state = 'signed-out'; } else if (isProfileRequired(error)) this.state = 'profile-required'; else if (error.status === 403) this.state = 'forbidden'; else this.state = 'error'; }
    });
  }
}
