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

import java.nio.channels.AlreadyConnectedException;
import lombok.Getter;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.search.UsesMethod;

public class IllegalArgumentExceptionToAlreadyConnectedException extends Recipe {

    private static final String ILLEGAL_ARGUMENT_EXCEPTION = "java.lang.IllegalArgumentException";
    private static final String DATAGRAM_CHANNEL_SEND = "java.nio.channels.DatagramChannel send(java.nio.ByteBuffer, java.net.SocketAddress)";

    @Getter
    final String displayName = "Catch `AlreadyConnectedException` thrown by `DatagramChannel.send()`";

    @Getter
    final String description = "Also catch `AlreadyConnectedException` where `IllegalArgumentException` is caught around `DatagramChannel.send()`, which throws the former since Java 11.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesMethod<>(DATAGRAM_CHANNEL_SEND),
                new CatchAlsoVisitor(DATAGRAM_CHANNEL_SEND, ILLEGAL_ARGUMENT_EXCEPTION, AlreadyConnectedException.class));
    }
}
