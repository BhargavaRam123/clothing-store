import { Component, computed, inject } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { NonNullableFormBuilder, ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute, ParamMap, Router, RouterLink } from '@angular/router';
import { catchError, map, of, startWith, switchMap } from 'rxjs';
import { RupeesPipe } from '../core/rupees.pipe';
import {
  CATEGORIES,
  Category,
  FILTER_NAMES,
  Filters,
  Page,
  ProductCard,
  ProductQuery,
  ShopService,
} from './shop.service';

const NO_FILTERS: Filters = { categories: [], sizes: [], colours: [] };

interface State {
  loading?: boolean;
  failed?: boolean;
  result?: Page<ProductCard>;
}

/** The filters live in the web address, so a search can be shared and the Back button works. */
@Component({
  selector: 'app-product-list',
  imports: [ReactiveFormsModule, RouterLink, RupeesPipe],
  templateUrl: './product-list.html',
  styleUrl: './product-list.scss',
})
export class ProductList {
  private readonly shop = inject(ShopService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  protected readonly categories = CATEGORIES;
  protected readonly form = inject(NonNullableFormBuilder).group({
    q: '',
    category: '',
    size: '',
    colour: '',
  });
  protected readonly placeholders = [1, 2, 3, 4, 5, 6, 7, 8];
  protected readonly filters = toSignal(
    this.shop.filters().pipe(catchError(() => of(NO_FILTERS))),
    {
      initialValue: NO_FILTERS,
    },
  );
  protected readonly query = toSignal(this.route.queryParamMap.pipe(map(toQuery)), {
    initialValue: {} as ProductQuery,
  });
  protected readonly isFront = computed(() => Object.keys(this.query()).length === 0);
  protected readonly heading = computed(() => {
    const { category } = this.query();
    return category && category in CATEGORIES ? CATEGORIES[category as Category] : 'All clothes';
  });
  protected readonly state = toSignal(
    this.route.queryParamMap.pipe(
      switchMap((params) =>
        this.shop.products(toQuery(params)).pipe(
          map((result): State => ({ result })),
          startWith<State>({ loading: true }),
          catchError(() => of<State>({ failed: true })),
        ),
      ),
    ),
    { initialValue: { loading: true } as State },
  );

  constructor() {
    this.route.queryParamMap.pipe(takeUntilDestroyed()).subscribe((params) => {
      const { q = '', category = '', size = '', colour = '' } = toQuery(params);
      this.form.setValue({ q, category, size, colour });
    });
  }

  protected search(): void {
    const filled = Object.entries(this.form.getRawValue()).filter(([, value]) => value.trim());
    void this.router.navigate([], {
      relativeTo: this.route,
      queryParams: Object.fromEntries(filled),
    });
  }

  protected hasNext(result: Page<ProductCard>): boolean {
    return (result.page + 1) * result.pageSize < result.totalItems;
  }
}

function toQuery(params: ParamMap): ProductQuery {
  return Object.fromEntries(
    FILTER_NAMES.filter((name) => params.get(name)).map((name) => [name, params.get(name)!]),
  );
}
