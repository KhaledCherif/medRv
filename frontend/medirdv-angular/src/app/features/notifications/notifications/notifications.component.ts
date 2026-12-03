import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnDestroy, OnInit } from '@angular/core';
import { Subscription } from 'rxjs';
import { NotificationItem, NotificationPage, NotificationService } from '../../../core/notifications/notification.service';
import { SessionService } from '../../../core/auth/session.service';

@Component({ selector: 'app-notifications', templateUrl: './notifications.component.html' })
export class NotificationsComponent implements OnInit, OnDestroy {
  state: 'signed-out' | 'unavailable' | 'loading' | 'ready' | 'error' = 'loading';
  result?: NotificationPage;
  page = 0;
  readonly size = 10;
  readonly notificationsAvailable = false;
  busyId = '';
  error = '';
  private request?: Subscription;
  constructor(readonly notifications: NotificationService, private readonly session: SessionService) {}
  ngOnInit(): void { this.load(); }
  ngOnDestroy(): void { this.request?.unsubscribe(); }
  load(): void {
    this.request?.unsubscribe(); const session = this.session.current;
    if (!session) { this.state = 'signed-out'; return; }
    // Enable this once Notification Service and its Gateway route are implemented.
    if (!this.notificationsAvailable) { this.state = 'unavailable'; return; }
    this.state = 'loading';
    this.request = this.notifications.list(session, this.page, this.size).subscribe({
      next: result => { this.result = result; this.state = 'ready'; },
      error: (error: HttpErrorResponse) => { if (error.status === 401) { this.session.clear(); this.state = 'signed-out'; } else this.state = 'error'; }
    });
  }
  markRead(item: NotificationItem): void {
    const session = this.session.current;
    if (!session || this.busyId || item.read) return;
    this.busyId = item.notificationId; this.error = '';
    this.notifications.markRead(session, item.notificationId).subscribe({
      next: result => { this.busyId = ''; if (result.notificationId === item.notificationId && result.read) Object.assign(item, result); else this.error = 'La mise à jour n’a pas pu être vérifiée.'; },
      error: (error: HttpErrorResponse) => { this.busyId = ''; if (error.status === 401) { this.session.clear(); this.state = 'signed-out'; } else this.error = 'Impossible de marquer cette notification comme lue. Réessayez.'; }
    });
  }
  move(delta: number): void { const next = this.page + delta; if (next < 0 || !this.result || next * this.size >= this.result.totalItems) return; this.page = next; this.load(); }
}
