import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { NotificationService } from './notification.service';

describe('NotificationService', () => {
  it('uses authenticated notification endpoints', () => {
    TestBed.configureTestingModule({ imports: [HttpClientTestingModule] });
    const service = TestBed.inject(NotificationService); Object.defineProperty(service, 'useMockData', { value: false });
    const http = TestBed.inject(HttpTestingController), session = { accessToken: 't', tokenType: 'Bearer' as const, expiresIn: 900, userId: 'u', roles: ['PATIENT' as const] };
    service.list(session, 1, 10).subscribe();
    const list = http.expectOne(req => req.url === '/api/v1/notifications/me' && req.params.get('page') === '1');
    expect(list.request.headers.get('Authorization')).toBe('Bearer t'); list.flush({ items: [], page: 1, size: 10, totalItems: 0 });
    service.markRead(session, 'id').subscribe(); const read = http.expectOne('/api/v1/notifications/id/read');
    expect(read.request.method).toBe('PATCH'); read.flush({ notificationId: 'id', read: true }); http.verify();
  });
});
