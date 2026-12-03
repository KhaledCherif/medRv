import { HttpErrorResponse } from '@angular/common/http';
import { Component, Input, OnChanges, OnDestroy } from '@angular/core';
import { Subscription } from 'rxjs';
import { DeclarationService, DeclarationStatus } from '../../../core/appointments/declaration.service';
import { SessionService } from '../../../core/auth/session.service';

@Component({ selector: 'app-declaration-status', templateUrl: './declaration-status.component.html' })
export class DeclarationStatusComponent implements OnChanges, OnDestroy {
  @Input() appointmentId = '';
  @Input() uninsured = false;
  state: 'loading' | 'ready' | 'signed-out' | 'forbidden' | 'not-found' | 'error' | 'uninsured' = 'loading';
  result?: DeclarationStatus;
  updatedAt?: string;
  private request?: Subscription;
  readonly labels: Record<DeclarationStatus, string> = {
    PENDING: 'En attente', SUBMITTED: 'Transmise', ACCEPTED: 'Acceptée', REJECTED: 'Rejetée', RETRYING: 'Nouvelle tentative en cours', FAILED: 'Échec'
  };

  constructor(readonly declarations: DeclarationService, private readonly session: SessionService) {}
  ngOnChanges(): void { this.load(); }
  ngOnDestroy(): void { this.request?.unsubscribe(); }

  load(): void {
    this.request?.unsubscribe();
    this.result = undefined; this.updatedAt = undefined;
    if (this.uninsured) { this.state = 'uninsured'; return; }
    const session = this.session.current;
    if (!session) { this.state = 'signed-out'; return; }
    if (!session.roles.includes('PATIENT') && !session.roles.includes('DOCTOR')) { this.state = 'forbidden'; return; }
    if (!this.appointmentId) { this.state = 'not-found'; return; }
    this.state = 'loading';
    const id = this.appointmentId;
    this.request = this.declarations.getStatus(id, session.accessToken).subscribe({
      next: result => {
        if (!result || result.appointmentId !== id || !Object.prototype.hasOwnProperty.call(this.labels, result.status)) { this.state = 'error'; return; }
        this.result = result.status;
        this.updatedAt = result.updatedAt && Number.isFinite(Date.parse(result.updatedAt)) ? result.updatedAt : undefined;
        this.state = 'ready';
      },
      error: (error: HttpErrorResponse) => {
        if (error.status === 401) { this.session.clear(); this.state = 'signed-out'; }
        else if (error.status === 403) this.state = 'forbidden';
        else if (error.status === 404) this.state = 'not-found';
        else this.state = 'error';
      }
    });
  }
}
