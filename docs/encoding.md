# Encoding structured values

The application chooses what to log with `Encoder[A]`. Each backend supplies
a `ValueEncoding[V]` that builds its own representation, such as JSON or text.

## Writing an encoder

Use `contramap` to reuse an encoder for a wrapper type. Use `target.obj()`
to group several fields.

```scala mdoc:silent
import org.typelevel.log4cats.encoding.{Encoder, ValueEncoding}

case class OrderId(value: String)
case class Checkout(orderId: OrderId, durationMs: Long)

implicit val orderIdEncoder: Encoder[OrderId] =
  Encoder[String].contramap[OrderId](_.value)

implicit val checkoutEncoder: Encoder[Checkout] = new Encoder[Checkout] {
  def encode[V](value: Checkout)(target: ValueEncoding[V]): V = {
    val obj = target.obj()
    obj.put("order.id", Encoder[OrderId].encode(value.orderId)(target))
    obj.put("duration.ms", Encoder[Long].encode(value.durationMs)(target))
    obj.result()
  }
}
```

Several backends may encode the same input. Leave it unchanged and write
the same fields each time. Let errors reach the caller.

Keep each builder local to one `encode` call. Never use it concurrently.
Call `result()` once after the last write, then stop using the builder.
To omit a field, skip `put`. Passing `target.empty` writes an explicit
empty value, such as JSON `null`.

## Built-in encoders

The built-in encoders pass `String`, `Boolean`, `BigDecimal`, and `Array[Byte]`
unchanged. They pass `Int` and `Long` to `int64` as a `Long`, and `Float` and
`Double` to `float64` as a `Double`.

## Implementing `ValueEncoding[V]`

Each destination implements `ValueEncoding[V]` and chooses its output type `V`.
The same `Encoder[Checkout]` can target both destinations below.

- An SLF4J 2 backend can implement `ValueEncoding[AnyRef]` to encode a
  checkout as a Java map for an SLF4J key-value pair.
- A Circe adapter can implement `ValueEncoding[io.circe.Json]` to encode
  the same checkout as a JSON object.

Each call to `obj()` or `array()` must return an independent builder.
Builders can write directly into your backend's data structures to avoid
creating an intermediate value tree.

- Object builders keep the last value for each field name. Field order is unspecified.
- Array builders preserve insertion order.
- `bytes` receives the caller's array. Do not modify it. Copy it if you keep it.

Document your backend's numeric limits and how it handles unsupported values.
For example, `float64` can receive `NaN` and both infinities, which JSON
numbers cannot represent.
