import { KeyValuePipe, TitleCasePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { from, Observable, switchMap } from 'rxjs';
import { problemMessage } from '../core/problem-message';
import { CATEGORIES, Category } from '../shop/shop.service';
import {
  AdminProduct,
  AdminProductsService,
  ProductDetails,
  ProductStatus,
} from './admin-products.service';
import { shrinkImage } from './shrink-image';

@Component({
  selector: 'app-admin-product-edit',
  imports: [KeyValuePipe, ReactiveFormsModule, RouterLink, TitleCasePipe],
  templateUrl: './admin-product-edit.html',
  styleUrl: './admin-product-edit.scss',
})
export class AdminProductEdit {
  private readonly products = inject(AdminProductsService);
  private readonly router = inject(Router);
  private readonly fb = inject(NonNullableFormBuilder);

  protected readonly categories = CATEGORIES;
  protected readonly product = signal<AdminProduct | null>(null);
  protected readonly isNew: boolean;
  protected readonly message = signal('');
  protected readonly error = signal('');
  protected readonly busy = signal(false);

  // Keep these limits in step with ProductDetails.java and NewVariant.java.
  protected readonly details = this.fb.group({
    name: ['', [Validators.required, Validators.maxLength(120)]],
    description: ['', [Validators.required, Validators.maxLength(4000)]],
    category: ['SHIRTS' as Category, Validators.required],
    rupees: [0, [Validators.required, Validators.min(1), Validators.max(1_000_000)]],
  });
  protected readonly variant = this.fb.group({
    size: ['', [Validators.required, Validators.pattern(/^[A-Za-z0-9]{1,10}$/)]],
    colour: ['', [Validators.required, Validators.pattern(/^[\p{L}\p{M}][\p{L}\p{M} -]{0,29}$/u)]],
    stock: [0, [Validators.required, Validators.min(0), Validators.max(100_000)]],
  });
  protected readonly altText = this.fb.control('', [
    Validators.required,
    Validators.maxLength(200),
  ]);

  constructor() {
    const id = inject(ActivatedRoute).snapshot.paramMap.get('id');
    this.isNew = id === null;
    if (id) {
      this.run(this.products.get(id), '', (product) => this.show(product));
    }
  }

  protected save(): void {
    this.details.markAllAsTouched();
    if (this.details.invalid) {
      return;
    }
    const { rupees, ...rest } = this.details.getRawValue();
    const details: ProductDetails = { ...rest, pricePaise: Math.round(rupees * 100) };
    const current = this.product();
    if (current) {
      this.run(this.products.update(current.id, current.version, details), 'Saved.', (product) =>
        this.show(product),
      );
    } else {
      this.run(
        this.products.create(details),
        '',
        ({ id }) => void this.router.navigate(['/admin/products', id]),
      );
    }
  }

  protected setStatus(product: AdminProduct, status: ProductStatus): void {
    this.run(this.products.setStatus(product.id, status), 'Status changed.', (updated) =>
      this.product.set(updated),
    );
  }

  protected addVariant(product: AdminProduct): void {
    this.variant.markAllAsTouched();
    if (this.variant.valid) {
      const request = this.products.addVariant(product.id, this.variant.getRawValue());
      this.runAndReload(product, request, 'Size added.', () => this.variant.reset());
    }
  }

  protected changeStock(product: AdminProduct, variantId: string, input: HTMLInputElement): void {
    const change = input.valueAsNumber;
    if (Number.isInteger(change) && change !== 0) {
      const request = this.products.changeStock(variantId, change);
      this.runAndReload(product, request, 'Stock changed.', () => (input.value = ''));
    }
  }

  protected addImage(product: AdminProduct, input: HTMLInputElement): void {
    this.altText.markAsTouched();
    const file = input.files?.[0];
    if (!file) {
      this.error.set('Choose an image first.');
    } else if (this.altText.valid) {
      const altText = this.altText.value;
      const request = from(shrinkImage(file)).pipe(
        switchMap((small) => this.products.addImage(product.id, small, altText)),
      );
      this.runAndReload(product, request, 'Image added.', () => {
        this.altText.reset();
        input.value = '';
      });
    }
  }

  protected deleteImage(product: AdminProduct, imageId: string): void {
    this.runAndReload(product, this.products.deleteImage(product.id, imageId), 'Image removed.');
  }

  private show(product: AdminProduct): void {
    this.product.set(product);
    const { name, description, category, pricePaise } = product;
    this.details.setValue({ name, description, category, rupees: pricePaise / 100 });
  }

  /** Reloads sizes and images but leaves unsaved text in the details form alone. */
  private runAndReload(
    product: AdminProduct,
    request: Observable<unknown>,
    message: string,
    done?: () => void,
  ): void {
    this.run(request.pipe(switchMap(() => this.products.get(product.id))), message, (updated) => {
      // Keep the version the form was loaded with, or saving could hide someone else's edit.
      this.product.set({ ...updated, version: product.version });
      done?.();
    });
  }

  private run<T>(request: Observable<T>, message: string, done: (result: T) => void): void {
    this.busy.set(true);
    this.error.set('');
    this.message.set('');
    request.subscribe({
      next: (result) => {
        done(result);
        this.message.set(message);
        this.busy.set(false);
      },
      error: (error: unknown) => {
        this.error.set(problemMessage(error));
        this.busy.set(false);
      },
    });
  }
}
