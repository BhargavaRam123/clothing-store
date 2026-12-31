import { TitleCasePipe } from '@angular/common';
import { Component, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { catchError, map, of, switchMap } from 'rxjs';
import { problemMessage } from '../core/problem-message';
import { RupeesPipe } from '../core/rupees.pipe';
import { CATEGORIES, Page } from '../shop/shop.service';
import { AdminProductRow, AdminProductsService } from './admin-products.service';

interface State {
  result?: Page<AdminProductRow>;
  error?: string;
}

@Component({
  selector: 'app-admin-product-list',
  imports: [RouterLink, RupeesPipe, TitleCasePipe],
  templateUrl: './admin-product-list.html',
})
export class AdminProductList {
  private readonly products = inject(AdminProductsService);
  protected readonly categories = CATEGORIES;
  protected readonly state = toSignal(
    inject(ActivatedRoute).queryParamMap.pipe(
      switchMap((params) =>
        this.products.list(Number(params.get('page') ?? 0)).pipe(
          map((result): State => ({ result })),
          catchError((error: unknown) => of<State>({ error: problemMessage(error) })),
        ),
      ),
    ),
  );
}
