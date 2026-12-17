/*
 * Copyright © 2025 Callibrity, Inc. (contactus@callibrity.com)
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
package com.callibrity.ripcurl.core.annotation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.jwcarman.methodical.ParameterInfo;
import org.jwcarman.methodical.ParameterResolutionException;
import org.jwcarman.methodical.ParameterResolver;
import org.jwcarman.specular.TypeRef;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.NullNode;

class JsonRpcParamsResolverTest {

  private static final ObjectMapper MAPPER = new ObjectMapper();

  public record Point(int x, int y) {}

  public record Greeting(String message, int count) {}

  public record Box<T>(T value) {}

  public static class GenericBase<T> {
    public void inheritedMethod(@JsonRpcParams T value) {
      // fixture method — body intentionally empty, only the signature is reflected on
    }
  }

  public static class PointTarget extends GenericBase<Point> {}

  public static class Target {
    public void pointMethod(@JsonRpcParams Point point) {
      // fixture method — body intentionally empty, only the signature is reflected on
    }

    public void greetingMethod(@JsonRpcParams Greeting greeting) {
      // fixture method — body intentionally empty, only the signature is reflected on
    }

    public void listMethod(@JsonRpcParams List<Point> points) {
      // fixture method — body intentionally empty, only the signature is reflected on
    }

    public void boxMethod(@JsonRpcParams Box<Point> box) {
      // fixture method — body intentionally empty, only the signature is reflected on
    }

    public void unannotatedMethod(String name) {
      // fixture method — body intentionally empty, only the signature is reflected on
    }
  }

  @Test
  void bindsAnnotatedParameter() throws Exception {
    var resolver = new JsonRpcParamsResolver(MAPPER);

    assertThat(resolver.bind(paramInfo("pointMethod", 0))).isPresent();
  }

  @Test
  void doesNotBindUnannotatedParameter() throws Exception {
    var resolver = new JsonRpcParamsResolver(MAPPER);

    assertThat(resolver.bind(paramInfo("unannotatedMethod", 0))).isEmpty();
  }

  @Test
  void deserializesParamsIntoRecord() throws Exception {
    var binding = binding("pointMethod", 0);
    JsonNode params = MAPPER.readTree("{\"x\":1,\"y\":2}");

    Object result = binding.resolve(params);

    assertThat(result).isInstanceOf(Point.class);
    assertThat((Point) result).isEqualTo(new Point(1, 2));
  }

  @Test
  void deserializesComplexRecord() throws Exception {
    var binding = binding("greetingMethod", 0);
    JsonNode params = MAPPER.readTree("{\"message\":\"hello\",\"count\":3}");

    Object result = binding.resolve(params);

    assertThat(result).isInstanceOf(Greeting.class);
    assertThat((Greeting) result).isEqualTo(new Greeting("hello", 3));
  }

  @Test
  void deserializesListElementsIntoTheirDeclaredType() throws Exception {
    var binding = binding("listMethod", 0);
    JsonNode params = MAPPER.readTree("[{\"x\":1,\"y\":2}]");

    Object result = binding.resolve(params);

    assertThat(result).isEqualTo(List.of(new Point(1, 2)));
  }

  @Test
  void deserializesGenericRecordUsingItsTypeArgument() throws Exception {
    var binding = binding("boxMethod", 0);
    JsonNode params = MAPPER.readTree("{\"value\":{\"x\":3,\"y\":4}}");

    Object result = binding.resolve(params);

    assertThat(result).isEqualTo(new Box<>(new Point(3, 4)));
  }

  @Test
  void deserializesTypeVariableResolvedAgainstTheTargetClass() throws Exception {
    Method method = GenericBase.class.getMethod("inheritedMethod", Object.class);
    Parameter parameter = method.getParameters()[0];
    var info = ParameterInfo.of(parameter, 0, TypeRef.parameterType(parameter, PointTarget.class));
    var binding = new JsonRpcParamsResolver(MAPPER).bind(info).orElseThrow();

    Object result = binding.resolve(MAPPER.readTree("{\"x\":5,\"y\":6}"));

    assertThat(result).isEqualTo(new Point(5, 6));
  }

  @Test
  void nullParamsReturnsNull() throws Exception {
    var binding = binding("pointMethod", 0);

    assertThat(binding.resolve(null)).isNull();
  }

  @Test
  void nullNodeParamsReturnsNull() throws Exception {
    var binding = binding("pointMethod", 0);

    assertThat(binding.resolve(NullNode.getInstance())).isNull();
  }

  @Test
  void invalidShapeThrowsParameterResolutionException() throws Exception {
    var binding = binding("pointMethod", 0);
    JsonNode params = MAPPER.readTree("{\"x\":\"not-a-number\",\"y\":2}");

    assertThatThrownBy(() -> binding.resolve(params))
        .isInstanceOf(ParameterResolutionException.class)
        .hasMessageContaining("@JsonRpcParams");
  }

  private static ParameterResolver.Binding<JsonNode> binding(String methodName, int index)
      throws Exception {
    return new JsonRpcParamsResolver(MAPPER).bind(paramInfo(methodName, index)).orElseThrow();
  }

  private static ParameterInfo paramInfo(String methodName, int index) throws Exception {
    Method method = Target.class.getMethod(methodName, parameterTypes(methodName));
    Parameter parameter = method.getParameters()[index];
    TypeRef<?> typeRef = TypeRef.parameterType(parameter, Target.class);
    return ParameterInfo.of(parameter, index, typeRef);
  }

  private static Class<?>[] parameterTypes(String methodName) {
    return switch (methodName) {
      case "pointMethod" -> new Class<?>[] {Point.class};
      case "greetingMethod" -> new Class<?>[] {Greeting.class};
      case "listMethod" -> new Class<?>[] {List.class};
      case "boxMethod" -> new Class<?>[] {Box.class};
      case "unannotatedMethod" -> new Class<?>[] {String.class};
      default -> throw new IllegalArgumentException(methodName);
    };
  }
}
