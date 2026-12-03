import { Component, Input, OnChanges, OnDestroy } from '@angular/core';
import { Subscription } from 'rxjs';
import { DoctorDashboardService } from '../../../core/appointments/doctor-dashboard.service';
import { SessionService } from '../../../core/auth/session.service';

@Component({ selector: 'app-patient-name', template: '<span>{{ name || "Nom du patient indisponible" }}</span><span *ngIf="showPhone && name" class="block mt-1 text-sm font-normal text-slate-600">Téléphone : {{ phone || "Non renseigné" }}</span>' })
export class PatientNameComponent implements OnChanges, OnDestroy {
  @Input() appointmentId = '';
  @Input() showPhone = false;
  name = '';
  phone = '';
  private request?: Subscription;
  constructor(private readonly service: DoctorDashboardService, private readonly session: SessionService) {}
  ngOnChanges(): void {
    this.request?.unsubscribe(); this.name = ''; this.phone = '';
    const session = this.session.current, id = this.appointmentId;
    if (!session || !session.roles.includes('DOCTOR') || !id) return;
    this.request = this.service.getPatientName(id, session.accessToken).subscribe({ next: result => { if (result?.appointmentId === id && typeof result.displayName === 'string') { this.name = result.displayName; this.phone = typeof result.phone === 'string' ? result.phone : ''; } }, error: () => { this.name = ''; this.phone = ''; } });
  }
  ngOnDestroy(): void { this.request?.unsubscribe(); }
}
