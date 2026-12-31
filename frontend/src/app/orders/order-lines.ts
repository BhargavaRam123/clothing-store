import { Component, input } from '@angular/core';
import { RupeesPipe } from '../core/rupees.pipe';
import { SizePipe } from '../core/size.pipe';
import { AdminOrder, Order } from './orders.service';

/** What was ordered and where it goes, as shown to both customers and admins. */
@Component({
  selector: 'app-order-lines',
  imports: [RupeesPipe, SizePipe],
  template: `
    <div class="table-wrap">
      <table>
        <thead>
          <tr>
            <th scope="col">Item</th>
            <th scope="col">Price</th>
            <th scope="col">Quantity</th>
            <th scope="col">Total</th>
          </tr>
        </thead>
        <tbody>
          @for (line of order().lines; track line.variantId) {
            <tr>
              <td>{{ line.name }}, {{ line.colour }}, {{ line.size | size }}</td>
              <td>{{ line.unitPricePaise | rupees }}</td>
              <td>{{ line.quantity }}</td>
              <td>{{ line.unitPricePaise * line.quantity | rupees }}</td>
            </tr>
          }
        </tbody>
        <tfoot>
          <tr>
            <th scope="row" colspan="3">Total, delivery included</th>
            <td>
              <strong>{{ order().totalPaise | rupees }}</strong>
            </td>
          </tr>
        </tfoot>
      </table>
    </div>
    <h2>Delivery address</h2>
    @let address = order().address;
    <address>
      {{ address.recipient }}<br />
      {{ address.line1 }}<br />
      @if (address.line2) {
        {{ address.line2 }}<br />
      }
      {{ address.city }}, {{ address.state }} {{ address.pincode }}<br />
      Phone {{ address.phone }}
    </address>
  `,
  styles: `
    h2 {
      margin-top: 2rem;
    }

    address {
      font-style: normal;
    }
  `,
})
export class OrderLines {
  readonly order = input.required<Order | AdminOrder>();
}
