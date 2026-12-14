import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnDestroy, OnInit } from '@angular/core';
import { Subscription } from 'rxjs';
import { NotificationItem, NotificationPage, NotificationService } from '../../../core/notifications/notification.service';
import { SessionService } from '../../../core/auth/session.service';
import { ToastService } from '../../../core/toast/toast.service';

@Component({ selector: 'app-notifications', templateUrl: './notifications.component.html' })
export class NotificationsComponent implements OnInit, OnDestroy {
  state: 'signed-out' | 'loading' | 'ready' | 'error' = 'loading';
  result?: NotificationPage;
  page = 0;
  readonly size = 10;
  busyId = '';
  private request?: Subscription;
  /** Once the page is gone, a late result still informs but offers no action against it. */
  private destroyed = false;
  constructor(readonly notifications: NotificationService, private readonly session: SessionService, private readonly toasts: ToastService) {}
  ngOnInit(): void { this.load(); }
  ngOnDestroy(): void { this.destroyed = true; this.request?.unsubscribe(); }
  load(): void {
    this.request?.unsubscribe(); const session = this.session.current;
    if (!session) { this.state = 'signed-out'; return; }
    this.state = 'loading';
    this.request = this.notifications.list(session, this.page, this.size).subscribe({
      next: result => { this.result = result; this.state = 'ready'; },
      error: (error: HttpErrorResponse) => { if (error.status === 401) { this.session.clear(); this.state = 'signed-out'; } else this.state = 'error'; }
    });
  }
  markRead(item: NotificationItem): void {
    const session = this.session.current;
    if (!session || this.busyId || item.read) return;
    this.busyId = item.notificationId;
    const key = 'notification:' + item.notificationId;
    this.toasts.dismissKey(key);
    this.notifications.markRead(session, item.notificationId).subscribe({
      next: result => { this.busyId = ''; if (result.notificationId === item.notificationId && result.read) Object.assign(item, result); else this.toasts.uncertain('Mise à jour à vérifier', 'La mise à jour n’a pas pu être vérifiée. Actualisez la liste.', this.destroyed ? undefined : { label: 'Actualiser', run: () => this.load() }, key); },
      error: (error: HttpErrorResponse) => { this.busyId = ''; if (error.status === 401) { this.session.clear(); this.state = 'signed-out'; } else this.toasts.error('Notification non mise à jour', 'Impossible de la marquer comme lue.', this.destroyed ? undefined : { label: 'Réessayer', run: () => this.retry(item) }, key); }
    });
  }
  /** Retries on the copy now on screen; reports false (toast stays) while another update is running. */
  private retry(item: NotificationItem): boolean {
    if (this.busyId) return false;
    this.markRead(this.result?.items.find(current => current.notificationId === item.notificationId) ?? item);
    return true;
  }
  move(delta: number): void { const next = this.page + delta; if (next < 0 || !this.result || next * this.size >= this.result.totalItems) return; this.page = next; this.load(); }
}
