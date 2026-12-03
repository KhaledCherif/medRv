import { NotificationsComponent } from './notifications.component';
import { NotificationService } from '../../../core/notifications/notification.service';
import { SessionService } from '../../../core/auth/session.service';

describe('NotificationsComponent', () => {
  it('shows unavailable without requesting or inventing notifications', () => {
    const notifications = jasmine.createSpyObj<NotificationService>('NotificationService', ['list', 'markRead']);
    const session = { current: { accessToken: 'test', tokenType: 'Bearer', expiresIn: 900, userId: 'test', roles: ['PATIENT'] } } as unknown as SessionService;
    const component = new NotificationsComponent(notifications, session);
    component.ngOnInit();
    expect(component.state).toBe('unavailable');
    expect(notifications.list).not.toHaveBeenCalled();
  });
});
