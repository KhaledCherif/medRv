import { Component, Input, OnChanges, OnDestroy } from '@angular/core';
import { Subscription } from 'rxjs';
import { DoctorDashboardService } from '../../core/doctor-dashboard.service';
import { SessionService } from '../../core/session.service';

@Component({ selector: 'app-patient-name', template: '<span>{{ name || "Nom du patient indisponible" }}</span>' })
export class PatientNameComponent implements OnChanges, OnDestroy {
  @Input() appointmentId = '';
  name = '';
  private request?: Subscription;
  constructor(private readonly service: DoctorDashboardService, private readonly session: SessionService) {}
  ngOnChanges(): void {
    this.request?.unsubscribe(); this.name = '';
    const session = this.session.current, id = this.appointmentId;
    if (!session || !session.roles.includes('DOCTOR') || !id) return;
    this.request = this.service.getPatientName(id, session.accessToken).subscribe({ next: result => { if (result?.appointmentId === id && typeof result.displayName === 'string') this.name = result.displayName; }, error: () => { this.name = ''; } });
  }
  ngOnDestroy(): void { this.request?.unsubscribe(); }
}
