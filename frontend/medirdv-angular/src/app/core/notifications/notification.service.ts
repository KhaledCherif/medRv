import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { TokenResponse } from '../auth/auth-api.models';

export interface NotificationItem { notificationId: string; type: string; title: string; message: string; createdAt: string; read: boolean; relatedAppointmentId?: string | null; readAt?: string | null; }
export interface NotificationPage { items: NotificationItem[]; page: number; size: number; totalItems: number; }

@Injectable({ providedIn: 'root' })
export class NotificationService {
  constructor(private readonly http: HttpClient) {}
  list(session: Readonly<TokenResponse>, page: number, size: number): Observable<NotificationPage> {
    return this.http.get<NotificationPage>('/api/v1/notifications/me', { headers: new HttpHeaders({ Authorization: `Bearer ${session.accessToken}` }), params: new HttpParams().set('page', page).set('size', size) });
  }
  markRead(session: Readonly<TokenResponse>, id: string): Observable<NotificationItem> {
    return this.http.patch<NotificationItem>(`/api/v1/notifications/${encodeURIComponent(id)}/read`, {}, { headers: new HttpHeaders({ Authorization: `Bearer ${session.accessToken}` }) });
  }
}
