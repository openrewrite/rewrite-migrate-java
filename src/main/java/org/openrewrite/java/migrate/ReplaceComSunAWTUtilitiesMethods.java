/*
 * Copyright 2024 the original author or authors.
 * <p>
 * Licensed under the Moderne Source Available License (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * <p>
 * https://docs.moderne.io/licensing/moderne-source-available-license
 * <p>
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openrewrite.java.migrate;

import com.fasterxml.jackson.annotation.JsonCreator;
import lombok.EqualsAndHashCode;
import lombok.Value;
import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Option;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.TypeUtils;

@EqualsAndHashCode(callSuper = false)
@Value
public class ReplaceComSunAWTUtilitiesMethods extends Recipe {

    @Option(displayName = "`isTranslucencySupported` method pattern",
            description = "A method pattern matching the `AWTUtilities.isTranslucencySupported(Translucency)` method to replace. " +
                          "Defaults to the method on `com.sun.awt.AWTUtilities`.",
            example = "com.sun.awt.AWTUtilities isTranslucencySupported(com.sun.awt.AWTUtilities.Translucency)",
            required = false)
    String getAWTIsWindowsTranslucencyPattern;


    @Option(displayName = "`isWindowOpaque` method pattern",
            description = "A method pattern matching the `AWTUtilities.isWindowOpaque(Window)` method to replace. " +
                          "Defaults to the method on `com.sun.awt.AWTUtilities`.",
            example = "com.test.AWTUtilities isWindowOpaque(java.awt.Window)",
            required = false)
    String isWindowOpaquePattern;

    @Option(displayName = "`isTranslucencyCapable` method pattern",
            description = "A method pattern matching the `AWTUtilities.isTranslucencyCapable(GraphicsConfiguration)` method to replace. " +
                          "Defaults to the method on `com.sun.awt.AWTUtilities`.",
            example = "com.test.AWTUtilities isTranslucencyCapable(java.awt.GraphicsConfiguration)",
            required = false)
    String isTranslucencyCapablePattern;

    @Option(displayName = "`setWindowOpacity` method pattern",
            description = "A method pattern matching the `AWTUtilities.setWindowOpacity(Window, float)` method to replace. " +
                          "Defaults to the method on `com.sun.awt.AWTUtilities`.",
            example = "com.test.AWTUtilities setWindowOpacity(java.awt.Window, float)",
            required = false)
    String setWindowOpacityPattern;

    @Option(displayName = "`getWindowOpacity` method pattern",
            description = "A method pattern matching the `AWTUtilities.getWindowOpacity(Window)` method to replace. " +
                          "Defaults to the method on `com.sun.awt.AWTUtilities`.",
            example = "com.test.AWTUtilities getWindowOpacity(java.awt.Window)",
            required = false)
    String getWindowOpacityPattern;

    @Option(displayName = "`getWindowShape` method pattern",
            description = "A method pattern matching the `AWTUtilities.getWindowShape(Window)` method to replace. " +
                          "Defaults to the method on `com.sun.awt.AWTUtilities`.",
            example = "com.test.AWTUtilitiesTest getWindowShape(java.awt.Window)",
            required = false)
    String getWindowShapePattern;

    @Option(displayName = "`setComponentMixingCutoutShape` method pattern",
            description = "A method pattern matching the `AWTUtilities.setComponentMixingCutoutShape(Component, Shape)` method to replace. " +
                          "Defaults to the method on `com.sun.awt.AWTUtilities`.",
            example = "com.test.AWTUtilities setComponentMixingCutoutShape(java.awt.Component,java.awt.Shape)",
            required = false)
    String setComponentMixingCutoutShapePattern;

    @JsonCreator
    public ReplaceComSunAWTUtilitiesMethods(
            @Nullable String getAWTIsWindowsTranslucencyPattern,
            @Nullable String isWindowOpaquePattern,
            @Nullable String isTranslucencyCapablePattern,
            @Nullable String setWindowOpacityPattern,
            @Nullable String getWindowOpacityPattern,
            @Nullable String getWindowShapePattern,
            @Nullable String setComponentMixingCutoutShapePattern) {
        this.getAWTIsWindowsTranslucencyPattern = getAWTIsWindowsTranslucencyPattern == null ?
                "com.sun.awt.AWTUtilities isTranslucencySupported(com.sun.awt.AWTUtilities.Translucency)" : getAWTIsWindowsTranslucencyPattern;
        this.isWindowOpaquePattern = isWindowOpaquePattern == null ?
                "com.sun.awt.AWTUtilities isWindowOpaque(java.awt.Window)" : isWindowOpaquePattern;
        this.isTranslucencyCapablePattern = isTranslucencyCapablePattern == null ?
                "com.sun.awt.AWTUtilities isTranslucencyCapable(java.awt.GraphicsConfiguration)" : isTranslucencyCapablePattern;
        this.setWindowOpacityPattern = setWindowOpacityPattern == null ?
                "com.sun.awt.AWTUtilities setWindowOpacity(java.awt.Window, float)" : setWindowOpacityPattern;
        this.getWindowOpacityPattern = getWindowOpacityPattern == null ?
                "com.sun.awt.AWTUtilities getWindowOpacity(java.awt.Window)" : getWindowOpacityPattern;
        this.getWindowShapePattern = getWindowShapePattern == null ?
                "com.sun.awt.AWTUtilities getWindowShape(java.awt.Window)" : getWindowShapePattern;
        this.setComponentMixingCutoutShapePattern = setComponentMixingCutoutShapePattern == null ?
                "com.sun.awt.AWTUtilities setComponentMixingCutoutShape(java.awt.Component,java.awt.Shape)" : setComponentMixingCutoutShapePattern;
    }

    String displayName = "Replace `com.sun.awt.AWTUtilities` static method invocations";

    String description = "This recipe replaces several static calls in `com.sun.awt.AWTUtilities` with the JavaSE 11 equivalent. " +
               "The methods replaced are `AWTUtilities.isTranslucencySupported()`, `AWTUtilities.setWindowOpacity()`, `AWTUtilities.getWindowOpacity()`, " +
               "`AWTUtilities.getWindowShape()`, `AWTUtilities.isWindowOpaque()`, `AWTUtilities.isTranslucencyCapable()` and `AWTUtilities.setComponentMixingCutoutShape()`.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        MethodMatcher getAWTIsWindowsTranslucencyMethod = new MethodMatcher(getAWTIsWindowsTranslucencyPattern);
        MethodMatcher getWindowOpacityPatternMethod = new MethodMatcher(getWindowOpacityPattern);
        MethodMatcher getWindowShapePatternMethod = new MethodMatcher(getWindowShapePattern);
        MethodMatcher isWindowOpaquePatternMethod = new MethodMatcher(isWindowOpaquePattern);
        MethodMatcher isTranslucencyCapablePatternMethod = new MethodMatcher(isTranslucencyCapablePattern);
        MethodMatcher setComponentMixingCutoutShapePatternMethod = new MethodMatcher(setComponentMixingCutoutShapePattern);
        MethodMatcher setWindowOpacityPatternMethod = new MethodMatcher(setWindowOpacityPattern);

        return Preconditions.check(Preconditions.or(
                new UsesMethod<>(getAWTIsWindowsTranslucencyMethod),
                new UsesMethod<>(getWindowOpacityPatternMethod),
                new UsesMethod<>(getWindowShapePatternMethod),
                new UsesMethod<>(isWindowOpaquePatternMethod),
                new UsesMethod<>(isTranslucencyCapablePatternMethod),
                new UsesMethod<>(setComponentMixingCutoutShapePatternMethod),
                new UsesMethod<>(setWindowOpacityPatternMethod)
        ), new JavaVisitor<ExecutionContext>() {
            @Override
            public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J j = super.visitMethodInvocation(method, ctx);
                if (!(j instanceof J.MethodInvocation)) {
                    return j;
                }
                J.MethodInvocation mi = (J.MethodInvocation) j;
                if (getAWTIsWindowsTranslucencyMethod.matches(mi)) {
                    Expression translucency = mi.getArguments().get(0);
                    String constant = enumConstantName(translucency);
                    if (constant == null) {
                        return mi;
                    }
                    maybeRemoveImport(mi.getMethodType().getDeclaringType().getFullyQualifiedName());
                    maybeRemoveImport(TypeUtils.asFullyQualified(translucency.getType()));
                    maybeAddImport("java.awt.GraphicsEnvironment");
                    maybeAddImport("java.awt.GraphicsDevice.WindowTranslucency");
                    String templateString = "GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().isWindowTranslucencySupported(WindowTranslucency." +
                                            constant + ")";
                    return JavaTemplate.builder(templateString).
                            imports("java.awt.GraphicsEnvironment",
                                    "java.awt.GraphicsDevice.WindowTranslucency")
                            .build()
                            .apply(getCursor(), mi.getCoordinates().replace())
                            .withPrefix(mi.getPrefix());
                }
                if (isWindowOpaquePatternMethod.matches(mi)) {
                    maybeRemoveImport(mi.getMethodType().getDeclaringType().getFullyQualifiedName());
                    return JavaTemplate.apply( "#{any(java.awt.Window)}.isOpaque()", getCursor(), mi.getCoordinates().replace(), mi.getArguments().get( 0 ) )
                            .withPrefix(mi.getPrefix());
                }
                if (isTranslucencyCapablePatternMethod.matches(mi)) {
                    maybeRemoveImport(mi.getMethodType().getDeclaringType().getFullyQualifiedName());
                    return JavaTemplate.apply( "#{any(java.awt.GraphicsConfiguration)}.isTranslucencyCapable()", getCursor(), mi.getCoordinates().replace(), mi.getArguments().get( 0 ) )
                            .withPrefix(mi.getPrefix());
                }
                if (setWindowOpacityPatternMethod.matches(mi)) {
                    maybeRemoveImport(mi.getMethodType().getDeclaringType().getFullyQualifiedName());
                    return JavaTemplate.apply( "#{any(java.awt.Window)}.setOpacity(#{any(float)})", getCursor(), mi.getCoordinates().replace(), mi.getArguments().get( 0 ), mi.getArguments().get( 1 ) )
                            .withPrefix(mi.getPrefix());
                }
                if (getWindowOpacityPatternMethod.matches(mi)) {
                    maybeRemoveImport(mi.getMethodType().getDeclaringType().getFullyQualifiedName());
                    return JavaTemplate.apply( "#{any(java.awt.Window)}.getOpacity()", getCursor(), mi.getCoordinates().replace(), mi.getArguments().get( 0 ) )
                            .withPrefix(mi.getPrefix());
                }
                if (getWindowShapePatternMethod.matches(mi)) {
                    maybeRemoveImport(mi.getMethodType().getDeclaringType().getFullyQualifiedName());
                    return JavaTemplate.apply( "#{any(java.awt.Window)}.getShape()", getCursor(), mi.getCoordinates().replace(), mi.getArguments().get( 0 ) )
                            .withPrefix(mi.getPrefix());
                }
                if (setComponentMixingCutoutShapePatternMethod.matches(mi)) {
                    maybeRemoveImport(mi.getMethodType().getDeclaringType().getFullyQualifiedName());
                    return JavaTemplate.apply( "#{any(java.awt.Component)}.setMixingCutoutShape(#{any(java.awt.Shape)})", getCursor(), mi.getCoordinates().replace(), mi.getArguments().get( 0 ), mi.getArguments().get( 1 ) )
                            .withPrefix(mi.getPrefix());
                }
                return mi;
            }

            private @Nullable String enumConstantName(Expression expression) {
                J.Identifier name = expression instanceof J.FieldAccess ? ((J.FieldAccess) expression).getName() :
                        expression instanceof J.Identifier ? (J.Identifier) expression : null;
                if (name == null || name.getFieldType() == null ||
                    !TypeUtils.isOfType(name.getFieldType().getOwner(), expression.getType())) {
                    return null;
                }
                return name.getSimpleName();
            }
        });
    }
}
