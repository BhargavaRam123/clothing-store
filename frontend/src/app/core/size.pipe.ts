import { Pipe, PipeTransform } from '@angular/core';

@Pipe({ name: 'size' })
export class SizePipe implements PipeTransform {
  transform(size: string): string {
    return size === 'FREE' ? 'One size' : size;
  }
}
