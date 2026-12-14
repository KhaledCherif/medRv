import { Subject, of, throwError } from 'rxjs';
import { HttpErrorResponse } from '@angular/common/http';
import { NotificationsComponent } from './notifications.component';
import { NotificationItem, NotificationService } from '../../../core/notifications/notification.service';
import { SessionService } from '../../../core/auth/session.service';
import { ToastService } from '../../../core/toast/toast.service';

describe('NotificationsComponent', () => {
  it('loads real notifications for the signed-in user', () => {
    const notifications = jasmine.createSpyObj<NotificationService>('NotificationService', ['list', 'markRead']);
    const session = { current: { accessToken: 'test', tokenType: 'Bearer', expiresIn: 900, userId: 'test', roles: ['PATIENT'] } } as unknown as SessionService;
    notifications.list.and.returnValue(of({ items: [], page: 0, size: 10, totalItems: 0 }));
    const component = new NotificationsComponent(notifications, session, new ToastService());
    component.ngOnInit();
    expect(component.state).toBe('ready');
    expect(notifications.list).toHaveBeenCalledWith(session.current!, 0, 10);
  });
  it('shows an error if the service is unavailable', () => {
    const notifications = jasmine.createSpyObj<NotificationService>('NotificationService', ['list', 'markRead']);
    const session = { current: { accessToken: 'test' } } as unknown as SessionService;
    notifications.list.and.returnValue(throwError(() => new HttpErrorResponse({ status: 503 })));
    const component = new NotificationsComponent(notifications, session, new ToastService());
    component.ngOnInit();
    expect(component.state).toBe('error');
  });
  it('offers a retry toast when marking as read fails', () => {
    const notifications = jasmine.createSpyObj<NotificationService>('NotificationService', ['list', 'markRead']);
    const session = { current: { accessToken: 'test', userId: 'test', roles: ['PATIENT'] } } as unknown as SessionService;
    const item = { notificationId: 'n', read: false } as unknown as NotificationItem;
    notifications.list.and.returnValue(of({ items: [item], page: 0, size: 10, totalItems: 1 }));
    notifications.markRead.and.returnValues(throwError(() => new HttpErrorResponse({ status: 503 })), of({ notificationId: 'n', read: true } as unknown as NotificationItem));
    const toasts = new ToastService();
    const component = new NotificationsComponent(notifications, session, toasts);
    component.ngOnInit();
    component.markRead(item);
    const toast = toasts.toasts[0];
    expect(toast).toEqual(jasmine.objectContaining({ kind: 'error', title: 'Notification non mise à jour' }));
    expect(toast.action?.label).toBe('Réessayer');
    toasts.runAction(toast);
    expect(notifications.markRead).toHaveBeenCalledTimes(2);
    expect((item as { read: boolean }).read).toBeTrue();
    expect(toasts.toasts.length).toBe(0);
  });
  it('closes the failure toast when the inline button succeeds, and offers no action once the page is gone', () => {
    const notifications = jasmine.createSpyObj<NotificationService>('NotificationService', ['list', 'markRead']);
    const session = { current: { accessToken: 'test', userId: 'test', roles: ['PATIENT'] } } as unknown as SessionService;
    const item = { notificationId: 'n', read: false } as unknown as NotificationItem;
    notifications.list.and.returnValue(of({ items: [item], page: 0, size: 10, totalItems: 1 }));
    notifications.markRead.and.returnValues(throwError(() => new HttpErrorResponse({ status: 503 })), of({ notificationId: 'n', read: true } as unknown as NotificationItem));
    const toasts = new ToastService();
    const component = new NotificationsComponent(notifications, session, toasts);
    component.ngOnInit();
    component.markRead(item);
    expect(toasts.toasts.length).toBe(1);
    component.markRead(item);
    expect(toasts.toasts.length).toBe(0);
    const late = { notificationId: 'late', read: false } as unknown as NotificationItem;
    const pending = new Subject<NotificationItem>();
    notifications.markRead.and.returnValue(pending);
    component.markRead(late);
    component.ngOnDestroy();
    pending.error(new HttpErrorResponse({ status: 503 }));
    expect(toasts.toasts[0].action).withContext('no retry against a page that is gone').toBeUndefined();
  });

  it('keeps the retry toast when another update is still in flight, and retries the item now on screen', () => {
    const notifications = jasmine.createSpyObj<NotificationService>('NotificationService', ['list', 'markRead']);
    const session = { current: { accessToken: 'test', userId: 'test', roles: ['PATIENT'] } } as unknown as SessionService;
    const first = { notificationId: 'n', read: false } as unknown as NotificationItem;
    const other = { notificationId: 'o', read: false } as unknown as NotificationItem;
    notifications.list.and.returnValue(of({ items: [first, other], page: 0, size: 10, totalItems: 2 }));
    const toasts = new ToastService();
    const component = new NotificationsComponent(notifications, session, toasts);
    component.ngOnInit();
    notifications.markRead.and.returnValue(throwError(() => new HttpErrorResponse({ status: 503 })));
    component.markRead(first);
    const busy = new Subject<NotificationItem>();
    notifications.markRead.and.returnValue(busy);
    component.markRead(other);
    toasts.runAction(toasts.toasts[0]);
    expect(toasts.toasts.length).withContext('the retry could not start, so the toast stays').toBe(1);
    busy.next({ notificationId: 'o', read: true } as unknown as NotificationItem);
    const fresh = { notificationId: 'n', read: false } as unknown as NotificationItem;
    component.result = { items: [fresh], page: 0, size: 10, totalItems: 1 };
    notifications.markRead.and.returnValue(of({ notificationId: 'n', read: true } as unknown as NotificationItem));
    toasts.runAction(toasts.toasts[0]);
    expect((fresh as { read: boolean }).read).withContext('the item on screen is updated').toBeTrue();
    expect(toasts.toasts.length).toBe(0);
  });

  it('asks to refresh when the update cannot be verified', () => {
    const notifications = jasmine.createSpyObj<NotificationService>('NotificationService', ['list', 'markRead']);
    const session = { current: { accessToken: 'test', userId: 'test', roles: ['PATIENT'] } } as unknown as SessionService;
    const item = { notificationId: 'n', read: false } as unknown as NotificationItem;
    notifications.list.and.returnValue(of({ items: [item], page: 0, size: 10, totalItems: 1 }));
    notifications.markRead.and.returnValue(of({ notificationId: 'other', read: true } as unknown as NotificationItem));
    const toasts = new ToastService();
    const component = new NotificationsComponent(notifications, session, toasts);
    component.ngOnInit();
    component.markRead(item);
    const toast = toasts.toasts[0];
    expect(toast).toEqual(jasmine.objectContaining({ kind: 'uncertain', title: 'Mise à jour à vérifier' }));
    toasts.runAction(toast);
    expect(notifications.list).toHaveBeenCalledTimes(2);
  });
});
