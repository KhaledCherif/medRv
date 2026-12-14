import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit } from '@angular/core';
import { Appointment } from '../../../core/appointments/appointment-api.models';
import { DoctorDashboardService } from '../../../core/appointments/doctor-dashboard.service';
import { SessionService } from '../../../core/auth/session.service';
import { isProfileRequired } from '../../shared/profile-required/profile-required.component';

type DashboardState = 'signed-out' | 'forbidden' | 'profile-required' | 'loading' | 'ready' | 'error';

@Component({ selector: 'app-doctor-dashboard', templateUrl: './doctor-dashboard.component.html' })
export class DoctorDashboardComponent implements OnInit {
  state: DashboardState = 'loading';
  pending: Appointment[] = [];
  nextAppointment?: Appointment;
  pastConfirmed: Appointment[] = [];

  constructor(private readonly dashboard: DoctorDashboardService, private readonly session: SessionService) {}

  ngOnInit(): void { this.load(); }

  load(): void {
    const session = this.session.current;
    if (!session) { this.state = 'signed-out'; return; }
    if (!session.roles.includes('DOCTOR')) { this.state = 'forbidden'; return; }
    this.state = 'loading';
    this.dashboard.listAppointments(session.accessToken).subscribe({
      next: appointments => {
        this.pending = appointments.filter(item => item.status === 'PENDING_CONFIRMATION').sort((a, b) => Date.parse(a.startAt) - Date.parse(b.startAt));
        this.nextAppointment = appointments.filter(item => item.status === 'CONFIRMED' && Date.parse(item.startAt) >= Date.now()).sort((a, b) => Date.parse(a.startAt) - Date.parse(b.startAt))[0];
        this.pastConfirmed = appointments.filter(item => item.status === 'CONFIRMED' && Date.parse(item.startAt) < Date.now()).sort((a, b) => Date.parse(b.startAt) - Date.parse(a.startAt));
        this.state = 'ready';
      },
      error: (error: HttpErrorResponse) => {
        if (error.status === 401) { this.session.clear(); this.state = 'signed-out'; }
        else if (isProfileRequired(error)) this.state = 'profile-required';
        else if (error.status === 403) this.state = 'forbidden';
        else this.state = 'error';
      }
    });
  }
}
