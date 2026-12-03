import { HttpClient, HttpErrorResponse, HttpHeaders, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable, delay, of, throwError } from 'rxjs';
import { TokenResponse } from '../auth/auth-api.models';

export interface NotificationItem { notificationId: string; type: string; title: string; message: string; createdAt: string; read: boolean; relatedAppointmentId?: string | null; readAt?: string | null; }
export interface NotificationPage { items: NotificationItem[]; page: number; size: number; totalItems: number; }

@Injectable({ providedIn: 'root' })
export class NotificationService {
  readonly useMockData = true;
  private readonly fixtures = new Map<string, NotificationItem[]>();
  constructor(private readonly http: HttpClient) {}
  list(session: Readonly<TokenResponse>, page: number, size: number): Observable<NotificationPage> {
    if (!this.useMockData) return this.http.get<NotificationPage>('/api/v1/notifications/me', { headers: new HttpHeaders({ Authorization: `Bearer ${session.accessToken}` }), params: new HttpParams().set('page', page).set('size', size) });
    if (!this.fixtures.has(session.userId)) this.fixtures.set(session.userId, [
      { notificationId: '11000000-0000-4000-8000-000000000001', type: 'APPOINTMENT_REQUESTED', title: 'Demande de rendez-vous', message: 'Une demande de rendez-vous est en attente.', createdAt: new Date(Date.now() - 3600000).toISOString(), read: false },
      { notificationId: '11000000-0000-4000-8000-000000000002', type: 'APPOINTMENT_CONFIRMED', title: 'Rendez-vous confirmé', message: 'Un rendez-vous a été confirmé.', createdAt: new Date(Date.now() - 86400000).toISOString(), read: true }
    ]);
    const items = this.fixtures.get(session.userId)!;
    return of({ items: items.slice(page * size, (page + 1) * size).map(item => ({ ...item })), page, size, totalItems: items.length }).pipe(delay(300));
  }
  markRead(session: Readonly<TokenResponse>, id: string): Observable<NotificationItem> {
    if (!this.useMockData) return this.http.patch<NotificationItem>(`/api/v1/notifications/${encodeURIComponent(id)}/read`, {}, { headers: new HttpHeaders({ Authorization: `Bearer ${session.accessToken}` }) });
    const item = this.fixtures.get(session.userId)?.find(value => value.notificationId === id);
    if (!item) return throwError(() => new HttpErrorResponse({ status: 404 }));
    item.read = true; item.readAt ??= new Date().toISOString(); return of({ ...item }).pipe(delay(300));
  }
}
