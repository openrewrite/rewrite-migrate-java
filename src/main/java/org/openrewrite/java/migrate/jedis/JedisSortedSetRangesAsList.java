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
package org.openrewrite.java.migrate.jedis;

import lombok.Getter;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.search.UsesMethod;

import java.util.Arrays;
import java.util.HashSet;

public class JedisSortedSetRangesAsList extends Recipe {

    @Getter
    final String displayName = "Read the Jedis sorted set ranges as a `List`";

    @Getter
    final String description = "Jedis 4.0 returns a `List` rather than a `Set` from `zrange`, `zrevrange`, " +
            "`zrangeByScore`, `zrevrangeByScore`, `zrangeByLex`, `zrevrangeByLex`, their `WithScores` variants, " +
            "and from `zrandmember`, `zpopmax` and `zpopmin` with a count. A local variable that only reads the " +
            "result is declared as a `List`. Where a `Set` is needed, such as a field, a `return` or a `Set` " +
            "parameter, the result is copied into a `LinkedHashSet`, which keeps the order Redis returned.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesMethod<>("redis.clients.jedis..* z*(..)"),
                new SetResultsAsList(new HashSet<>(Arrays.asList(
                        "zpopmax", "zpopmin", "zrandmember", "zrandmemberWithScores",
                        "zrange", "zrangeByLex", "zrangeByScore", "zrangeByScoreWithScores", "zrangeWithScores",
                        "zrevrange", "zrevrangeByLex", "zrevrangeByScore", "zrevrangeByScoreWithScores", "zrevrangeWithScores"))));
    }
}
