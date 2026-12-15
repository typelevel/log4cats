# Encoding structured values

The `org.typelevel.log4cats.encoding` package encodes values without depending on
a specific output format. The existing `Logger` methods accept string messages.

`Encoder[A]` encodes a value of type `A`. `ValueEncoding[V]` supplies the operations
that produce the output type `V`. The same encoder can produce different output
types without first converting the input to an intermediate value tree.

```scala mdoc:silent
import org.typelevel.log4cats.encoding.{Encoder, ValueEncoding}

case class Checkout(orderId: String, durationMs: Long)

implicit val checkoutEncoder: Encoder[Checkout] = new Encoder[Checkout] {
  def encode[V](value: Checkout)(target: ValueEncoding[V]): V = {
    val obj = target.obj()
    obj.put("order.id", Encoder[String].encode(value.orderId)(target))
    obj.put("duration.ms", Encoder[Long].encode(value.durationMs)(target))
    obj.result()
  }
}

case class OrderId(value: String)

implicit val orderIdEncoder: Encoder[OrderId] =
  Encoder[String].contramap[OrderId](_.value)
```

Built-in encoders support `String`, `Boolean`, `Int`, `Long`, `Float`, `Double`,
`BigDecimal`, and `Array[Byte]`. They pass integers as signed 64-bit values,
floats as doubles, and decimals as `BigDecimal`. Each `ValueEncoding`
implementation must document how it handles numeric limits, nonfinite numbers,
null inputs, binary data, and nested objects and arrays.

Encoders should be pure and deterministic because a value may be encoded more
than once. Create object and array builders within `encode`, write their contents,
and call `result()` once. Do not retain, reuse, or share builders between threads.
For duplicate object keys, the last value wins. Arrays preserve insertion order.
`target.empty` produces an explicit empty value, such as JSON null; it does not
omit a field. Exceptions from encoders and `ValueEncoding` implementations
propagate to the caller.

