/*
 * Copyright 2018 Typelevel
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.typelevel.log4cats.encoding

/**
 * Encodes values of type `A` directly to a destination representation.
 */
trait Encoder[-A] {

  /**
   * Encode a `value` of type `A` directly to representation `V` using the provided encoding
   * `target`.
   *
   * Implementations of `encode` must be deterministic and have no side effects besides calling
   * `target` methods. `value` must never be modified, as it may be encoded multiple times.
   *
   * Let exceptions from the target and its builders propagate to the caller.
   */
  def encode[V](value: A)(target: ValueEncoding[V]): V

  final def contramap[B](f: B => A): Encoder[B] = new Encoder[B] {
    def encode[V](value: B)(target: ValueEncoding[V]): V =
      Encoder.this.encode(f(value))(target)
  }
}

object Encoder {
  def apply[A](implicit encoder: Encoder[A]): Encoder[A] = encoder

  implicit val stringEncoder: Encoder[String] = new Encoder[String] {
    def encode[V](value: String)(target: ValueEncoding[V]): V = target.text(value)
  }

  implicit val booleanEncoder: Encoder[Boolean] = new Encoder[Boolean] {
    def encode[V](value: Boolean)(target: ValueEncoding[V]): V = target.boolean(value)
  }

  implicit val intEncoder: Encoder[Int] = new Encoder[Int] {
    def encode[V](value: Int)(target: ValueEncoding[V]): V = target.int64(value.toLong)
  }

  implicit val longEncoder: Encoder[Long] = new Encoder[Long] {
    def encode[V](value: Long)(target: ValueEncoding[V]): V = target.int64(value)
  }

  implicit val floatEncoder: Encoder[Float] = new Encoder[Float] {
    def encode[V](value: Float)(target: ValueEncoding[V]): V = target.float64(value.toDouble)
  }

  implicit val doubleEncoder: Encoder[Double] = new Encoder[Double] {
    def encode[V](value: Double)(target: ValueEncoding[V]): V = target.float64(value)
  }

  implicit val bigDecimalEncoder: Encoder[BigDecimal] = new Encoder[BigDecimal] {
    def encode[V](value: BigDecimal)(target: ValueEncoding[V]): V = target.decimal(value)
  }

  implicit val bytesEncoder: Encoder[Array[Byte]] = new Encoder[Array[Byte]] {
    def encode[V](value: Array[Byte])(target: ValueEncoding[V]): V = target.bytes(value)
  }
}
