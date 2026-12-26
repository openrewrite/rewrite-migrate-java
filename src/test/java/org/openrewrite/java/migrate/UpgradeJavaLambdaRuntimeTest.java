/*
 * Copyright 2026 the original author or authors.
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

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.yaml.Assertions.yaml;

class UpgradeJavaLambdaRuntimeTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new UpgradeJavaLambdaRuntime(21));
    }

    @DocumentExample
    @Test
    void cloudFormationTemplate() {
        rewriteRun(
                yaml(
                        """
                                AWSTemplateFormatVersion: '2010-09-09'
                                Resources:
                                  Handler:
                                    Type: AWS::Lambda::Function
                                    Properties:
                                      Handler: com.example.Handler::handleRequest
                                      Runtime: java11
                                      Role: !GetAtt Role.Arn
                                  Legacy:
                                    Type: AWS::Lambda::Function
                                    Properties:
                                      Runtime: java8.al2
                                  Current:
                                    Type: AWS::Lambda::Function
                                    Properties:
                                      Runtime: java17.al2023
                                """,
                        """
                                AWSTemplateFormatVersion: '2010-09-09'
                                Resources:
                                  Handler:
                                    Type: AWS::Lambda::Function
                                    Properties:
                                      Handler: com.example.Handler::handleRequest
                                      Runtime: java21
                                      Role: !GetAtt Role.Arn
                                  Legacy:
                                    Type: AWS::Lambda::Function
                                    Properties:
                                      Runtime: java21
                                  Current:
                                    Type: AWS::Lambda::Function
                                    Properties:
                                      Runtime: java21
                                """,
                        spec -> spec.path("template.yaml")
                )
        );
    }

    @Test
    void samTemplateWithGlobalsAndLayers() {
        rewriteRun(
                yaml(
                        """
                                Transform: AWS::Serverless-2016-10-31
                                Globals:
                                  Function:
                                    Runtime: java11
                                    Timeout: 30
                                Resources:
                                  Api:
                                    Type: AWS::Serverless::Function
                                    Properties:
                                      Handler: com.example.Api::handle
                                      Runtime: java17
                                  Shared:
                                    Type: AWS::Serverless::LayerVersion
                                    Properties:
                                      CompatibleRuntimes:
                                        - java11
                                        - java17
                                        - python3.12
                                """,
                        """
                                Transform: AWS::Serverless-2016-10-31
                                Globals:
                                  Function:
                                    Runtime: java21
                                    Timeout: 30
                                Resources:
                                  Api:
                                    Type: AWS::Serverless::Function
                                    Properties:
                                      Handler: com.example.Api::handle
                                      Runtime: java21
                                  Shared:
                                    Type: AWS::Serverless::LayerVersion
                                    Properties:
                                      CompatibleRuntimes:
                                        - java21
                                        - python3.12
                                """,
                        spec -> spec.path("infra/sam.yml")
                )
        );
    }

    @Test
    void anchorAliasedFromRuntime() {
        rewriteRun(
                yaml(
                        """
                                AWSTemplateFormatVersion: '2010-09-09'
                                Mappings:
                                  Defaults:
                                    Lambda:
                                      Runtime: &runtime java11
                                Resources:
                                  First:
                                    Type: AWS::Lambda::Function
                                    Properties:
                                      Runtime: *runtime
                                  Second:
                                    Type: AWS::Lambda::Function
                                    Properties:
                                      Runtime: *runtime
                                """,
                        """
                                AWSTemplateFormatVersion: '2010-09-09'
                                Mappings:
                                  Defaults:
                                    Lambda:
                                      Runtime: &runtime java21
                                Resources:
                                  First:
                                    Type: AWS::Lambda::Function
                                    Properties:
                                      Runtime: *runtime
                                  Second:
                                    Type: AWS::Lambda::Function
                                    Properties:
                                      Runtime: *runtime
                                """,
                        spec -> spec.path("template.yaml")
                )
        );
    }

    @Test
    void refParameterWithAllowedValues() {
        rewriteRun(
                yaml(
                        """
                                AWSTemplateFormatVersion: '2010-09-09'
                                Parameters:
                                  LambdaRuntime:
                                    Type: String
                                    Default: java11
                                    AllowedValues:
                                      - java11
                                      - java17
                                      - java21
                                  Unrelated:
                                    Type: String
                                    Default: java11
                                Resources:
                                  Short:
                                    Type: AWS::Lambda::Function
                                    Properties:
                                      Runtime: !Ref LambdaRuntime
                                  Long:
                                    Type: AWS::Lambda::Function
                                    Properties:
                                      Runtime:
                                        Ref: LambdaRuntime
                                """,
                        """
                                AWSTemplateFormatVersion: '2010-09-09'
                                Parameters:
                                  LambdaRuntime:
                                    Type: String
                                    Default: java21
                                    AllowedValues:
                                      - java21
                                  Unrelated:
                                    Type: String
                                    Default: java11
                                Resources:
                                  Short:
                                    Type: AWS::Lambda::Function
                                    Properties:
                                      Runtime: !Ref LambdaRuntime
                                  Long:
                                    Type: AWS::Lambda::Function
                                    Properties:
                                      Runtime:
                                        Ref: LambdaRuntime
                                """,
                        spec -> spec.path("template.yaml")
                )
        );
    }

    @Test
    void serverlessFramework() {
        rewriteRun(
                yaml(
                        """
                                service: orders
                                provider:
                                  name: aws
                                  runtime: java11
                                functions:
                                  create:
                                    handler: com.example.Create
                                    runtime: java8.al2
                                  list:
                                    handler: com.example.List
                                  audit:
                                    handler: com.example.audit
                                    runtime: nodejs20.x
                                layers:
                                  shared:
                                    path: layer
                                    compatibleRuntimes:
                                      - java11
                                """,
                        """
                                service: orders
                                provider:
                                  name: aws
                                  runtime: java21
                                functions:
                                  create:
                                    handler: com.example.Create
                                    runtime: java21
                                  list:
                                    handler: com.example.List
                                  audit:
                                    handler: com.example.audit
                                    runtime: nodejs20.x
                                layers:
                                  shared:
                                    path: layer
                                    compatibleRuntimes:
                                      - java21
                                """,
                        spec -> spec.path("serverless.yml")
                )
        );
    }

    @Test
    void flowSequenceDroppingDuplicatesLeavesNoTrailingComma() {
        rewriteRun(
                yaml(
                        """
                                AWSTemplateFormatVersion: '2010-09-09'
                                Resources:
                                  Shared:
                                    Type: AWS::Lambda::LayerVersion
                                    Properties:
                                      CompatibleRuntimes: [java17, java21, java21]
                                """,
                        """
                                AWSTemplateFormatVersion: '2010-09-09'
                                Resources:
                                  Shared:
                                    Type: AWS::Lambda::LayerVersion
                                    Properties:
                                      CompatibleRuntimes: [java21]
                                """,
                        spec -> spec.path("template.yaml")
                )
        );
    }

    @Test
    void java25Target() {
        rewriteRun(
                spec -> spec.recipe(new UpgradeJavaLambdaRuntime(25)),
                yaml(
                        """
                                AWSTemplateFormatVersion: '2010-09-09'
                                Resources:
                                  Handler:
                                    Type: AWS::Lambda::Function
                                    Properties:
                                      Runtime: java21
                                """,
                        """
                                AWSTemplateFormatVersion: '2010-09-09'
                                Resources:
                                  Handler:
                                    Type: AWS::Lambda::Function
                                    Properties:
                                      Runtime: java25
                                """,
                        spec -> spec.path("template.yaml")
                )
        );
    }

    @Test
    void futureLtsTarget() {
        rewriteRun(
                spec -> spec.recipe(new UpgradeJavaLambdaRuntime(29)),
                yaml(
                        """
                                AWSTemplateFormatVersion: '2010-09-09'
                                Resources:
                                  Handler:
                                    Type: AWS::Lambda::Function
                                    Properties:
                                      Runtime: java25
                                """,
                        """
                                AWSTemplateFormatVersion: '2010-09-09'
                                Resources:
                                  Handler:
                                    Type: AWS::Lambda::Function
                                    Properties:
                                      Runtime: java29
                                """,
                        spec -> spec.path("template.yaml")
                )
        );
    }

    @Nested
    class NoChange {
        @Test
        void pythonRuntime() {
            rewriteRun(
                    yaml(
                            """
                                    AWSTemplateFormatVersion: '2010-09-09'
                                    Resources:
                                      Handler:
                                        Type: AWS::Lambda::Function
                                        Properties:
                                          Runtime: python3.9
                                    """,
                            spec -> spec.path("template.yaml")
                    )
            );
        }

        @Test
        void neverDowngrades() {
            rewriteRun(
                    spec -> spec.recipe(new UpgradeJavaLambdaRuntime(17)),
                    yaml(
                            """
                                    AWSTemplateFormatVersion: '2010-09-09'
                                    Resources:
                                      Handler:
                                        Type: AWS::Lambda::Function
                                        Properties:
                                          Runtime: java21
                                    """,
                            spec -> spec.path("template.yaml")
                    )
            );
        }

        @Test
        void notACloudFormationTemplate() {
            rewriteRun(
                    yaml(
                            """
                                    jobs:
                                      build:
                                        Runtime: java11
                                    """,
                            spec -> spec.path("config.yaml")
                    )
            );
        }

        @Test
        void targetWithoutLambdaRuntime() {
            rewriteRun(
                    spec -> spec.recipe(new UpgradeJavaLambdaRuntime(23)),
                    yaml(
                            """
                                    AWSTemplateFormatVersion: '2010-09-09'
                                    Resources:
                                      Handler:
                                        Type: AWS::Lambda::Function
                                        Properties:
                                          Runtime: java11
                                    """,
                            spec -> spec.path("template.yaml")
                    )
            );
        }
    }

    @Test
    void upgradeToJava21EndToEnd() {
        rewriteRun(
                spec -> spec.recipeFromResources("org.openrewrite.java.migrate.UpgradeToJava21"),
                yaml(
                        """
                                Transform: AWS::Serverless-2016-10-31
                                Globals:
                                  Function:
                                    Runtime: java11
                                Resources:
                                  Api:
                                    Type: AWS::Serverless::Function
                                    Properties:
                                      Handler: com.example.Api::handle
                                """,
                        """
                                Transform: AWS::Serverless-2016-10-31
                                Globals:
                                  Function:
                                    Runtime: java21
                                Resources:
                                  Api:
                                    Type: AWS::Serverless::Function
                                    Properties:
                                      Handler: com.example.Api::handle
                                """,
                        spec -> spec.path("template.yaml")
                )
        );
    }
}
