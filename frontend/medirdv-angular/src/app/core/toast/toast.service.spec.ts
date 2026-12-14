import { fakeAsync, tick } from '@angular/core/testing';
import { Toast, ToastService } from './toast.service';

describe('ToastService', () => {
  let service: ToastService;
  const titles = () => service.toasts.map(toast => toast.title);

  beforeEach(() => { service = new ToastService(); });

  it('success closes itself after 6 s', fakeAsync(() => {
    service.success('A', 'détail');
    expect(service.toasts[0]).toEqual(jasmine.objectContaining({ kind: 'success', title: 'A', detail: 'détail' }));
    tick(5999); expect(service.toasts.length).toBe(1);
    tick(1); expect(service.toasts.length).toBe(0);
  }));

  it('error and uncertain stay until dismissed', fakeAsync(() => {
    const errorId = service.error('E');
    service.uncertain('U');
    tick(60000);
    expect(service.toasts.map(toast => toast.kind)).toEqual(['error', 'uncertain']);
    service.dismiss(errorId);
    expect(titles()).toEqual(['U']);
  }));

  it('keeps at most 3, dropping the oldest', fakeAsync(() => {
    ['A', 'B', 'C', 'D'].forEach(title => service.error(title));
    expect(titles()).toEqual(['B', 'C', 'D']);
  }));

  it('pause keeps a success toast open and resume finishes the remaining time', fakeAsync(() => {
    const id = service.success('A');
    tick(4000); service.pause(id);
    tick(10000); expect(service.toasts.length).toBe(1);
    service.resume(id);
    tick(1999); expect(service.toasts.length).toBe(1);
    tick(1); expect(service.toasts.length).toBe(0);
  }));

  it('dismissing one toast leaves the other toast timer intact', fakeAsync(() => {
    const a = service.success('A');
    tick(3000); service.success('B');
    service.dismiss(a);
    tick(3000); expect(titles()).toEqual(['B']);
    tick(3000); expect(titles()).toEqual([]);
  }));

  it('dropping the oldest success also stops its timer', fakeAsync(() => {
    service.success('A'); service.error('B'); service.error('C'); service.error('D');
    expect(titles()).toEqual(['B', 'C', 'D']);
    // No tick: fakeAsync fails the test if the dropped toast left its 6 s timer queued.
  }));

  it('a full stack drops the oldest success before any failure', fakeAsync(() => {
    service.error('E'); service.success('S1'); service.success('S2'); service.success('S3');
    expect(titles()).toEqual(['E', 'S2', 'S3']);
    tick(6000);
    expect(titles()).toEqual(['E']);
  }));

  it('a toast with the same key replaces the earlier one', fakeAsync(() => {
    service.error('Refusé', undefined, undefined, 'save');
    service.uncertain('Autre');
    service.success('Enregistré', undefined, 'save');
    expect(titles()).toEqual(['Autre', 'Enregistré']);
    tick(6000);
  }));

  it('dismissKey removes only the toasts with that key', () => {
    service.error('A', undefined, undefined, 'save');
    service.error('B', undefined, undefined, 'other');
    service.error('C');
    service.dismissKey('save');
    expect(titles()).toEqual(['B', 'C']);
  });

  it('runAction runs the action and closes the toast', () => {
    const run = jasmine.createSpy('run');
    service.error('E', undefined, { label: 'Réessayer', run });
    service.runAction(service.toasts[0]);
    expect(run).toHaveBeenCalledTimes(1);
    expect(service.toasts.length).toBe(0);
  });

  it('an action that returns false keeps its toast open', () => {
    service.error('E', undefined, { label: 'Réessayer', run: () => false });
    service.runAction(service.toasts[0]);
    expect(titles()).toEqual(['E']);
  });

  it('clear removes every toast and its timer', fakeAsync(() => {
    service.success('A'); service.error('B');
    service.clear();
    expect(titles()).toEqual([]);
  }));

  it('dropActionable removes only toasts with an action', () => {
    service.error('With', undefined, { label: 'Réessayer', run: () => undefined });
    service.uncertain('Without');
    service.dropActionable();
    expect(titles()).toEqual(['Without']);
  });

  it('changes emits the current list on every change', fakeAsync(() => {
    const seen: Toast[][] = [];
    service.changes.subscribe(list => seen.push(list));
    const id = service.error('E');
    service.dismiss(id);
    expect(seen.map(list => list.length)).toEqual([0, 1, 0]);
  }));
});
