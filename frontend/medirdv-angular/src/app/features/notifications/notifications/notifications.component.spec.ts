import { of, throwError } from 'rxjs';
import { HttpErrorResponse } from '@angular/common/http';
import { NotificationsComponent } from './notifications.component';
import { NotificationService } from '../../../core/notifications/notification.service';
import { SessionService } from '../../../core/auth/session.service';

describe('NotificationsComponent', () => {
  it('loads real notifications for the signed-in user', () => {
    const notifications = jasmine.createSpyObj<NotificationService>('NotificationService', ['list', 'markRead']);
    const session = { current: { accessToken: 'test', tokenType: 'Bearer', expiresIn: 900, userId: 'test', roles: ['PATIENT'] } } as unknown as SessionService;
    notifications.list.and.returnValue(of({ items: [], page: 0, size: 10, totalItems: 0 }));
    const component = new NotificationsComponent(notifications, session);
    component.ngOnInit();
    expect(component.state).toBe('ready');
    expect(notifications.list).toHaveBeenCalledWith(session.current!, 0, 10);
  });
  it('shows an error if the service is unavailable', () => {
    const notifications = jasmine.createSpyObj<NotificationService>('NotificationService', ['list', 'markRead']);
    const session = { current: { accessToken: 'test' } } as unknown as SessionService;
    notifications.list.and.returnValue(throwError(() => new HttpErrorResponse({ status: 503 })));
    const component = new NotificationsComponent(notifications, session);
    component.ngOnInit();
    expect(component.state).toBe('error');
  });
});
