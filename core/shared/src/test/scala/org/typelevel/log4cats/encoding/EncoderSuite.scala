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

import munit.{Assertions, FunSuite}

final class EncoderSuite extends FunSuite {
  import EncoderSuite._

  private def scalarCall[A: Encoder](value: A): (String, Any) = {
    val calls = Vector.newBuilder[(String, Any)]
    val destination = new ScalarEncoding((operation, argument) => {
      calls += ((operation, argument))
      ()
    })
    Encoder[A].encode(value)(destination)
    val recorded = calls.result()
    assertEquals(recorded.size, 1)
    recorded.head
  }

  test("text and booleans use their destination operations") {
    assertEquals(scalarCall(""), ("text", ""))
    assertEquals(scalarCall(false), ("boolean", false))
  }

  test("Int widens to Long and Long reaches int64 unchanged") {
    assertEquals(scalarCall(Int.MinValue), ("int64", Int.MinValue.toLong))
    assertEquals(scalarCall(Long.MaxValue), ("int64", Long.MaxValue))
  }

  test("Float widens to Double and Double reaches float64 unchanged") {
    assertEquals(scalarCall(0.1f), ("float64", 0.1f.toDouble))
    assertEquals(scalarCall(Double.MaxValue), ("float64", Double.MaxValue))
    assertEquals(scalarCall(Double.PositiveInfinity), ("float64", Double.PositiveInfinity))
    assertEquals(scalarCall(Double.NegativeInfinity), ("float64", Double.NegativeInfinity))

    scalarCall(Double.NaN) match {
      case ("float64", value: Double) => assert(value.isNaN)
      case other => fail(s"expected float64 with NaN, got $other")
    }
    scalarCall(-0.0) match {
      case ("float64", value: Double) => assertEquals(1.0 / value, Double.NegativeInfinity)
      case other => fail(s"expected float64 with negative zero, got $other")
    }
  }

  test("BigDecimal reaches decimal with its precision and scale") {
    val input = BigDecimal("12345678901234567890.123456789012345678901234567890")
    scalarCall(input) match {
      case ("decimal", value: BigDecimal) =>
        assertEquals(value, input)
        assertEquals(value.scale, input.scale)
      case other => fail(s"expected decimal with $input, got $other")
    }
  }

  test("the byte encoder passes the input array directly to bytes") {
    val input = Array[Byte](0, -1, 127)
    scalarCall(input) match {
      case ("bytes", value: Array[Byte]) =>
        assert(value eq input)
        assertEquals(value.toList, List[Byte](0, -1, 127))
      case other => fail(s"expected bytes with the input array, got $other")
    }
  }

  test("contramap applies the projection once per encoding") {
    var calls = 0
    val encoder = Encoder[Int].contramap[String] { value =>
      calls += 1
      value.length
    }
    assertEquals(scalarCall("abc")(encoder), ("int64", 3L))
    assertEquals(scalarCall("a")(encoder), ("int64", 1L))
    assertEquals(calls, 2)
  }

  test("contramap propagates projection and destination failures unchanged") {
    val failure = new IllegalStateException("encoding failed")
    val encoder = Encoder[Int].contramap[String](_ => throw failure)
    assert(intercept[IllegalStateException](scalarCall("abc")(encoder)) eq failure)

    val rejecting = new ScalarEncoding((_, _) => throw failure)
    val length = Encoder[Int].contramap[String](_.length)
    assert(intercept[IllegalStateException](length.encode("abc")(rejecting)) eq failure)
  }
}

private object EncoderSuite {
  final class ScalarEncoding(record: (String, Any) => Unit)
      extends ValueEncoding[Unit]
      with Assertions {
    def text(value: String): Unit = record("text", value)
    def boolean(value: Boolean): Unit = record("boolean", value)
    def int64(value: Long): Unit = record("int64", value)
    def float64(value: Double): Unit = record("float64", value)
    def decimal(value: BigDecimal): Unit = record("decimal", value)
    def bytes(value: Array[Byte]): Unit = record("bytes", value)
    def empty: Unit = fail("unexpected empty value")
    def obj(): ObjectBuilder[Unit] = fail("unexpected object builder")
    def array(): ArrayBuilder[Unit] = fail("unexpected array builder")
  }
}
