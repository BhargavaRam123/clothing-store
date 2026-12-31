import { Pipe, PipeTransform } from '@angular/core';

const formatter = (decimals: number) =>
  new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    minimumFractionDigits: decimals,
    maximumFractionDigits: decimals,
  });
const whole = formatter(0);
const exact = formatter(2);

/** Shows paise as rupees with Indian digit grouping: 12345678 is ₹1,23,456.78 and 149900 is ₹1,499. */
@Pipe({ name: 'rupees' })
export class RupeesPipe implements PipeTransform {
  transform(paise: number): string {
    return (paise % 100 === 0 ? whole : exact).format(paise / 100);
  }
}
