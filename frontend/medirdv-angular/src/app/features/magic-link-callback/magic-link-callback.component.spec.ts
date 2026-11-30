import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { ActivatedRoute } from '@angular/router';
import { HttpClientTestingModule } from '@angular/common/http/testing';
import { RouterTestingModule } from '@angular/router/testing';
import { convertToParamMap } from '@angular/router';
import { MagicLinkCallbackComponent } from './magic-link-callback.component';
import { SessionService } from '../../core/session.service';

describe('MagicLinkCallbackComponent', () => {
  let fixture: ComponentFixture<MagicLinkCallbackComponent>;
  let component: MagicLinkCallbackComponent;
  let session: SessionService;

  beforeEach(() => {
    TestBed.configureTestingModule({ declarations: [MagicLinkCallbackComponent], imports: [HttpClientTestingModule, RouterTestingModule], providers: [{ provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: convertToParamMap({ token: 'one-time-token' }) } } }] });
    fixture = TestBed.createComponent(MagicLinkCallbackComponent);
    component = fixture.componentInstance;
    session = TestBed.inject(SessionService);
  });

  it('keeps a consumed access token in memory only', fakeAsync(() => {
    component.ngOnInit();
    tick(650);

    expect(component.state).toBe('success');
    expect(component.profileState).toBe('missing');
    expect(session.current?.accessToken).toBe('mock-access-token');
  }));

  it('prompts a doctor without a profile to complete setup', fakeAsync(() => {
    const route = TestBed.inject(ActivatedRoute);
    Object.defineProperty(route.snapshot, 'queryParamMap', { value: convertToParamMap({ token: 'demo-doctor' }) });
    component.ngOnInit();
    tick(650);
    expect(component.isDoctor).toBeTrue();
    expect(component.profileState).toBe('missing');
  }));
});
