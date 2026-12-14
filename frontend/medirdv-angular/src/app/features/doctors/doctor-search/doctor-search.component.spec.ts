import { FormBuilder } from '@angular/forms';
import { ActivatedRoute, convertToParamMap, ParamMap, Params, Router } from '@angular/router';
import { BehaviorSubject, of } from 'rxjs';
import { DoctorDirectoryService } from '../../../core/profiles/doctor-directory.service';
import { DoctorSearchComponent } from './doctor-search.component';

describe('DoctorSearchComponent', () => {
  const pediatrics = '781a661f-517c-4843-9f95-972a31d9e7b8';
  let directory: jasmine.SpyObj<DoctorDirectoryService>;
  let router: jasmine.SpyObj<Router>;
  let params: BehaviorSubject<ParamMap>;
  let route: ActivatedRoute;

  function create(initial: Params): DoctorSearchComponent {
    params = new BehaviorSubject(convertToParamMap(initial));
    route = { queryParamMap: params, get snapshot() { return { queryParamMap: params.value }; } } as unknown as ActivatedRoute;
    return new DoctorSearchComponent(new FormBuilder(), directory, route, router);
  }

  beforeEach(() => {
    directory = jasmine.createSpyObj<DoctorDirectoryService>('DoctorDirectoryService', ['listSpecialties', 'searchDoctors']);
    directory.listSpecialties.and.returnValue(of([]));
    directory.searchDoctors.and.returnValue(of({ items: [], page: 0, size: 12, totalItems: 0 }));
    router = jasmine.createSpyObj<Router>('Router', ['navigate']);
    router.navigate.and.resolveTo(true);
  });

  it('applies q and specialty from the link before the first search', () => {
    const component = create({ q: 'Ben Salah', specialty: pediatrics });
    component.ngOnInit();
    expect(component.form.getRawValue()).toEqual({ q: 'Ben Salah', specialtyId: pediatrics });
    expect(directory.searchDoctors).toHaveBeenCalledOnceWith({ q: 'Ben Salah', specialtyId: pediatrics, page: 0, size: 12 });
  });

  it('searches everything when the link has no parameters', () => {
    create({}).ngOnInit();
    expect(directory.searchDoctors).toHaveBeenCalledOnceWith({ q: undefined, specialtyId: undefined, page: 0, size: 12 });
  });

  it('still searches with an unknown specialty id', () => {
    const unknown = '00000000-0000-4000-8000-000000000999';
    const component = create({ specialty: unknown });
    expect(() => component.ngOnInit()).not.toThrow();
    expect(directory.searchDoctors).toHaveBeenCalledOnceWith({ q: undefined, specialtyId: unknown, page: 0, size: 12 });
  });

  it('ignores a malformed specialty so the search cannot fail on it', () => {
    const component = create({ specialty: 'not-a-real-id' });
    component.ngOnInit();
    expect(component.form.getRawValue().specialtyId).toBe('');
    expect(directory.searchDoctors).toHaveBeenCalledOnceWith({ q: undefined, specialtyId: undefined, page: 0, size: 12 });
  });

  it('follows the link when it changes while the page is open', () => {
    const component = create({ specialty: pediatrics });
    component.ngOnInit();
    params.next(convertToParamMap({}));
    expect(component.form.getRawValue()).toEqual({ q: '', specialtyId: '' });
    expect(directory.searchDoctors).toHaveBeenCalledTimes(2);
    expect(directory.searchDoctors.calls.mostRecent().args[0]).toEqual({ q: undefined, specialtyId: undefined, page: 0, size: 12 });
  });

  it('puts the chosen filters in the link so Back returns to them', () => {
    const component = create({});
    component.ngOnInit();
    component.form.setValue({ q: ' Ben ', specialtyId: pediatrics });
    component.applyFilters();
    expect(router.navigate).toHaveBeenCalledOnceWith([], { relativeTo: route, queryParams: { q: 'Ben', specialty: pediatrics } });
  });

  it('searches again when the filters already match the link', () => {
    const component = create({ q: 'Ben' });
    component.ngOnInit();
    component.applyFilters();
    expect(router.navigate).not.toHaveBeenCalled();
    expect(directory.searchDoctors).toHaveBeenCalledTimes(2);
  });

  it('offers a reset whenever a filter is applied, including from the link', () => {
    const component = create({ specialty: pediatrics });
    component.ngOnInit();
    expect(component.hasFilters).toBeTrue();
    component.reset();
    expect(component.form.getRawValue()).toEqual({ q: '', specialtyId: '' });
    expect(router.navigate).toHaveBeenCalledOnceWith([], { relativeTo: route, queryParams: {} });
  });
});
