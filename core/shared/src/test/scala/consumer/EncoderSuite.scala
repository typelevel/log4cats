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

package consumer

import munit.FunSuite
import org.typelevel.log4cats.encoding.{ArrayBuilder, Encoder, ObjectBuilder, ValueEncoding}

final class EncoderSuite extends FunSuite {
  import EncoderSuite._

  test("empty text and false retain their scalar types") {
    assertEquals(Encoder[String].encode("")(Tree), Text(""))
    assertEquals(Encoder[Boolean].encode(false)(Tree), Bool(false))
  }

  test("Int boundaries encode as signed 64-bit integers") {
    assertEquals(Encoder[Int].encode(Int.MinValue)(Tree), Int64(Int.MinValue.toLong))
    assertEquals(Encoder[Int].encode(0)(Tree), Int64(0L))
    assertEquals(Encoder[Int].encode(Int.MaxValue)(Tree), Int64(Int.MaxValue.toLong))
  }

  test("Long boundaries retain their values") {
    assertEquals(Encoder[Long].encode(Long.MinValue)(Tree), Int64(Long.MinValue))
    assertEquals(Encoder[Long].encode(0L)(Tree), Int64(0L))
    assertEquals(Encoder[Long].encode(Long.MaxValue)(Tree), Int64(Long.MaxValue))
  }

  test("floating-point encoders preserve finite and nonfinite values") {
    assertEquals(Encoder[Float].encode(0.1f)(Tree), Float64(0.1f.toDouble))
    assertEquals(Encoder[Double].encode(Double.MinValue)(Tree), Float64(Double.MinValue))
    assertEquals(Encoder[Double].encode(-0.0)(Tree), Float64(-0.0))
    assertEquals(Encoder[Double].encode(Double.MaxValue)(Tree), Float64(Double.MaxValue))
    assertEquals(
      Encoder[Double].encode(Double.PositiveInfinity)(Tree),
      Float64(Double.PositiveInfinity)
    )
    assertEquals(
      Encoder[Double].encode(Double.NegativeInfinity)(Tree),
      Float64(Double.NegativeInfinity)
    )
    Encoder[Double].encode(Double.NaN)(Tree) match {
      case Float64(value) => assert(value.isNaN)
      case other => fail(s"expected floating-point NaN, got $other")
    }
  }

  test("decimal encoding preserves precision and scale") {
    val precise = BigDecimal("12345678901234567890.123456789012345678901234567890")
    assertEquals(Encoder[BigDecimal].encode(precise)(Tree), Decimal(precise))
    val tiny = BigDecimal("1E-1000")
    assertEquals(Encoder[BigDecimal].encode(tiny)(Tree), Decimal(tiny))
  }

  test("byte encoding preserves contents, including empty arrays") {
    assertEquals(
      Encoder[Array[Byte]].encode(Array[Byte](0, -1, 127))(Tree),
      Bytes(Vector(0, -1, 127))
    )
    assertEquals(Encoder[Array[Byte]].encode(Array.empty[Byte])(Tree), Bytes(Vector.empty))
  }

  test("one domain encoder can target a tree or a representation with no value tree") {
    val value = Sample("checkout", List(3L, 7L))
    assertEquals(
      Encoder[Sample].encode(value)(Tree),
      Obj(
        Map(
          "name" -> Text("checkout"),
          "values" -> Arr(Vector(Int64(3), Int64(7))),
          "missing" -> Empty
        )
      )
    )
    // The second destination measures the number of scalar leaves without constructing a tree.
    assertEquals(Encoder[Sample].encode(value)(LeafCount), 3)
    assertEquals(Encoder[Sample].encode(Sample("empty", Nil))(LeafCount), 1)
  }

  test("contramap obeys identity and composition for different destinations") {
    val encoder = Encoder[Long]
    val identityEncoder = encoder.contramap[Long](identity)
    val composed = encoder.contramap[String](_.length.toLong).contramap[List[String]](_.mkString)
    val direct = encoder.contramap[List[String]](_.mkString.length.toLong)
    assertEquals(identityEncoder.encode(Long.MaxValue)(Tree), encoder.encode(Long.MaxValue)(Tree))
    assertEquals(identityEncoder.encode(1L)(LeafCount), encoder.encode(1L)(LeafCount))
    assertEquals(composed.encode(List("ab", "c"))(Tree), direct.encode(List("ab", "c"))(Tree))
    assertEquals(composed.encode(Nil)(LeafCount), direct.encode(Nil)(LeafCount))
  }

  test("contravariance allows an encoder for a supertype to encode a subtype") {
    val general: Encoder[CharSequence] = Encoder[String].contramap(_.toString)
    val specific: Encoder[String] = general
    assertEquals(specific.encode("hello")(Tree), Text("hello"))
  }

  test("contramap does not evaluate the projection until encoding") {
    var calls = 0
    val encoder = Encoder[Int].contramap[String] { value =>
      calls += 1
      value.length
    }
    assertEquals(calls, 0)
    assertEquals(encoder.encode("abc")(Tree), Int64(3))
    assertEquals(calls, 1)
  }

  test("projection and destination failures propagate unchanged") {
    val failure = new IllegalStateException("encoding failed")
    val encoder = Encoder[Int].contramap[String](_ => throw failure)
    assert(intercept[IllegalStateException](encoder.encode("abc")(Tree)) eq failure)
    val rejecting = new ValueEncoding[Int] {
      def empty: Int = throw failure
      def text(value: String): Int = throw failure
      def boolean(value: Boolean): Int = throw failure
      def int64(value: Long): Int = throw failure
      def float64(value: Double): Int = throw failure
      def decimal(value: BigDecimal): Int = throw failure
      def bytes(value: Array[Byte]): Int = throw failure
      def obj(): ObjectBuilder[Int] = throw failure
      def array(): ArrayBuilder[Int] = throw failure
    }
    assert(intercept[IllegalStateException](Encoder[String].encode("abc")(rejecting)) eq failure)
  }
}

private object EncoderSuite {
  sealed trait Node
  case object Empty extends Node
  final case class Text(value: String) extends Node
  final case class Bool(value: Boolean) extends Node
  final case class Int64(value: Long) extends Node
  final case class Float64(value: Double) extends Node
  final case class Decimal(value: BigDecimal) extends Node
  final case class Bytes(value: Vector[Byte]) extends Node
  final case class Obj(value: Map[String, Node]) extends Node
  final case class Arr(value: Vector[Node]) extends Node

  object Tree extends ValueEncoding[Node] {
    def empty: Node = Empty
    def text(value: String): Node = Text(value)
    def boolean(value: Boolean): Node = Bool(value)
    def int64(value: Long): Node = Int64(value)
    def float64(value: Double): Node = Float64(value)
    def decimal(value: BigDecimal): Node = Decimal(value)
    def bytes(value: Array[Byte]): Node = Bytes(value.toVector)
    def obj(): ObjectBuilder[Node] = new ObjectBuilder[Node] {
      private var fields = Map.empty[String, Node]
      def put(name: String, value: Node): Unit = fields = fields.updated(name, value)
      def result(): Node = Obj(fields)
    }
    def array(): ArrayBuilder[Node] = new ArrayBuilder[Node] {
      private val values = Vector.newBuilder[Node]
      def add(value: Node): Unit = { values += value; () }
      def result(): Node = Arr(values.result())
    }
  }

  object LeafCount extends ValueEncoding[Int] {
    def empty: Int = 0
    def text(value: String): Int = 1
    def boolean(value: Boolean): Int = 1
    def int64(value: Long): Int = 1
    def float64(value: Double): Int = 1
    def decimal(value: BigDecimal): Int = 1
    def bytes(value: Array[Byte]): Int = 1
    def obj(): ObjectBuilder[Int] = new ObjectBuilder[Int] {
      private var fields = Map.empty[String, Int]
      def put(name: String, value: Int): Unit = fields = fields.updated(name, value)
      def result(): Int = fields.values.sum
    }
    def array(): ArrayBuilder[Int] = new ArrayBuilder[Int] {
      private var total = 0
      def add(value: Int): Unit = total += value
      def result(): Int = total
    }
  }

  final case class Sample(name: String, values: List[Long])
  implicit val sampleEncoder: Encoder[Sample] = new Encoder[Sample] {
    def encode[V](value: Sample)(target: ValueEncoding[V]): V = {
      val obj = target.obj()
      obj.put("name", Encoder[String].encode(value.name)(target))
      val array = target.array()
      value.values.foreach(v => array.add(Encoder[Long].encode(v)(target)))
      obj.put("values", array.result())
      obj.put("missing", target.empty)
      obj.result()
    }
  }
}
