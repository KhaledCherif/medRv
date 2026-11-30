import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnDestroy, OnInit } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { Subscription } from 'rxjs';
import { APPOINTMENT_STATUS_LABELS, Appointment } from '../../core/appointment-api.models';
import { DoctorDashboardService } from '../../core/doctor-dashboard.service';
import { SessionService } from '../../core/session.service';

@Component({ selector: 'app-doctor-appointment-detail', templateUrl: './doctor-appointment-detail.component.html' })
export class DoctorAppointmentDetailComponent implements OnInit, OnDestroy {
  state: 'loading' | 'ready' | 'signed-out' | 'forbidden' | 'not-found' | 'error' = 'loading';
  appointment?: Appointment;
  readonly labels = APPOINTMENT_STATUS_LABELS;
  private routeSubscription?: Subscription;
  private request?: Subscription;

  constructor(private readonly route: ActivatedRoute, private readonly appointments: DoctorDashboardService, private readonly session: SessionService) {}

  ngOnInit(): void { this.routeSubscription = this.route.paramMap.subscribe(() => this.load()); }
  ngOnDestroy(): void { this.routeSubscription?.unsubscribe(); this.request?.unsubscribe(); }

  load(): void {
    this.request?.unsubscribe();
    this.appointment = undefined;
    const session = this.session.current;
    if (!session) { this.state = 'signed-out'; return; }
    if (!session.roles.includes('DOCTOR')) { this.state = 'forbidden'; return; }
    const id = this.route.snapshot.paramMap.get('appointmentId');
    if (!id) { this.state = 'not-found'; return; }
    this.state = 'loading';
    this.request = this.appointments.getAppointment(id, session.accessToken).subscribe({
      next: appointment => { this.appointment = appointment; this.state = 'ready'; },
      error: (error: HttpErrorResponse) => {
        if (error.status === 401) { this.session.clear(); this.state = 'signed-out'; }
        else if (error.status === 403) this.state = 'forbidden';
        else if (error.status === 404) this.state = 'not-found';
        else this.state = 'error';
      }
    });
  }
}
