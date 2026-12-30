import { Pipe, PipeTransform } from '@angular/core';

const format = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR' });

/** Shows whole paise as rupees with Indian digit grouping: 12345678 becomes ₹1,23,456.78. */
@Pipe({ name: 'rupees' })
export class RupeesPipe implements PipeTransform {
  transform(paise: number): string {
    return format.format(paise / 100);
  }
}
