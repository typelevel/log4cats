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

import munit.{Assertions, ScalaCheckSuite}
import org.scalacheck.Prop.forAll

final class EncoderSuite extends ScalaCheckSuite {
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

  property("String reaches text unchanged") {
    forAll { (input: String) =>
      assertEquals(scalarCall(input), ("text", input))
    }
  }

  property("Boolean reaches boolean unchanged") {
    forAll { (input: Boolean) =>
      assertEquals(scalarCall(input), ("boolean", input))
    }
  }

  property("Int widens to Long via int64") {
    forAll { (input: Int) =>
      assertEquals(scalarCall(input), ("int64", input.toLong))
    }
  }

  property("Long reaches int64 unchanged") {
    forAll { (input: Long) =>
      assertEquals(scalarCall(input), ("int64", input))
    }
  }

  property("Float widens to Double via float64") {
    forAll { (input: Float) =>
      assertEquals(scalarCall(input), ("float64", input.toDouble))
    }
  }

  property("Double reaches float64 unchanged") {
    forAll { (input: Double) =>
      assertEquals(scalarCall(input), ("float64", input))
    }
  }

  test("float64 preserves Double.MaxValue and infinities") {
    List(Double.MaxValue, Double.PositiveInfinity, Double.NegativeInfinity).foreach { input =>
      assertEquals(scalarCall(input), ("float64", input))
    }
  }

  test("float64 preserves NaN") {
    scalarCall(Double.NaN) match {
      case ("float64", value: Double) => assert(value.isNaN)
      case other => fail(s"expected float64 with NaN, got $other")
    }
  }

  property("BigDecimal reaches decimal with its precision and scale") {
    forAll { (input: BigDecimal) =>
      scalarCall(input) match {
        case ("decimal", value: BigDecimal) =>
          assertEquals(value, input)
          assertEquals(value.scale, input.scale)
        case other => fail(s"expected decimal with $input, got $other")
      }
    }
  }

  property("the byte encoder passes the input array directly to bytes without changing it") {
    forAll { (bytes: List[Byte]) =>
      val input = bytes.toArray
      assertEquals(scalarCall(input), ("bytes", input))
      assertEquals(input.toList, bytes)
    }
  }

  property("contramap applies the projection once per encoding") {
    forAll { (first: String, second: String) =>
      var calls = 0
      val encoder = Encoder[Int].contramap[String] { value =>
        calls += 1
        value.length
      }
      assertEquals(scalarCall(first)(encoder), ("int64", first.length.toLong))
      assertEquals(calls, 1)
      assertEquals(scalarCall(second)(encoder), ("int64", second.length.toLong))
      assertEquals(calls, 2)
    }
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
