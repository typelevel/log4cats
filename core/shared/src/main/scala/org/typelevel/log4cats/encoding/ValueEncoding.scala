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
 * Creates scalars, objects, and arrays in the destination's representation.
 *
 * Implementations must document how they map values to `V` and which inputs they support.
 */
trait ValueEncoding[V] {

  /**
   * An explicit empty value, such as JSON null. Use `put` to write it as a field value. To omit the
   * field, skip `put`.
   */
  def empty: V

  def text(value: String): V
  def boolean(value: Boolean): V
  def int64(value: Long): V
  def float64(value: Double): V
  def decimal(value: BigDecimal): V

  /** The caller owns the array. Read it without modifying it. Copy it if you need to keep it. */
  def bytes(value: Array[Byte]): V

  /** Starts an independent object builder. */
  def obj(): ObjectBuilder[V]

  /** Starts an independent array builder. */
  def array(): ArrayBuilder[V]
}
