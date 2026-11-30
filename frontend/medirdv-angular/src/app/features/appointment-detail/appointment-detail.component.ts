import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnDestroy, OnInit } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { catchError, defer, map, of, Subscription, switchMap } from 'rxjs';
import { APPOINTMENT_STATUS_LABELS, Appointment } from '../../core/appointment-api.models';
import { AppointmentService } from '../../core/appointment.service';
import { DoctorDirectoryService } from '../../core/doctor-directory.service';
import { SessionService } from '../../core/session.service';

type DetailState = 'signed-out' | 'forbidden' | 'loading' | 'ready' | 'not-found' | 'error';

@Component({ selector: 'app-appointment-detail', templateUrl: './appointment-detail.component.html' })
export class AppointmentDetailComponent implements OnInit, OnDestroy {
  state: DetailState = 'loading';
  appointment?: Appointment;
  doctorName = '';
  readonly labels = APPOINTMENT_STATUS_LABELS;
  private routeSubscription?: Subscription;
  private request?: Subscription;

  constructor(private readonly route: ActivatedRoute, private readonly appointments: AppointmentService, private readonly directory: DoctorDirectoryService, private readonly session: SessionService) {}

  ngOnInit(): void {
    this.routeSubscription = this.route.paramMap.subscribe(() => this.load());
  }
  ngOnDestroy(): void { this.routeSubscription?.unsubscribe(); this.request?.unsubscribe(); }

  load(): void {
    this.request?.unsubscribe();
    this.appointment = undefined;
    this.doctorName = '';
    const session = this.session.current;
    if (!session) { this.state = 'signed-out'; return; }
    if (!session.roles.includes('PATIENT')) { this.state = 'forbidden'; return; }
    const id = this.route.snapshot.paramMap.get('appointmentId');
    if (!id) { this.state = 'not-found'; return; }
    this.state = 'loading';
    this.request = this.appointments.getAppointment(id, session.accessToken).pipe(
      switchMap(appointment => defer(() => this.directory.getDoctor(appointment.doctorId)).pipe(
        map(doctor => ({ appointment, doctorName: doctor.displayName })),
        catchError(() => of({ appointment, doctorName: '' }))
      ))
    ).subscribe({
      next: ({ appointment, doctorName }) => { this.appointment = appointment; this.doctorName = doctorName; this.state = 'ready'; },
      error: (error: HttpErrorResponse) => {
        if (error.status === 401) { this.session.clear(); this.state = 'signed-out'; }
        else if (error.status === 403) this.state = 'forbidden';
        else if (error.status === 404) this.state = 'not-found';
        else this.state = 'error';
      }
    });
  }
}
