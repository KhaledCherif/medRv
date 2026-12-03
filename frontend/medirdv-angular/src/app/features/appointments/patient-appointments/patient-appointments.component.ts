import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnDestroy, OnInit } from '@angular/core';
import { catchError, defer, forkJoin, map, of, Subscription, switchMap } from 'rxjs';
import { APPOINTMENT_STATUS_LABELS, AppointmentPage, AppointmentStatus } from '../../../core/appointments/appointment-api.models';
import { AppointmentService } from '../../../core/appointments/appointment.service';
import { DoctorDirectoryService } from '../../../core/profiles/doctor-directory.service';
import { SessionService } from '../../../core/auth/session.service';

type ListState = 'signed-out' | 'forbidden' | 'loading' | 'ready' | 'error';

@Component({ selector: 'app-patient-appointments', templateUrl: './patient-appointments.component.html' })
export class PatientAppointmentsComponent implements OnInit, OnDestroy {
  state: ListState = 'loading';
  readonly labels = APPOINTMENT_STATUS_LABELS;
  readonly statuses = Object.keys(APPOINTMENT_STATUS_LABELS) as AppointmentStatus[];
  readonly pageSize = 5;
  status?: AppointmentStatus;
  page = 0;
  result?: AppointmentPage;
  doctorNames: Record<string, string> = {};
  private request?: Subscription;

  constructor(private readonly appointments: AppointmentService, private readonly directory: DoctorDirectoryService, private readonly session: SessionService) {}

  ngOnInit(): void { this.load(); }
  ngOnDestroy(): void { this.request?.unsubscribe(); }

  load(): void {
    this.request?.unsubscribe();
    const session = this.session.current;
    if (!session) { this.state = 'signed-out'; return; }
    if (!session.roles.includes('PATIENT')) { this.state = 'forbidden'; return; }
    this.state = 'loading';
    this.request = this.appointments.listPage(session.accessToken, this.page, this.pageSize, this.status).pipe(
      switchMap(page => {
        const doctorIds = [...new Set(page.items.map(item => item.doctorId))];
        const lookups = doctorIds.map(id => defer(() => this.directory.getDoctor(id)).pipe(
          map(doctor => ({ id, name: doctor.displayName })),
          catchError(() => of({ id, name: '' }))
        ));
        return (lookups.length ? forkJoin(lookups) : of([])).pipe(map(doctors => ({ page, doctors })));
      })
    ).subscribe({
      next: ({ page, doctors }) => {
        this.result = page;
        this.doctorNames = Object.fromEntries(doctors.map(doctor => [doctor.id, doctor.name]));
        this.state = 'ready';
      },
      error: (error: HttpErrorResponse) => {
        if (error.status === 401) { this.session.clear(); this.state = 'signed-out'; }
        else if (error.status === 403) this.state = 'forbidden';
        else this.state = 'error';
      }
    });
  }

  filter(value: string): void {
    this.status = this.statuses.find(status => status === value);
    this.page = 0;
    this.load();
  }

  changePage(offset: number): void {
    const next = this.page + offset;
    if (next < 0 || !this.result || (offset > 0 && next * this.pageSize >= this.result.totalItems)) return;
    this.page = next;
    this.load();
  }
}
