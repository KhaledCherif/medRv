import { Injectable } from '@angular/core';
import { BehaviorSubject, Observable } from 'rxjs';

export type ToastKind = 'success' | 'error' | 'uncertain';
/** `run` may return false when it could not start: the toast then stays open. */
export interface ToastAction { label: string; run: () => void | boolean; }
/** `key` names the action a toast reports on: a newer toast with the same key replaces it. */
export interface Toast { id: number; kind: ToastKind; title: string; detail?: string; action?: ToastAction; key?: string; }

export const TOAST_DURATION_MS = 6000;
export const MAX_TOASTS = 3;

interface Timer { handle?: ReturnType<typeof setTimeout>; endsAt: number; remaining: number; }

/** Action results shown as toasts. Success closes itself; failures stay until closed. */
@Injectable({ providedIn: 'root' })
export class ToastService {
  private readonly list = new BehaviorSubject<Toast[]>([]);
  private readonly timers = new Map<number, Timer>();
  private nextId = 1;

  readonly changes: Observable<Toast[]> = this.list.asObservable();
  get toasts(): Toast[] { return this.list.value; }

  success(title: string, detail?: string, key?: string): number {
    const id = this.add({ kind: 'success', title, detail, key });
    this.timers.set(id, { endsAt: 0, remaining: TOAST_DURATION_MS });
    this.resume(id);
    return id;
  }

  error(title: string, detail?: string, action?: ToastAction, key?: string): number { return this.add({ kind: 'error', title, detail, action, key }); }
  uncertain(title: string, detail?: string, action?: ToastAction, key?: string): number { return this.add({ kind: 'uncertain', title, detail, action, key }); }

  /** Called when the action is tried again: its earlier result no longer applies. */
  dismissKey(key: string): void { this.toasts.filter(toast => toast.key === key).forEach(toast => this.dismiss(toast.id)); }

  /** Called when the session ends: nothing from the last person should greet the next one. */
  clear(): void {
    this.toasts.forEach(toast => this.stopTimer(toast.id));
    if (this.toasts.length) this.list.next([]);
  }

  dismiss(id: number): void {
    this.stopTimer(id);
    if (this.toasts.some(toast => toast.id === id)) this.list.next(this.toasts.filter(toast => toast.id !== id));
  }

  pause(id: number): void {
    const timer = this.timers.get(id);
    if (!timer?.handle) return;
    clearTimeout(timer.handle);
    timer.handle = undefined;
    timer.remaining = Math.max(0, timer.endsAt - Date.now());
  }

  resume(id: number): void {
    const timer = this.timers.get(id);
    if (!timer || timer.handle) return;
    timer.endsAt = Date.now() + timer.remaining;
    timer.handle = setTimeout(() => this.dismiss(id), timer.remaining);
  }

  runAction(toast: Toast): void {
    if (toast.action?.run() === false) return;
    this.dismiss(toast.id);
  }

  /** Called on navigation: an action must not run against a page the person already left. */
  dropActionable(): void {
    const kept = this.toasts.filter(toast => !toast.action);
    this.toasts.filter(toast => toast.action).forEach(toast => this.stopTimer(toast.id));
    if (kept.length !== this.toasts.length) this.list.next(kept);
  }

  private add(toast: Omit<Toast, 'id'>): number {
    if (toast.key) this.dismissKey(toast.key);
    const id = this.nextId++;
    const next = [...this.toasts, { ...toast, id }];
    while (next.length > MAX_TOASTS) {
      // A failure must not vanish unread: make room by dropping the oldest success first.
      const success = next.findIndex(item => item.kind === 'success');
      const [dropped] = next.splice(success >= 0 && success < next.length - 1 ? success : 0, 1);
      this.stopTimer(dropped.id);
    }
    this.list.next(next);
    return id;
  }

  private stopTimer(id: number): void {
    const timer = this.timers.get(id);
    if (timer?.handle) clearTimeout(timer.handle);
    this.timers.delete(id);
  }
}
