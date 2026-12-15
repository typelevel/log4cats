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
 * Interprets encoded values in a destination's representation.
 *
 * Operations preserve the kind of input supplied to the destination: integers are passed as signed
 * 64-bit values, floating-point values as doubles, and decimals without conversion to doubles.
 * Destinations must document their mappings and limitations, including unsupported nesting, numeric
 * ranges, nonfinite numbers, null inputs, and binary data. The interface does not promise lossless
 * representation at every destination.
 *
 * Encoders must not retain builders beyond an encoding invocation or use a builder concurrently.
 * Separate invocations must use separate builders. Scalar operations do not require builders.
 */
trait ValueEncoding[V] {

  /** An explicit empty value, such as null at a JSON destination; this does not omit a field. */
  def empty: V

  def text(value: String): V
  def boolean(value: Boolean): V
  def int64(value: Long): V
  def float64(value: Double): V
  def decimal(value: BigDecimal): V

  /** The input array is not copied by the stock encoder and must not be mutated during encoding. */
  def bytes(value: Array[Byte]): V

  /** Starts an independent object builder. */
  def obj(): ObjectBuilder[V]

  /** Starts an independent array builder. */
  def array(): ArrayBuilder[V]
}
