# Encoding structured values

The application chooses what to log with `Encoder[A]`. Each backend supplies
a `ValueEncoding[V]` that builds its own representation. For example, an
SLF4J backend can use `ValueEncoding[AnyRef]` to encode an object as a
Java map and pass it to SLF4J as the value in a key-value pair.

## Why use mutable builders?

To keep logging overhead low, object and array builders let a backend build
its output directly. It can avoid creating an intermediate value tree or
allocating a new immutable collection on each write.

Neither `Encoder` nor `ValueEncoding` needs mutable state. Mutation stays
inside the builders for one `encode` call. The encoder must leave the input
unchanged and have no other side effects.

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

Several backends may encode the same input. Write the same fields each
time and let errors reach the caller.

Never use a builder concurrently or reuse it across calls.
Call `result()` once after the last write, then stop using the builder.
To omit a field, skip `put`. Passing `target.empty` writes an explicit
empty value, such as JSON `null`.

## Built-in encoders

The built-in encoders pass `String`, `Boolean`, `BigDecimal`, and `Array[Byte]`
unchanged. They pass `Int` and `Long` to `int64` as a `Long`, and `Float` and
There are built-in encoders for `Array[Byte]`, `BigDecimal`, `Boolean`, `Double`, `Float`, `Int` and `Long` and `String`. `Int` and `Float` are encoded as the corresponding 64-bit types.


## Implementing `ValueEncoding[V]`

The same `Encoder[Checkout]` can produce different output for each backend.
A console logger could use `ValueEncoding[String]` to render
`order.id=A123 duration.ms=42` as part of the log line. An SLF4J adapter
could use `ValueEncoding[AnyRef]` to build a Java map with the same two
fields and attach it to the log event under a key such as `checkout`.

Each call to `obj()` or `array()` must return an independent builder.

- Object builders keep the last value for each field name. Field order is unspecified.
- Array builders preserve insertion order.
- `bytes` receives the caller's array. Do not modify it. Copy it if you keep it.

Document your backend's numeric limits and how it handles unsupported values.
For example, `float64` can receive `NaN` and both infinities, which JSON
numbers cannot represent.
